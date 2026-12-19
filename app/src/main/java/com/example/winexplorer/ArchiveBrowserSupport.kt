package com.example.winexplorer

import com.github.junrar.Archive as RarArchive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.concurrent.CancellationException
import java.util.zip.ZipFile

/** 压缩包内的单个条目（名称已归一化为 `/` 分隔、无前导 `/`、不含尾部 `/`） */
data class ArchiveTreeEntry(
    val name: String,
    val displayName: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long,
    val lastModified: Long
)

/** 树形展示节点：depth 为相对压缩包根的目录层级（用于缩进） */
data class ArchiveTreeNode(
    val entry: ArchiveTreeEntry,
    val depth: Int
)

/**
 * 压缩包内浏览 / 按需读取 / 单文件提取的索引与 IO。
 * - 支持 ZIP / 7Z / TAR / RAR；
 * - 解析结果带 LRU 内存缓存（path + size + mtime 作为键），重复打开同一个压缩包不重复读取索引；
 * - 解压提取到本地暂存目录后，由调用方按需写回目标存储（本地 / Shizuku / SAF）；
 * - 所有路径均经过 Zip Slip 越界防护。
 */
object ArchiveBrowserSupport {

    const val MAX_ENTRIES = 50_000
    const val MAX_PREVIEW_BYTES = 256 * 1024

    private const val CACHE_MAX = 6

    private val indexCache = object : LinkedHashMap<String, List<ArchiveTreeEntry>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ArchiveTreeEntry>>?): Boolean =
            size > CACHE_MAX
    }

    private fun cacheKey(file: File): String =
        "${file.absolutePath}|${file.length()}|${file.lastModified()}"

    /** 带缓存的条目索引（线程安全，最多保留 [CACHE_MAX] 个压缩包索引） */
    @Synchronized
    fun listEntriesCached(file: File, format: ArchiveFormat): Result<List<ArchiveTreeEntry>> {
        val key = cacheKey(file)
        indexCache[key]?.let { return Result.success(it) }
        val result = listEntries(file, format)
        result.onSuccess { indexCache[key] = it }
        return result
    }

    @Synchronized
    fun clearCache() {
        indexCache.clear()
    }

    /** 读取压缩包条目（不构建树、不去重，按原始索引顺序） */
    fun listEntries(file: File, format: ArchiveFormat): Result<List<ArchiveTreeEntry>> = try {
        val list = when (format) {
            ArchiveFormat.ZIP -> listZipEntries(file)
            ArchiveFormat.SEVEN_ZIP -> listSevenZEntries(file)
            ArchiveFormat.TAR -> listTarEntries(file)
            ArchiveFormat.RAR -> listRarEntries(file)
        }
        if (list.size > MAX_ENTRIES) {
            Result.failure(IllegalStateException("压缩包条目过多（超过 $MAX_ENTRIES 项），暂不支持浏览"))
        } else {
            Result.success(list)
        }
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "无法读取压缩包"))
    }

    /**
     * 将扁平条目列表整理为按目录层级展开的树（目录优先、大小写不敏感按名称排序）。
     * 对于压缩包中未显式记录的中间目录会自动补齐。
     */
    fun buildTree(entries: List<ArchiveTreeEntry>): List<ArchiveTreeNode> {
        val map = LinkedHashMap<String, ArchiveTreeEntry>()
        val children = HashMap<String, MutableList<String>>()

        fun parentOf(path: String): String = path.substringBeforeLast('/', "")

        fun ensureDir(path: String) {
            if (path.isEmpty() || map.containsKey(path)) return
            val parent = parentOf(path)
            if (parent.isNotEmpty()) ensureDir(parent)
            map[path] = ArchiveTreeEntry(path, path.substringAfterLast('/'), true, 0L, 0L, 0L)
            children.getOrPut(parent) { mutableListOf() }.add(path)
        }

        for (raw in entries) {
            val name = raw.name.trim('/')
            if (name.isEmpty()) continue
            val parent = parentOf(name)
            if (parent.isNotEmpty()) ensureDir(parent)
            if (raw.isDirectory) {
                ensureDir(name)
                map[name] = map.getValue(name).copy(lastModified = raw.lastModified)
            } else if (!map.containsKey(name)) {
                val normalized = raw.copy(name = name, displayName = name.substringAfterLast('/'))
                map[name] = normalized
                children.getOrPut(parent) { mutableListOf() }.add(name)
            }
        }

        val out = ArrayList<ArchiveTreeNode>(map.size)
        fun visit(path: String, depth: Int) {
            val ordered = children[path].orEmpty()
                .map { map.getValue(it) }
                .sortedWith(compareBy<ArchiveTreeEntry> { !it.isDirectory }.thenBy { it.displayName.lowercase() })
            for (entry in ordered) {
                out.add(ArchiveTreeNode(entry, depth))
                if (entry.isDirectory) visit(entry.name, depth + 1)
            }
        }
        visit("", 0)
        return out
    }

    /** 按名称/路径关键字筛选节点（保留原层级深度用于缩进） */
    fun filterTree(nodes: List<ArchiveTreeNode>, query: String): List<ArchiveTreeNode> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return nodes
        return nodes.filter { it.entry.displayName.lowercase().contains(q) || it.entry.name.lowercase().contains(q) }
    }

    /** 统计某个选中路径集合命中的条目数量（用于提取进度总数） */
    fun countSelected(nodes: List<ArchiveTreeNode>, selected: Set<String>): Int {
        if (selected.isEmpty()) return 0
        return nodes.count { matchesSelection(it.entry, selected) }
    }

    private fun matchesSelection(entry: ArchiveTreeEntry, selected: Set<String>): Boolean {
        if (entry.name in selected) return true
        return selected.any { it.isNotEmpty() && entry.name.startsWith("$it/") }
    }

    /**
     * 读取单个条目内容（最多 [maxBytes] 字节）。条目不存在 / 已加密 / 不支持时返回失败。
     */
    fun readEntryBytes(
        file: File,
        format: ArchiveFormat,
        entryName: String,
        maxBytes: Int = MAX_PREVIEW_BYTES
    ): Result<ByteArray> {
        val target = entryName.trim('/')
        if (target.isEmpty()) return Result.failure(IllegalArgumentException("条目名称不能为空"))
        return try {
            val bytes: ByteArray? = when (format) {
                ArchiveFormat.ZIP -> openZipBest(file).use { zip ->
                    findZipEntry(zip, target)?.let { e ->
                        zip.getInputStream(e).use { it.readBounded(maxBytes) }
                    }
                }
                ArchiveFormat.SEVEN_ZIP -> SevenZFile(file).use { z ->
                    var found: ByteArray? = null
                    while (true) {
                        val entry = z.nextEntry ?: break
                        if (!entry.isDirectory && normalizeName(entry.name) == target) {
                            z.getInputStream(entry).use { found = it.readBounded(maxBytes) }
                            break
                        }
                    }
                    found
                }
                ArchiveFormat.TAR -> TarArchiveInputStream(BufferedInputStream(FileInputStream(file)), "UTF-8").use { tar ->
                    var found: ByteArray? = null
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        if (!entry.isDirectory && normalizeName(entry.name) == target) {
                            found = tar.readBounded(maxBytes)
                            break
                        }
                    }
                    found
                }
                ArchiveFormat.RAR -> RarArchive(file).use { rar ->
                    var found: ByteArray? = null
                    while (true) {
                        val header = rar.nextFileHeader() ?: break
                        if (!header.isDirectory && normalizeName(header.fileName ?: "") == target) {
                            rar.getInputStream(header).use { found = it.readBounded(maxBytes) }
                            break
                        }
                    }
                    found
                }
            }
            if (bytes != null) Result.success(bytes)
            else Result.failure(IllegalStateException("压缩包内找不到条目：$target"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "读取条目失败"))
        }
    }

    /**
     * 仅提取选中的条目（含其子项）到本地暂存目录 [stagingDir]：
     * - 不生成完整解压结果，未选中的条目不落盘；
     * - [isActive] 返回 false 时抛出取消异常并停止；
     * - [onProgress] 在每个条目处理前回调（done 已处理数、total 选中总数、当前条目名）。
     */
    fun extractSelectedEntries(
        file: File,
        format: ArchiveFormat,
        selected: Set<String>,
        stagingDir: File,
        isActive: () -> Boolean,
        onProgress: (done: Int, total: Int, current: String) -> Unit
    ): Result<Int> {
        if (selected.isEmpty()) return Result.success(0)
        return try {
            if (!stagingDir.exists() && !stagingDir.mkdirs()) {
                return Result.failure(IllegalStateException("无法创建临时目录"))
            }
            val total = when (format) {
                ArchiveFormat.ZIP -> openZipBest(file).use { zip ->
                    var c = 0
                    val en = zip.entries()
                    while (en.hasMoreElements()) {
                        val e = en.nextElement()
                        val normalized = normalizeName(e.name)
                        if (matchesSelectionName(normalized, selected)) c++
                    }
                    c
                }
                else -> selected.size.coerceAtLeast(1)
            }
            var done = 0

            fun beginEntry(name: String): Boolean {
                if (!isActive()) throw CancellationException("已取消提取")
                if (!matchesSelectionName(name, selected)) return false
                onProgress(done, total.coerceAtLeast(done + 1), name)
                return true
            }

            fun finishEntry(name: String, isDir: Boolean, open: () -> InputStream?) {
                val safe = safeStagingFile(stagingDir, name) ?: return
                if (isDir) {
                    safe.mkdirs()
                } else {
                    safe.parentFile?.mkdirs()
                    val input = open() ?: return
                    input.use { ins ->
                        FileOutputStream(safe).use { out -> ins.copyTo(out, bufferSize = 64 * 1024) }
                    }
                }
                done++
            }

            when (format) {
                ArchiveFormat.ZIP -> openZipBest(file).use { zip ->
                    val en = zip.entries()
                    while (en.hasMoreElements()) {
                        val entry = en.nextElement()
                        val normalized = normalizeName(entry.name)
                        if (!beginEntry(normalized)) continue
                        val isDir = entry.isDirectory || rawIsDirectoryName(entry.name)
                        finishEntry(normalized, isDir) { zip.getInputStream(entry) }
                    }
                }
                ArchiveFormat.SEVEN_ZIP -> SevenZFile(file).use { z ->
                    while (true) {
                        val entry = z.nextEntry ?: break
                        val normalized = normalizeName(entry.name)
                        if (!beginEntry(normalized)) continue
                        finishEntry(normalized, entry.isDirectory) { z.getInputStream(entry) }
                    }
                }
                ArchiveFormat.TAR -> TarArchiveInputStream(BufferedInputStream(FileInputStream(file)), "UTF-8").use { tar ->
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        val normalized = normalizeName(entry.name)
                        if (!beginEntry(normalized)) continue
                        finishEntry(normalized, entry.isDirectory) { tar }
                    }
                }
                ArchiveFormat.RAR -> RarArchive(file).use { rar ->
                    if (try {
                            rar.isEncrypted
                        } catch (_: Exception) {
                            false
                        }
                    ) {
                        return Result.failure(IllegalStateException("该 RAR 压缩包已加密，暂不支持提取"))
                    }
                    while (true) {
                        val header = rar.nextFileHeader() ?: break
                        val normalized = normalizeName(header.fileName ?: "")
                        if (!beginEntry(normalized)) continue
                        finishEntry(normalized, header.isDirectory) { rar.getInputStream(header) }
                    }
                }
            }
            Result.success(done)
        } catch (e: CancellationException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "提取失败"))
        }
    }

    private fun matchesSelectionName(name: String, selected: Set<String>): Boolean {
        if (name.isEmpty()) return false
        if (name.trimEnd('/') in selected) return true
        return selected.any { it.isNotEmpty() && name.startsWith("$it/") }
    }

    private fun safeStagingFile(stagingDir: File, rawName: String): File? {
        val clean = rawName.trim('/').replace('\\', '/')
        if (clean.isEmpty()) return null
        // 逐段过滤 .. / 空段，避免 Zip Slip
        val segments = clean.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        if (segments.isEmpty()) return null
        val root = try {
            stagingDir.canonicalFile
        } catch (_: Exception) {
            stagingDir.absoluteFile
        }
        val target = File(root, segments.joinToString(File.separator))
        return try {
            val canonical = target.canonicalFile
            if (canonical == root || canonical.path.startsWith(root.path + File.separator)) canonical else null
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeName(raw: String): String =
        raw.replace('\\', '/').trimStart('/').trimEnd('/')

    private fun rawIsDirectoryName(raw: String): Boolean =
        raw.endsWith("/") || raw.endsWith("\\")

    private fun findZipEntry(zip: ZipFile, target: String): java.util.zip.ZipEntry? {
        val en = zip.entries()
        while (en.hasMoreElements()) {
            val e = en.nextElement()
            if (!e.isDirectory && normalizeName(e.name) == target) return e
        }
        return null
    }

    private fun openZipBest(file: File): ZipFile {
        val utf8Zip = try {
            ZipFile(file, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
        if (utf8Zip != null) {
            var hasReplacement = false
            val en = utf8Zip.entries()
            while (en.hasMoreElements()) {
                if (en.nextElement().name.contains('\uFFFD')) {
                    hasReplacement = true
                    break
                }
            }
            if (!hasReplacement) return utf8Zip
            utf8Zip.close()
        }
        return ZipFile(file, Charset.forName("GBK"))
    }

    private fun listZipEntries(file: File): List<ArchiveTreeEntry> {
        val out = ArrayList<ArchiveTreeEntry>()
        openZipBest(file).use { zip ->
            val en = zip.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                val isDir = e.isDirectory || rawIsDirectoryName(e.name)
                val normalized = normalizeName(e.name)
                if (normalized.isEmpty()) continue
                out.add(
                    ArchiveTreeEntry(
                        name = normalized,
                        displayName = normalized.substringAfterLast('/'),
                        isDirectory = isDir,
                        size = if (isDir) 0L else e.size.coerceAtLeast(0L),
                        compressedSize = if (isDir) 0L else e.compressedSize.coerceAtLeast(0L),
                        lastModified = e.time
                    )
                )
            }
        }
        return out
    }

    private fun listSevenZEntries(file: File): List<ArchiveTreeEntry> {
        val out = ArrayList<ArchiveTreeEntry>()
        SevenZFile(file).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                val normalized = normalizeName(entry.name)
                if (normalized.isEmpty()) continue
                out.add(
                    ArchiveTreeEntry(
                        name = normalized,
                        displayName = normalized.substringAfterLast('/'),
                        isDirectory = entry.isDirectory,
                        size = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
                        compressedSize = -1L,
                        lastModified = entry.lastModifiedDate?.time ?: 0L
                    )
                )
            }
        }
        return out
    }

    private fun listTarEntries(file: File): List<ArchiveTreeEntry> {
        val out = ArrayList<ArchiveTreeEntry>()
        TarArchiveInputStream(BufferedInputStream(FileInputStream(file)), "UTF-8").use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val normalized = normalizeName(entry.name)
                if (normalized.isEmpty()) continue
                out.add(
                    ArchiveTreeEntry(
                        name = normalized,
                        displayName = normalized.substringAfterLast('/'),
                        isDirectory = entry.isDirectory,
                        size = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
                        compressedSize = -1L,
                        lastModified = entry.modTime?.time ?: 0L
                    )
                )
            }
        }
        return out
    }

    private fun listRarEntries(file: File): List<ArchiveTreeEntry> {
        val out = ArrayList<ArchiveTreeEntry>()
        RarArchive(file).use { rar ->
            if (try {
                    rar.isEncrypted
                } catch (_: Exception) {
                    false
                }
            ) {
                throw IllegalStateException("该 RAR 压缩包已加密，暂不支持浏览")
            }
            while (true) {
                val header = rar.nextFileHeader() ?: break
                val normalized = normalizeName(header.fileName ?: "")
                if (normalized.isEmpty()) continue
                out.add(
                    ArchiveTreeEntry(
                        name = normalized,
                        displayName = normalized.substringAfterLast('/'),
                        isDirectory = header.isDirectory,
                        size = if (header.isDirectory) 0L else header.fullUnpackSize.coerceAtLeast(0L),
                        compressedSize = if (header.isDirectory) 0L else header.fullPackSize.coerceAtLeast(0L),
                        lastModified = try {
                            header.lastModifiedTime?.toMillis() ?: 0L
                        } catch (_: Exception) {
                            0L
                        }
                    )
                )
            }
        }
        return out
    }

    private fun InputStream.readBounded(maxBytes: Int): ByteArray {
        val limit = maxBytes.coerceAtLeast(0)
        val out = ByteArrayOutputStream(minOf(limit, 16 * 1024).coerceAtLeast(64))
        val buf = ByteArray(16 * 1024)
        var remaining = limit
        while (remaining > 0) {
            val n = read(buf, 0, minOf(buf.size, remaining))
            if (n < 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }
}
