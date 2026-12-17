package com.example.winexplorer

import android.content.Context
import com.example.winexplorer.network.SmbClientManager
import com.github.junrar.Archive as RarArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * 支持的归档格式。RAR 为专有格式（无可用写入库），仅支持解压。
 */
enum class ArchiveFormat(val label: String, val extension: String, val canCreate: Boolean) {
    ZIP("ZIP", "zip", true),
    SEVEN_ZIP("7Z", "7z", true),
    TAR("TAR", "tar", true),
    RAR("RAR", "rar", false);

    companion object {
        /** 创建压缩包时可选格式（不含 RAR） */
        val createOptions: List<ArchiveFormat> = listOf(ZIP, SEVEN_ZIP, TAR)

        fun fromExtension(ext: String): ArchiveFormat? {
            val e = ext.trim().lowercase().removePrefix(".")
            return entries.firstOrNull { it.extension == e }
        }

        fun fromFileName(name: String): ArchiveFormat? {
            val ext = name.substringAfterLast('.', "").lowercase()
            return fromExtension(ext)
        }
    }
}

/**
 * 软件内多格式归档能力（ZIP / 7Z / TAR 创建与全格式解压，RAR 仅解压）：
 * - 支持将单个/多个文件或文件夹（含递归子目录）打包并写入当前目录；
 * - 解压时自动识别 UTF-8 / GBK 的 ZIP 条目名，并做 Zip Slip 越界防护；
 * - 兼容本地 / Shizuku 特权 / SAF 以及 SMB 网络路径作为来源或目标。
 */
object ArchiveManager {

    private const val MAX_DEPTH = 64

    // ---------------------------------------------------------------------
    // 命名辅助
    // ---------------------------------------------------------------------

    fun defaultArchiveBaseName(items: List<FileItemParcel>, currentPath: String): String {
        if (items.isEmpty()) return "压缩文件"
        if (items.size == 1) {
            val item = items.first()
            val base = if (!item.isDirectory) {
                val dot = item.name.lastIndexOf('.')
                if (dot > 0) item.name.substring(0, dot) else item.name
            } else {
                item.name
            }
            return base.ifBlank { "压缩文件" }
        }
        val dirName = currentPath.trimEnd('/').substringAfterLast('/')
        return dirName.ifBlank { "压缩文件" }
    }

    fun defaultArchiveName(items: List<FileItemParcel>, currentPath: String, format: ArchiveFormat): String {
        return "${defaultArchiveBaseName(items, currentPath)}.${format.extension}"
    }

    // ---------------------------------------------------------------------
    // 创建归档
    // ---------------------------------------------------------------------

    suspend fun createArchive(
        context: Context,
        destDirPath: String,
        archiveName: String,
        format: ArchiveFormat,
        sources: List<FileItemParcel>,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<FileItemParcel> = withContext(Dispatchers.IO) {
        if (!format.canCreate) {
            return@withContext Result.failure(
                IllegalArgumentException("${format.label} 为专有格式，仅支持解压，不支持创建压缩包")
            )
        }
        if (sources.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("没有可压缩的项目"))
        }
        val cleaned = archiveName.trim().replace('/', '_').replace('\\', '_')
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return@withContext Result.failure(IllegalArgumentException("压缩包名称非法"))
        }
        val suffix = ".${format.extension}"
        val finalName = if (cleaned.lowercase().endsWith(suffix)) cleaned else cleaned + suffix

        val tempFile = File(context.cacheDir, "winexplorer_arc_${System.currentTimeMillis()}.tmp")
        try {
            val sink = openSink(format, tempFile, shizukuManager, smbManager)
            sink.use { s ->
                for (source in sources) {
                    writeEntryRecursive(s, source, source.name, 0, shizukuManager, smbManager)
                }
                s.finish()
            }
            publishTempArchive(tempFile, destDirPath, finalName, shizukuManager, smbManager)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                tempFile.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun openSink(
        format: ArchiveFormat,
        tempFile: File,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): ArchiveSink {
        return when (format) {
            ArchiveFormat.ZIP -> ZipSink(
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile))),
                shizukuManager,
                smbManager
            )

            ArchiveFormat.SEVEN_ZIP -> SevenZSink(
                SevenZOutputFile(tempFile),
                shizukuManager,
                smbManager
            )

            ArchiveFormat.TAR -> {
                val tarOut = TarArchiveOutputStream(FileOutputStream(tempFile), "UTF-8")
                tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                tarOut.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                TarSink(tarOut, shizukuManager, smbManager)
            }

            else -> throw IllegalArgumentException("${format.label} 不支持创建压缩包")
        }
    }

    private interface ArchiveSink : Closeable {
        suspend fun addDirectory(entryName: String, lastModified: Long)
        suspend fun addFile(entryName: String, item: FileItemParcel)
        fun finish()
    }

    private class ZipSink(
        private val zos: ZipOutputStream,
        private val shizukuManager: ShizukuServiceManager,
        private val smbManager: SmbClientManager
    ) : ArchiveSink {
        override suspend fun addDirectory(entryName: String, lastModified: Long) {
            zos.putNextEntry(ZipEntry("$entryName/"))
            zos.closeEntry()
        }

        override suspend fun addFile(entryName: String, item: FileItemParcel) {
            zos.putNextEntry(ZipEntry(entryName))
            try {
                copyItemData(item, zos, shizukuManager, smbManager).getOrElse { throw it }
            } finally {
                zos.closeEntry()
            }
        }

        override fun finish() {
            zos.finish()
        }

        override fun close() {
            zos.close()
        }
    }

    private class SevenZSink(
        private val out: SevenZOutputFile,
        private val shizukuManager: ShizukuServiceManager,
        private val smbManager: SmbClientManager
    ) : ArchiveSink {
        override suspend fun addDirectory(entryName: String, lastModified: Long) {
            val entry = SevenZArchiveEntry()
            entry.setName("$entryName/")
            entry.setDirectory(true)
            entry.setHasStream(false)
            if (lastModified > 0L) entry.setLastModifiedDate(Date(lastModified))
            out.putArchiveEntry(entry)
            out.closeArchiveEntry()
        }

        override suspend fun addFile(entryName: String, item: FileItemParcel) {
            val entry = SevenZArchiveEntry()
            entry.setName(entryName)
            entry.setDirectory(false)
            entry.setHasStream(true)
            if (item.size > 0L) entry.setSize(item.size)
            if (item.lastModified > 0L) entry.setLastModifiedDate(Date(item.lastModified))
            out.putArchiveEntry(entry)
            // 将 SevenZOutputFile 适配为 OutputStream，供 SMB/本地统一写入
            val entryOut = object : OutputStream() {
                override fun write(b: Int) {
                    out.write(b)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun flush() {}
                override fun close() {}
            }
            try {
                copyItemData(item, entryOut, shizukuManager, smbManager).getOrElse { throw it }
            } finally {
                out.closeArchiveEntry()
            }
        }

        override fun finish() {
            out.finish()
        }

        override fun close() {
            out.close()
        }
    }

    private class TarSink(
        private val out: TarArchiveOutputStream,
        private val shizukuManager: ShizukuServiceManager,
        private val smbManager: SmbClientManager
    ) : ArchiveSink {
        override suspend fun addDirectory(entryName: String, lastModified: Long) {
            val entry = TarArchiveEntry("$entryName/")
            entry.setSize(0L)
            if (lastModified > 0L) entry.setModTime(lastModified)
            out.putArchiveEntry(entry)
            out.closeArchiveEntry()
        }

        override suspend fun addFile(entryName: String, item: FileItemParcel) {
            val size = resolveAccurateSize(item, shizukuManager)
            val entry = TarArchiveEntry(entryName)
            entry.setSize(size)
            if (item.lastModified > 0L) entry.setModTime(item.lastModified)
            out.putArchiveEntry(entry)
            try {
                copyItemData(item, out, shizukuManager, smbManager).getOrElse { throw it }
            } finally {
                out.closeArchiveEntry()
            }
        }

        override fun finish() {
            out.finish()
        }

        override fun close() {
            out.close()
        }
    }

    private fun resolveAccurateSize(item: FileItemParcel, shizukuManager: ShizukuServiceManager): Long {
        if (item.path.startsWith(ExplorerUiState.SMB_PREFIX)) return item.size
        val stat = shizukuManager.statFileSync(item.path)
        return if (stat != null && !stat.isDirectory) stat.size else item.size
    }

    private suspend fun copyItemData(
        item: FileItemParcel,
        out: OutputStream,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<Unit> {
        return if (item.path.startsWith(ExplorerUiState.SMB_PREFIX)) {
            smbManager.downloadToStream(item.path, out)
        } else {
            val input = shizukuManager.openReadStreamSync(item.path).getOrElse { return Result.failure(it) }
            input.use { ins ->
                ins.copyTo(out, bufferSize = 64 * 1024)
            }
            Result.success(Unit)
        }
    }

    private suspend fun writeEntryRecursive(
        sink: ArchiveSink,
        item: FileItemParcel,
        entryName: String,
        depth: Int,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ) {
        if (depth > MAX_DEPTH) {
            throw IllegalStateException("目录层级过深，已停止压缩: ${item.name}")
        }
        val cleanEntry = entryName.trim('/').replace('\\', '/')
        if (cleanEntry.isEmpty()) return

        if (item.isDirectory) {
            sink.addDirectory(cleanEntry, item.lastModified)
            val children = listChildren(item.path, shizukuManager, smbManager).getOrElse { throw it }
            for (child in children) {
                writeEntryRecursive(sink, child, "$cleanEntry/${child.name}", depth + 1, shizukuManager, smbManager)
            }
        } else {
            sink.addFile(cleanEntry, item)
        }
    }

    /**
     * 将临时归档文件写入目标目录：SMB 走上传，本地/Shizuku/SAF 走 writeStreamSync。
     */
    private suspend fun publishTempArchive(
        tempFile: File,
        destDirPath: String,
        finalName: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<FileItemParcel> {
        return if (destDirPath.startsWith(ExplorerUiState.SMB_PREFIX)) {
            val upload = FileInputStream(tempFile).use { input ->
                smbManager.uploadFromStream(destDirPath, finalName, input)
            }
            upload.map {
                val listed = smbManager.listDirectory(destDirPath).getOrNull().orEmpty()
                listed.firstOrNull { it.name == finalName }
                    ?: listed
                        .filter { !it.isDirectory && ArchiveFormat.fromFileName(it.name) != null }
                        .maxByOrNull { it.lastModified }
                    ?: FileItemParcel(
                        name = finalName,
                        path = "${destDirPath.trimEnd('/')}/$finalName",
                        isDirectory = false,
                        size = tempFile.length(),
                        lastModified = System.currentTimeMillis(),
                        isHidden = finalName.startsWith("."),
                        createdDate = System.currentTimeMillis()
                    )
            }
        } else {
            FileInputStream(tempFile).use { input ->
                shizukuManager.writeStreamSync(
                    destDirPath = destDirPath,
                    fileName = finalName,
                    input = input,
                    overwrite = false
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // 解压归档
    // ---------------------------------------------------------------------

    /**
     * 解压 [archive]（ZIP / 7Z / TAR / RAR）到 [destParentPath]/[targetFolderName]。
     */
    suspend fun extractArchive(
        context: Context,
        archive: FileItemParcel,
        destParentPath: String,
        targetFolderName: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<FileItemParcel> = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archive.name)
            ?: return@withContext Result.failure(
                IllegalArgumentException("不支持的压缩格式：仅支持 zip / 7z / tar / rar")
            )
        if (archive.isDirectory) {
            return@withContext Result.failure(IllegalArgumentException("请选择压缩包文件"))
        }
        val folderName = sanitizeSingleName(targetFolderName)
            ?: return@withContext Result.failure(IllegalArgumentException("目标文件夹名称非法"))
        val existing = listChildren(destParentPath, shizukuManager, smbManager).getOrNull().orEmpty()
        if (existing.any { it.name.equals(folderName, ignoreCase = true) }) {
            return@withContext Result.failure(
                IllegalStateException("当前目录已存在同名项目：$folderName，请更换一个文件夹名称")
            )
        }

        val tempFile = File(context.cacheDir, "winexplorer_unzip_${System.currentTimeMillis()}.tmp")
        var createdRoot: String? = null
        try {
            // 1. 实体化为本地临时文件（SMB / 受限路径统一交给各格式读取器）
            if (archive.path.startsWith(ExplorerUiState.SMB_PREFIX)) {
                smbManager.downloadToLocalFile(archive.path, tempFile).getOrElse { throw it }
            } else {
                val input = shizukuManager.openReadStreamSync(archive.path).getOrElse { throw it }
                input.use { ins ->
                    FileOutputStream(tempFile).use { out ->
                        ins.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
            }

            // 2. 创建解压根目录
            ensureDirectory(destParentPath, folderName, shizukuManager, smbManager).getOrElse { throw it }
            val rootPath = joinPath(destParentPath, folderName)
            createdRoot = rootPath

            // 3. 按格式分发解压
            when (format) {
                ArchiveFormat.ZIP -> extractZipEntries(tempFile, rootPath, shizukuManager, smbManager)
                ArchiveFormat.SEVEN_ZIP -> extractSevenZEntries(tempFile, rootPath, shizukuManager, smbManager)
                ArchiveFormat.TAR -> extractTarEntries(tempFile, rootPath, shizukuManager, smbManager)
                ArchiveFormat.RAR -> extractRarEntries(tempFile, rootPath, shizukuManager, smbManager)
            }

            Result.success(
                FileItemParcel(
                    name = folderName,
                    path = rootPath,
                    isDirectory = true,
                    size = 0L,
                    lastModified = System.currentTimeMillis(),
                    isHidden = folderName.startsWith("."),
                    createdDate = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            // 回滚：删除本次已创建的根目录，避免留下半截解压结果
            val root = createdRoot
            if (root != null) {
                try {
                    if (root.startsWith(ExplorerUiState.SMB_PREFIX)) {
                        smbManager.deleteItem(root)
                    } else {
                        shizukuManager.deletePathSync(root)
                    }
                } catch (_: Exception) {
                }
            }
            Result.failure(e)
        } finally {
            try {
                tempFile.delete()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun extractZipEntries(
        tempFile: File,
        rootPath: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ) {
        val zipFile = try {
            openZipFileWithBestCharset(tempFile)
        } catch (e: Exception) {
            throw IllegalStateException("无法解析 ZIP 压缩包：${e.message ?: "文件损坏或格式不支持"}")
        }
        zipFile.use { zip ->
            val entries = mutableListOf<ZipEntry>()
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                entries.add(enumeration.nextElement())
            }
            if (entries.isEmpty()) throw IllegalStateException("压缩包为空")
            for (entry in entries) {
                val safePath = sanitizeEntryName(entry.name) ?: continue
                if (entry.isDirectory) {
                    ensureDirectories(rootPath, safePath, shizukuManager, smbManager).getOrElse { throw it }
                    continue
                }
                val target = prepareFileTarget(rootPath, safePath, shizukuManager, smbManager)
                zip.getInputStream(entry).use { entryStream ->
                    writeStreamToDir(target.first, target.second, entryStream, shizukuManager, smbManager)
                        .getOrElse { throw it }
                }
            }
        }
    }

    private suspend fun extractSevenZEntries(
        tempFile: File,
        rootPath: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ) {
        val sevenZ = try {
            SevenZFile(tempFile)
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val hint = if (msg.contains("encrypt", true) || msg.contains("password", true)) {
                "该 7z 压缩包已加密，暂不支持带密码解压"
            } else {
                "无法解析 7z 压缩包：${msg.ifBlank { "文件损坏或格式不支持" }}"
            }
            throw IllegalStateException(hint)
        }
        sevenZ.use { z ->
            var count = 0
            while (true) {
                val entry = try {
                    z.nextEntry
                } catch (e: Exception) {
                    throw IllegalStateException("7z 压缩包读取失败：${e.message ?: "文件损坏或已加密"}")
                } ?: break
                count++
                val safePath = sanitizeEntryName(entry.name) ?: continue
                if (entry.isDirectory) {
                    ensureDirectories(rootPath, safePath, shizukuManager, smbManager).getOrElse { throw it }
                    continue
                }
                val target = prepareFileTarget(rootPath, safePath, shizukuManager, smbManager)
                val input = try {
                    z.getInputStream(entry)
                } catch (e: Exception) {
                    throw IllegalStateException("7z 条目“${entry.name}”读取失败：${e.message ?: "文件损坏或已加密"}")
                }
                input.use { entryStream ->
                    writeStreamToDir(target.first, target.second, entryStream, shizukuManager, smbManager)
                        .getOrElse { throw it }
                }
            }
            if (count == 0) throw IllegalStateException("压缩包为空")
        }
    }

    private suspend fun extractTarEntries(
        tempFile: File,
        rootPath: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ) {
        val tarIn = try {
            TarArchiveInputStream(BufferedInputStream(FileInputStream(tempFile)), "UTF-8")
        } catch (e: Exception) {
            throw IllegalStateException("无法解析 TAR 归档：${e.message ?: "文件损坏或格式不支持"}")
        }
        tarIn.use { tar ->
            var count = 0
            while (true) {
                val entry = try {
                    tar.nextEntry
                } catch (e: Exception) {
                    throw IllegalStateException("TAR 归档读取失败：${e.message ?: "文件损坏或格式不支持"}")
                } ?: break
                count++
                val safePath = sanitizeEntryName(entry.name) ?: continue
                if (entry.isDirectory) {
                    ensureDirectories(rootPath, safePath, shizukuManager, smbManager).getOrElse { throw it }
                    continue
                }
                // 跳过符号链接 / 硬链接等非普通文件条目，避免越界风险
                if (!entry.isFile) continue
                val target = prepareFileTarget(rootPath, safePath, shizukuManager, smbManager)
                writeStreamToDir(target.first, target.second, tar, shizukuManager, smbManager)
                    .getOrElse { throw it }
            }
            if (count == 0) throw IllegalStateException("压缩包为空")
        }
    }

    private suspend fun extractRarEntries(
        tempFile: File,
        rootPath: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ) {
        val archive = try {
            RarArchive(tempFile)
        } catch (e: Exception) {
            throw IllegalStateException("无法解析 RAR 压缩包：${e.message ?: "文件损坏或格式不支持"}")
        }
        archive.use { rar ->
            val encrypted = try {
                rar.isEncrypted
            } catch (_: Exception) {
                false
            }
            if (encrypted) {
                throw IllegalStateException("该 RAR 压缩包已加密，暂不支持带密码解压")
            }
            var count = 0
            while (true) {
                val header = try {
                    rar.nextFileHeader()
                } catch (e: Exception) {
                    throw IllegalStateException("RAR 压缩包读取失败：${e.message ?: "文件损坏或格式不支持"}")
                } ?: break
                count++
                val safePath = sanitizeEntryName(header.fileName ?: "") ?: continue
                if (header.isDirectory) {
                    ensureDirectories(rootPath, safePath, shizukuManager, smbManager).getOrElse { throw it }
                    continue
                }
                val target = prepareFileTarget(rootPath, safePath, shizukuManager, smbManager)
                val input = try {
                    rar.getInputStream(header)
                } catch (e: Exception) {
                    throw IllegalStateException("RAR 条目“${header.fileName}”读取失败：${e.message ?: "文件损坏或已加密"}")
                }
                input.use { entryStream ->
                    writeStreamToDir(target.first, target.second, entryStream, shizukuManager, smbManager)
                        .getOrElse { throw it }
                }
            }
            if (count == 0) throw IllegalStateException("压缩包为空")
        }
    }

    /**
     * 根据安全相对路径创建父目录，返回 (目标目录绝对/网络路径, 文件名)。
     */
    private suspend fun prepareFileTarget(
        rootPath: String,
        safePath: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Pair<String, String> {
        val parentRel = safePath.substringBeforeLast('/', "")
        if (parentRel.isNotEmpty()) {
            ensureDirectories(rootPath, parentRel, shizukuManager, smbManager).getOrElse { throw it }
        }
        val targetDir = if (parentRel.isEmpty()) rootPath else joinPath(rootPath, parentRel)
        return targetDir to safePath.substringAfterLast('/')
    }

    // ---------------------------------------------------------------------
    // 通用辅助
    // ---------------------------------------------------------------------

    private suspend fun listChildren(
        path: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<List<FileItemParcel>> {
        return if (path.startsWith(ExplorerUiState.SMB_PREFIX)) {
            smbManager.listDirectory(path)
        } else {
            shizukuManager.listDirectory(path)
        }
    }

    private fun sanitizeSingleName(raw: String): String? {
        val name = raw.trim()
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.contains('/') || name.contains('\\')) return null
        return name
    }

    /**
     * 归一化归档条目路径并拒绝越界路径；返回 null 表示该条目应被跳过。
     */
    private fun sanitizeEntryName(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trim()
        if (normalized.isEmpty()) return null
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    private fun joinPath(parent: String, child: String): String {
        return if (parent.endsWith("/")) "$parent$child" else "$parent/$child"
    }

    /**
     * 优先按 UTF-8 打开 ZIP；若条目名出现替换符（�）则回退到 GBK 重新解析。
     */
    private fun openZipFileWithBestCharset(file: File): ZipFile {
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

    private suspend fun ensureDirectory(
        parentPath: String,
        name: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<Unit> {
        val children = listChildren(parentPath, shizukuManager, smbManager).getOrNull()
        if (children?.any { it.isDirectory && it.name == name } == true) return Result.success(Unit)
        return if (parentPath.startsWith(ExplorerUiState.SMB_PREFIX)) {
            smbManager.createDirectory(parentPath, name)
        } else {
            shizukuManager.createDirectory(parentPath, name)
        }
    }

    private suspend fun ensureDirectories(
        rootPath: String,
        relativeDir: String,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<Unit> {
        var current = rootPath
        for (part in relativeDir.split('/')) {
            if (part.isEmpty() || part == ".") continue
            ensureDirectory(current, part, shizukuManager, smbManager).getOrElse { return Result.failure(it) }
            current = joinPath(current, part)
        }
        return Result.success(Unit)
    }

    private suspend fun writeStreamToDir(
        targetDir: String,
        fileName: String,
        input: InputStream,
        shizukuManager: ShizukuServiceManager,
        smbManager: SmbClientManager
    ): Result<Unit> {
        return if (targetDir.startsWith(ExplorerUiState.SMB_PREFIX)) {
            smbManager.uploadFromStream(targetDir, fileName, input)
        } else {
            shizukuManager.writeStreamSync(targetDir, fileName, input, overwrite = true).map { Unit }
        }
    }
}
