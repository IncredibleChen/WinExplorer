package com.example.winexplorer

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 文本文件编码（支持 BOM 检测与 GBK 回退） */
enum class TextEncoding(val label: String, val charsetName: String, val bom: ByteArray) {
    UTF8("UTF-8", "UTF-8", byteArrayOf()),
    UTF8_BOM("UTF-8 (BOM)", "UTF-8", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())),
    UTF16_LE("UTF-16 LE", "UTF-16LE", byteArrayOf(0xFF.toByte(), 0xFE.toByte())),
    UTF16_BE("UTF-16 BE", "UTF-16BE", byteArrayOf(0xFE.toByte(), 0xFF.toByte())),
    GBK("GBK", "GBK", byteArrayOf());

    val charset: Charset get() = Charset.forName(charsetName)
}

enum class SyntaxKind { KEYWORD, STRING, COMMENT, NUMBER }

data class SyntaxSpan(val start: Int, val end: Int, val kind: SyntaxKind)

data class DecodedText(val text: String, val encoding: TextEncoding, val truncated: Boolean = false)

private fun words(s: String): Set<String> = s.split(' ').filter { it.isNotEmpty() }.toSet()

private val KW_C = words(
    "auto break case char const continue default do double else enum extern float for goto if " +
        "inline int long register return short signed sizeof static struct switch typedef union " +
        "unsigned void volatile while class public private protected virtual override namespace template " +
        "using new delete this true false null nullptr import package interface extends implements " +
        "throw throws try catch finally fn let mut pub use impl trait mod match loop where type " +
        "func var go defer chan map range select fallthrough val fun object when is as in out by " +
        "companion data sealed suspend import internal open abstract final lateinit vararg reified " +
        "constructor init get set super"
)
private val KW_KOTLIN = words(
    "package import class interface object fun val var if else when for while do return break continue " +
        "in is as by constructor init this super null true false try catch finally throw " +
        "private protected public internal open abstract final override sealed data enum " +
        "companion suspend inline noinline crossinline vararg lateinit const annotation " +
        "out where typealias reified operator infix tailrec external expect actual value"
)
private val KW_JAVA = words(
    "package import public private protected class interface enum extends implements abstract final " +
        "static synchronized native transient volatile strictfp return if else for while do switch case " +
        "default break continue try catch finally throw throws new this super null true false " +
        "instanceof int long double float boolean char byte short void var record sealed permits yield"
)
private val KW_JS = words(
    "const let var function return if else for while do switch case default break continue " +
        "new delete typeof instanceof in of class extends super this null undefined true false " +
        "import export from as async await try catch finally throw yield void static get set " +
        "interface type enum implements readonly declare namespace module"
)
private val KW_PYTHON = words(
    "def class import from as return if elif else for while break continue pass with as try except " +
        "finally raise in is not and or lambda global nonlocal yield assert del async await None True False self"
)
private val KW_SHELL = words(
    "if then else elif fi for in do done while until case esac function return export local readonly " +
        "unset shift source alias echo printf cd pwd exit set trap test true false"
)
private val KW_JSON = words("true false null")
private val KW_SQL = words(
    "select from where insert into values update set delete create table drop alter index view join " +
        "left right inner outer on as group by order having limit offset distinct union all and or not " +
        "null is in like between exists primary key foreign references default commit rollback begin end"
)
private val KW_MARKUP = words("DOCTYPE html head body meta title link script style div span class id")

private val KW_SQL_LOWER = KW_SQL.map { it.lowercase() }.toSet()

private val KW_SHELL_PREFIXES = words("echo cat ls cd mkdir rm cp mv grep sed awk find tar chmod chown ps kill")

/** 支持基础语法高亮的语言（按扩展名识别） */
enum class SyntaxLanguage(
    val label: String,
    val extensions: Set<String>,
    val keywords: Set<String>,
    val lineComments: List<String>,
    val blockComments: List<Pair<String, String>>,
    val stringDelimiters: List<String>,
    val caseInsensitiveKeywords: Boolean = false
) {
    PLAIN("纯文本", emptySet(), emptySet(), emptyList(), emptyList(), emptyList()),
    KOTLIN(
        "Kotlin", setOf("kt", "kts"), KW_KOTLIN, listOf("//"), listOf("/*" to "*/"),
        listOf("\"\"\"", "\"", "'")
    ),
    JAVA(
        "Java", setOf("java"), KW_JAVA, listOf("//"), listOf("/*" to "*/"),
        listOf("\"\"\"", "\"", "'")
    ),
    C_FAMILY(
        "C/C++/Go/Rust", setOf("c", "h", "cpp", "cc", "cxx", "hpp", "cs", "go", "rs", "swift", "dart"),
        KW_C, listOf("//"), listOf("/*" to "*/"), listOf("\"", "'")
    ),
    JAVASCRIPT(
        "JavaScript/TypeScript", setOf("js", "jsx", "ts", "tsx", "mjs", "cjs"),
        KW_JS, listOf("//"), listOf("/*" to "*/"), listOf("`", "\"", "'")
    ),
    PYTHON(
        "Python", setOf("py", "pyw"), KW_PYTHON, listOf("#"), emptyList(),
        listOf("\"\"\"", "'''", "\"", "'")
    ),
    SHELL(
        "Shell", setOf("sh", "bash", "zsh", "ash", "conf", "cfg", "ini", "properties", "gitignore", "env"),
        KW_SHELL + KW_SHELL_PREFIXES, listOf("#"), emptyList(), listOf("\"", "'")
    ),
    JSON(
        "JSON", setOf("json", "jsonc"), KW_JSON, listOf("//"), listOf("/*" to "*/"),
        listOf("\"")
    ),
    MARKUP(
        "XML/HTML", setOf("xml", "html", "htm", "xhtml", "svg", "vue"), KW_MARKUP,
        emptyList(), listOf("<!--" to "-->"), listOf("\"", "'")
    ),
    MARKDOWN(
        "Markdown", setOf("md", "markdown", "mdown"), emptySet(), emptyList(), emptyList(),
        listOf("`", "\"")
    ),
    YAML(
        "YAML", setOf("yaml", "yml"), emptySet(), listOf("#"), emptyList(), listOf("\"", "'")
    ),
    SQL(
        "SQL", setOf("sql"), KW_SQL_LOWER, listOf("--"), listOf("/*" to "*/"),
        listOf("'", "\""), caseInsensitiveKeywords = true
    );

    companion object {
        /** 可尝试用内置编辑器打开的文本扩展名（未列出的文件也可由用户手动尝试） */
        val editableExtensions: Set<String> = setOf(
            "txt", "text", "log", "md", "markdown", "csv", "tsv", "json", "jsonc", "xml", "html", "htm",
            "css", "scss", "less", "js", "jsx", "ts", "tsx", "mjs", "cjs", "kt", "kts", "java", "gradle",
            "properties", "pro", "ini", "cfg", "conf", "yaml", "yml", "toml", "sh", "bash", "zsh", "bat",
            "cmd", "ps1", "py", "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs", "swift", "dart", "php",
            "rb", "lua", "sql", "vue", "svelte", "svg", "gitignore", "env", "editorconfig", "lock",
            "m3u", "pls", "srt", "vtt", "asc", "pem", "crt"
        )

        fun fromExtension(ext: String): SyntaxLanguage {
            val e = ext.trim().lowercase().removePrefix(".")
            if (e.isEmpty()) return PLAIN
            return entries.firstOrNull { e in it.extensions } ?: PLAIN
        }

        fun forFileName(fileName: String): SyntaxLanguage {
            val lower = fileName.lowercase()
            val ext = lower.substringAfterLast('.', "")
            return when {
                lower == "dockerfile" || lower.startsWith("makefile") || lower == ".bashrc" ||
                    lower == ".zshrc" || lower == ".profile" -> SHELL
                ext == "sql" -> SQL
                else -> fromExtension(ext)
            }
        }
    }
}

/** 简单 NUL 计数：进程友好，避免为二进制检测分配额外对象 */
private fun countByte(bytes: ByteArray, target: Byte): Int {
    var c = 0
    for (b in bytes) if (b == target) c++
    return c
}

/**
 * 内置文本/代码编辑器的纯逻辑支持：
 * - 编码探测与严格/宽松解码（UTF-8 / UTF-8 BOM / UTF-16 / GBK），二进制文件识别；
 * - 编辑容量上限与高亮上限常量；
 * - 轻量词法高亮（注释 / 字符串 / 关键字 / 数字），不依赖 Android，可 JVM 单测。
 */
object TextEditorSupport {
    /** 进入编辑模式的最大文件字节数，超过则以只读截断方式打开 */
    const val MAX_EDITABLE_BYTES = 2 * 1024 * 1024

    /** 只读截断打开时读取的最大字节数 */
    const val TRUNCATED_READ_BYTES = 256 * 1024

    /** 文本长度超过该值时关闭语法高亮，保证大文件编辑输入流畅 */
    const val HIGHLIGHT_MAX_CHARS = 120_000

    /** 压缩包/预览等场景单次文本读取上限 */
    const val PREVIEW_READ_BYTES = 256 * 1024

    /** 终端/输出类文本单段上限 */
    const val MAX_TEXT_CHARS = 1_000_000

    fun isEditableExtension(extension: String): Boolean {
        val e = extension.trim().lowercase().removePrefix(".")
        return e in SyntaxLanguage.editableExtensions
    }

    fun languageFor(fileName: String): SyntaxLanguage = SyntaxLanguage.forFileName(fileName)

    fun canHighlight(text: String): Boolean = text.length <= HIGHLIGHT_MAX_CHARS

    /**
     * 尝试将字节解码为文本；二进制（含 NUL、过多控制字符、非文本编码）返回 null。
     * 带 BOM 的编码优先识别，其次严格 UTF-8，最后回退 GBK。
     */
    fun decodeText(bytes: ByteArray, truncated: Boolean = false): DecodedText? {
        if (bytes.isEmpty()) return DecodedText("", TextEncoding.UTF8, truncated)
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            val body = bytes.copyOfRange(3, bytes.size)
            return DecodedText(decodeLenient(body, Charsets.UTF_8), TextEncoding.UTF8_BOM, truncated)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            val body = bytes.copyOfRange(2, bytes.size)
            return DecodedText(decodeLenient(body, Charsets.UTF_16LE), TextEncoding.UTF16_LE, truncated)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val body = bytes.copyOfRange(2, bytes.size)
            return DecodedText(decodeLenient(body, Charsets.UTF_16BE), TextEncoding.UTF16_BE, truncated)
        }
        // 无 BOM 的 UTF-16 启发式（ASCII 文本会呈现交替 0 字节）
        if (bytes.size >= 4 && countByte(bytes, 0) > bytes.size / 4) {
            val evenZeros = (0 until bytes.size step 2).count { bytes[it] == 0.toByte() }
            val oddZeros = (1 until bytes.size step 2).count { bytes[it] == 0.toByte() }
            val half = bytes.size / 2
            return when {
                oddZeros > half * 0.6f && evenZeros < half * 0.1f ->
                    DecodedText(decodeLenient(trimUtf16Tail(bytes), Charsets.UTF_16LE), TextEncoding.UTF16_LE, truncated)
                evenZeros > half * 0.6f && oddZeros < half * 0.1f ->
                    DecodedText(decodeLenient(trimUtf16Tail(bytes), Charsets.UTF_16BE), TextEncoding.UTF16_BE, truncated)
                else -> return null
            }
        }
        if (countByte(bytes, 0) > 0) return null
        // 控制字符比例过高 → 二进制
        var control = 0
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if ((v in 1..8) || (v in 14..31)) control++
        }
        if (control > maxOf(2, bytes.size / 100)) return null

        val utf8 = decodeStrictWithTailTrim(bytes, Charsets.UTF_8)
        if (utf8 != null) return DecodedText(utf8, TextEncoding.UTF8, truncated)
        val gbk = decodeStrictWithTailTrim(bytes, Charset.forName("GBK"))
        if (gbk != null) return DecodedText(gbk, TextEncoding.GBK, truncated)
        if (truncated) {
            // 截断可能破坏多字节字符末尾：宽松解码避免误判为二进制
            return DecodedText(decodeLenient(bytes, Charsets.UTF_8), TextEncoding.UTF8, truncated)
        }
        return null
    }

    /** 按原编码序列化文本（保留对应的 BOM） */
    fun encodeText(text: String, encoding: TextEncoding): ByteArray {
        val body = text.toByteArray(encoding.charset)
        return if (encoding.bom.isEmpty()) body else encoding.bom + body
    }

    private fun decodeLenient(bytes: ByteArray, charset: Charset): String =
        String(bytes, charset)

    private fun decodeStrictWithTailTrim(bytes: ByteArray, charset: Charset): String? {
        // 截断读取时末尾可能切断多字节序列：依次尝试去掉尾部 0..3 字节
        for (trim in 0..3) {
            if (bytes.size - trim < 0) break
            val len = bytes.size - trim
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            try {
                val result = decoder.decode(ByteBuffer.wrap(bytes, 0, len)).toString()
                if (trim == 0 || result.isNotEmpty()) return result
            } catch (_: CharacterCodingException) {
                // try shorter
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }

    private fun trimUtf16Tail(bytes: ByteArray): ByteArray {
        if (bytes.size % 2 == 0) return bytes
        // 奇数长度时去掉末尾字节（避免宽松解码出替换符）
        return bytes.copyOf(bytes.size - 1)
    }

    /**
     * 基础词法高亮：返回不重叠的有序区间列表。
     * 纯文本（PLAIN）直接返回空列表；未知语言仅按通用的引号/数字规则处理。
     */
    fun tokenize(text: String, language: SyntaxLanguage): List<SyntaxSpan> {
        if (language == SyntaxLanguage.PLAIN || text.isEmpty()) return emptyList()
        val spans = ArrayList<SyntaxSpan>()
        val n = text.length
        var i = 0
        while (i < n) {
            // 行注释
            val linePrefix = language.lineComments.firstOrNull { text.startsWith(it, i) }
            if (linePrefix != null) {
                val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                if (end > i) spans.add(SyntaxSpan(i, end, SyntaxKind.COMMENT))
                i = end
                continue
            }
            // 块注释
            val block = language.blockComments.firstOrNull { text.startsWith(it.first, i) }
            if (block != null) {
                val endIdx = text.indexOf(block.second, i + block.first.length)
                val end = if (endIdx < 0) n else endIdx + block.second.length
                spans.add(SyntaxSpan(i, end, SyntaxKind.COMMENT))
                i = end
                continue
            }
            // 字符串
            val quote = language.stringDelimiters.firstOrNull { text.startsWith(it, i) }
            if (quote != null) {
                var j = i + quote.length
                val singleLine = quote.length == 1
                while (j < n) {
                    if (text[j] == '\\' && j + 1 < n) {
                        j += 2
                        continue
                    }
                    if (singleLine && text[j] == '\n') break
                    if (text.startsWith(quote, j)) {
                        j += quote.length
                        break
                    }
                    j++
                }
                val end = minOf(j, n)
                if (end > i) spans.add(SyntaxSpan(i, end, SyntaxKind.STRING))
                i = end
                continue
            }
            val c = text[i]
            // 数字（不紧跟标识符字符）
            if (c.isDigit() && (i == 0 || !isIdentifierChar(text[i - 1]))) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_')) j++
                spans.add(SyntaxSpan(i, j, SyntaxKind.NUMBER))
                i = j
                continue
            }
            // 标识符 / 关键字
            if (isIdentifierStart(c)) {
                var j = i + 1
                while (j < n && isIdentifierChar(text[j])) j++
                val word = text.substring(i, j)
                val matched = if (language.caseInsensitiveKeywords) {
                    word.lowercase() in language.keywords
                } else {
                    word in language.keywords
                }
                if (matched) spans.add(SyntaxSpan(i, j, SyntaxKind.KEYWORD))
                i = j
                continue
            }
            i++
        }
        return spans
    }

    private fun isIdentifierStart(c: Char): Boolean =
        c.isLetter() || c == '_' || c == '$' || c == '@'

    private fun isIdentifierChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '$' || c == '@'
}
