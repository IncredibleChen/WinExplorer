package com.example.winexplorer

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/**
 * 内容搜索文本提取与匹配：
 * - 文本/代码/配置类文件：流式解码检索，自动识别 UTF-8（含 BOM）/ UTF-16 / GBK
 * - Office Open XML（docx / xlsx / pptx 等）：从压缩包 XML 中剥离标签后检索正文
 * - 全程基于 InputStream，可通过 Shizuku / SAF / SMB 缓存文件统一读取
 */
object ContentSearch {

    val TEXT_EXTENSIONS: Set<String> = setOf(
        "txt", "md", "markdown", "log", "json", "xml", "csv", "tsv",
        "ini", "cfg", "conf", "config", "yaml", "yml", "toml", "properties", "env",
        "kt", "kts", "java", "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "less",
        "py", "sh", "bash", "bat", "cmd", "ps1", "c", "h", "cpp", "hpp", "cc", "cs",
        "go", "rs", "php", "rb", "swift", "lua", "r", "sql", "gradle", "pro",
        "vue", "svelte", "srt", "ass", "vtt", "tex"
    )

    val OFFICE_EXTENSIONS: Set<String> = setOf(
        "docx", "docm", "xlsx", "xlsm", "pptx", "pptm"
    )

    /** 本地 / Shizuku / SAF 文件内容搜索体积上限：32 MB */
    const val MAX_LOCAL_BYTES: Long = 32L * 1024 * 1024

    /** SMB 网络路径仅下载并检索不超过 4 MB 的候选文件 */
    const val MAX_SMB_BYTES: Long = 4L * 1024 * 1024

    private const val MAX_OFFICE_ENTRY_CHARS = 4 * 1024 * 1024
    private const val MAX_OFFICE_TOTAL_CHARS = 24 * 1024 * 1024

    fun isSearchableExtension(ext: String): Boolean =
        ext.lowercase() in TEXT_EXTENSIONS || ext.lowercase() in OFFICE_EXTENSIONS

    fun searchFile(
        file: File,
        ext: String,
        query: String,
        maxBytes: Long,
        isActive: () -> Boolean = { true }
    ): Boolean {
        val q = query.trim()
        if (q.isEmpty() || !file.isFile || file.length() <= 0L || file.length() > maxBytes) return false
        return runCatching {
            file.inputStream().buffered(16 * 1024).use { stream ->
                searchStream(stream, ext, q, maxBytes, isActive)
            }
        }.getOrDefault(false)
    }

    fun searchStream(
        stream: InputStream,
        ext: String,
        query: String,
        maxBytes: Long,
        isActive: () -> Boolean = { true }
    ): Boolean {
        val q = query.trim()
        if (q.isEmpty() || !isActive()) return false
        val cleanExt = ext.lowercase()
        return runCatching {
            if (cleanExt in OFFICE_EXTENSIONS) {
                searchOffice(stream, cleanExt, q, isActive)
            } else {
                searchText(stream, q, maxBytes, isActive)
            }
        }.getOrDefault(false)
    }

    private fun searchText(
        input: InputStream,
        query: String,
        maxBytes: Long,
        isActive: () -> Boolean
    ): Boolean {
        val limited = LimitedInputStream(input, maxBytes)
        val buffered = BufferedInputStream(limited, 16 * 1024)
        buffered.mark(8192)
        val head = ByteArray(8192)
        val headLen = readUpTo(buffered, head)
        buffered.reset()
        val charset = detectCharset(head, headLen)
        val reader = InputStreamReader(buffered, charset)
        val queryLen = query.length
        val buf = CharArray(16 * 1024)
        val carry = StringBuilder()
        while (true) {
            if (!isActive()) return false
            val n = reader.read(buf)
            if (n <= 0) break
            carry.append(buf, 0, n)
            if (carry.contains(query, ignoreCase = true)) return true
            val keep = (queryLen - 1).coerceAtLeast(0)
            if (keep == 0) {
                carry.setLength(0)
            } else if (carry.length > keep) {
                carry.delete(0, carry.length - keep)
            }
        }
        return false
    }

    /**
     * 读取文本预览（带编码探测与字节上限），供右侧预览窗格使用。
     */
    fun readPreviewText(file: java.io.File, maxBytes: Int = 64 * 1024): String {
        if (!file.isFile || file.length() <= 0L) return ""
        return runCatching {
            file.inputStream().buffered(16 * 1024).use { raw ->
                val limited = LimitedInputStream(raw, maxBytes.toLong())
                val buffered = BufferedInputStream(limited, 16 * 1024)
                buffered.mark(8192)
                val head = ByteArray(8192)
                val headLen = readUpTo(buffered, head)
                buffered.reset()
                val charset = detectCharset(head, headLen)
                InputStreamReader(buffered, charset).use { reader ->
                    val out = CharArray(4096)
                    val sb = StringBuilder()
                    while (true) {
                        val n = reader.read(out)
                        if (n <= 0) break
                        sb.append(out, 0, n)
                    }
                    sb.toString()
                }
            }
        }.getOrDefault("")
    }

    private fun detectCharset(head: ByteArray, len: Int): Charset {
        if (len <= 0) return Charsets.UTF_8
        if (len >= 3 &&
            head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()
        ) return Charsets.UTF_8
        if (len >= 2) {
            val b0 = head[0].toInt() and 0xFF
            val b1 = head[1].toInt() and 0xFF
            if ((b0 == 0xFF && b1 == 0xFE) || (b0 == 0xFE && b1 == 0xFF)) return Charsets.UTF_16
        }
        val sampleLen = if (len >= 8192) len - 3 else len
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(head, 0, sampleLen))
            Charsets.UTF_8
        } catch (_: Exception) {
            runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.UTF_8)
        }
    }

    private fun searchOffice(
        input: InputStream,
        ext: String,
        query: String,
        isActive: () -> Boolean
    ): Boolean {
        val entryFilter: (String) -> Boolean = when (ext) {
            "docx", "docm" -> { name ->
                name == "word/document.xml" ||
                    (name.startsWith("word/") && name.endsWith(".xml") &&
                        (name.contains("header") || name.contains("footer") ||
                            name.contains("footnotes") || name.contains("endnotes")))
            }
            "xlsx", "xlsm" -> { name ->
                name == "xl/sharedStrings.xml" ||
                    (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
            }
            else -> { name ->
                (name.startsWith("ppt/slides/") || name.startsWith("ppt/notesSlides/")) &&
                    name.endsWith(".xml")
            }
        }
        val zip = ZipInputStream(BufferedInputStream(input, 32 * 1024))
        var totalChars = 0
        var entry = zip.nextEntry
        while (entry != null) {
            if (!isActive()) return false
            if (!entry.isDirectory && entryFilter(entry.name)) {
                val xml = readEntryText(zip, isActive) ?: return false
                totalChars += xml.length
                if (totalChars > MAX_OFFICE_TOTAL_CHARS) return false
                val plainText = stripXml(xml)
                if (plainText.contains(query, ignoreCase = true)) return true
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
        return false
    }

    /** 读取当前 ZipEntry 的文本；超过单条上限时返回 null 以中止并避免压缩炸弹 */
    private fun readEntryText(zip: ZipInputStream, isActive: () -> Boolean): String? {
        val reader = InputStreamReader(zip, Charsets.UTF_8)
        val buf = CharArray(8 * 1024)
        val out = StringBuilder()
        while (true) {
            if (!isActive()) return null
            val n = reader.read(buf)
            if (n <= 0) break
            if (out.length + n > MAX_OFFICE_ENTRY_CHARS) return null
            out.append(buf, 0, n)
        }
        return out.toString()
    }

    private fun stripXml(xml: String): String {
        val noTags = xml.replace(Regex("<[^>]+>"), "")
        return noTags
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("_x000D_", " ")
    }

    private fun readUpTo(input: InputStream, out: ByteArray): Int {
        var total = 0
        while (total < out.size) {
            val n = input.read(out, total, out.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    /** 限制最多读取 maxBytes 字节的输入流 */
    private class LimitedInputStream(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
        private var consumed = 0L
        override fun read(): Int {
            if (consumed >= maxBytes) return -1
            val b = super.read()
            if (b >= 0) consumed++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (consumed >= maxBytes) return -1
            val allow = minOf(len.toLong(), maxBytes - consumed).toInt()
            if (allow <= 0) return -1
            val n = super.read(b, off, allow)
            if (n > 0) consumed += n
            return n
        }

        override fun skip(n: Long): Long {
            val allow = minOf(n, maxBytes - consumed).coerceAtLeast(0L)
            val skipped = super.skip(allow)
            if (skipped > 0) consumed += skipped
            return skipped
        }
    }
}
