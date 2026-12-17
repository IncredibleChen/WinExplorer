package com.example.winexplorer

import android.system.Os
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/**
 * 本地文件扩展元数据（创建日期 / 作者）解析：
 * - 创建日期：优先 stat.st_ctime（Android 外置存储/F2FS 上可用），回退 NIO creationTime 与修改时间。
 * - 作者：Office Open XML 文档优先读取 docProps/core.xml 的 dc:creator；其余文件回退为系统所有者（uid 映射）。
 */
object FileMetadata {

    private val OFFICE_EXTS = setOf("docx", "docm", "xlsx", "xlsm", "pptx", "pptm")
    private const val MAX_OFFICE_META_BYTES = 64L * 1024 * 1024
    private const val MAX_CACHE_ENTRIES = 512

    private data class AuthorCacheEntry(val modified: Long, val size: Long, val creator: String)
    private val authorCache = ConcurrentHashMap<String, AuthorCacheEntry>()

    fun createdDateMillis(file: File): Long {
        val ctime = runCatching { Os.stat(file.path).st_ctime * 1000L }.getOrDefault(0L)
        if (ctime > 0L) return ctime
        val nio = runCatching {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java).creationTime().toMillis()
        }.getOrDefault(0L)
        return if (nio > 0L) nio else file.lastModified()
    }

    /** 作者：Office 文档优先取 core.xml 的 dc:creator，缺失时回退为系统所有者 */
    fun authorOf(file: File): String {
        if (file.name.substringAfterLast('.', "").lowercase() in OFFICE_EXTS) {
            val creator = officeCreatorOf(file)
            if (creator.isNotBlank()) return creator
        }
        return ownerOf(file)
    }

    /** 仅解析 Office 文档创建者元数据（带缓存）；非 Office 或解析失败返回空串 */
    fun officeCreatorOf(file: File): String {
        val ext = file.name.substringAfterLast('.', "").lowercase()
        if (ext !in OFFICE_EXTS) return ""
        val modified = file.lastModified()
        val size = file.length()
        authorCache[file.path]?.let { cached ->
            if (cached.modified == modified && cached.size == size) return cached.creator
        }
        val creator = runCatching { readOfficeCreator(file) }.getOrNull().orEmpty().trim()
        if (authorCache.size > MAX_CACHE_ENTRIES) authorCache.clear()
        authorCache[file.path] = AuthorCacheEntry(modified, size, creator)
        return creator
    }

    fun ownerOf(file: File): String {
        val uid = runCatching { Os.stat(file.path).st_uid }.getOrDefault(-1)
        return uidDisplayName(uid)
    }

    fun uidDisplayName(uid: Int): String = when {
        uid < 0 -> ""
        uid == 0 -> "root"
        uid == 1000 -> "system"
        uid == 1023 -> "media_rw"
        uid == 2000 -> "shell"
        uid >= 10000 -> "u0_a${uid - 10000}"
        else -> "uid $uid"
    }

    /** 创建成功后立即构造 FileItemParcel 时的快速元数据 */
    fun applyNewFileMetadata(file: File, created: Long = System.currentTimeMillis()): Pair<Long, String> {
        val createdTime = if (created > 0L) created else createdDateMillis(file)
        return createdTime to authorOf(file)
    }

    private fun readOfficeCreator(file: File): String {
        if (!file.isFile || file.length() <= 0L || file.length() > MAX_OFFICE_META_BYTES) return ""
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("docProps/core.xml") ?: return ""
            val raw = zip.getInputStream(entry).use { input ->
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (total < buf.size) {
                    val n = input.read(buf, total, buf.size - total)
                    if (n <= 0) break
                    total += n
                }
                String(buf, 0, total, Charsets.UTF_8)
            }
            val creator = Regex(
                """<(?:[A-Za-z0-9_]+:)?creator[^>]*>(.*?)</(?:[A-Za-z0-9_]+:)?creator>""",
                RegexOption.DOT_MATCHES_ALL
            ).find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            return decodeXmlEntities(creator)
        }
    }

    private fun decodeXmlEntities(input: String): String {
        if (input.isEmpty()) return ""
        return input
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }
}
