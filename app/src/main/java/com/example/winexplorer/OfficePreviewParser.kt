package com.example.winexplorer

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * 轻量 Office Open XML 文本预览解析器（不引入 Apache POI，避免包体暴涨）：
 * - docx：提取正文段落文本（word/document.xml）
 * - pptx：提取每页幻灯片的文字（ppt/slides/slideN.xml）
 * - xlsx：提取首个工作表的单元格文本（xl/worksheets/sheet1.xml + xl/sharedStrings.xml）
 * 只用于右侧预览窗格的纯文本 / 表格预览，不保留字体、颜色、图片等排版信息。
 */
object OfficePreviewParser {

    private const val MAX_XML_BYTES = 6 * 1024 * 1024
    private const val MAX_DOC_CHARS = 200_000
    private const val MAX_PPT_SLIDES = 80
    private const val MAX_XLSX_ROWS = 200
    private const val MAX_XLSX_COLS = 30

    /** 文档段落：headingLevel 0=正文，1~6=标题级别；bold=整段加粗或标题 */
    data class DocParagraph(val text: String, val headingLevel: Int = 0, val bold: Boolean = false)

    data class DocPreview(val paragraphs: List<DocParagraph>, val truncated: Boolean)

    data class Slide(val title: String, val lines: List<String>)

    data class PptPreview(val slides: List<Slide>, val truncated: Boolean)

    data class SheetPreview(val sheetName: String, val rows: List<List<String>>, val truncated: Boolean)

    // ---------------------------------------------------------------------
    // Word (.docx)
    // ---------------------------------------------------------------------

    fun parseDocx(file: File): DocPreview {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml")
                ?: throw IllegalStateException("不是有效的 Word（.docx）文档：缺少正文内容")
            val xml = readEntryText(zip, entry, MAX_XML_BYTES)
            // 自闭合空段落 <w:p .../> 直接移除，避免干扰段落切分
            val cleaned = Regex("""<w:p\b[^>]*/>""").replace(xml, "")
            val paraRegex = Regex("""<w:p(?:\s[^>]*)?>(.*?)</w:p>""", RegexOption.DOT_MATCHES_ALL)
            val tokenRegex = Regex(
                """<w:t(?:\s[^>]*)?>(.*?)</w:t>|<w:tab(?:\s[^>]*)?/>|<w:(?:br|cr)(?:\s[^>]*)?/?>""",
                RegexOption.DOT_MATCHES_ALL
            )
            val styleRegex = Regex("""<w:pStyle\b[^>]*\bw:val="([^"]*)"""")
            val outlineRegex = Regex("""<w:outlineLvl\b[^>]*\bw:val="(\d+)"""")
            val headingDigits = Regex("""(\d+)""")

            val paragraphs = ArrayList<DocParagraph>()
            var totalChars = 0
            var truncated = false
            for (m in paraRegex.findAll(cleaned)) {
                val inner = m.groupValues[1]
                val sb = StringBuilder()
                for (t in tokenRegex.findAll(inner)) {
                    val value = t.value
                    when {
                        // 注意：<w:tab/> 与 <w:t> 共享前缀，必须先判断 tab
                        value.startsWith("<w:tab") -> sb.append('\t')
                        value.startsWith("<w:t") -> sb.append(decodeXmlEntities(t.groupValues[1]))
                        else -> sb.append('\n')
                    }
                }
                val text = sb.toString().trimEnd()
                val styleId = styleRegex.find(inner)?.groupValues?.get(1).orEmpty()
                val outlineLevel = outlineRegex.find(inner)?.groupValues?.get(1)?.toIntOrNull()
                val headingLevel = when {
                    styleId.contains("heading", ignoreCase = true) ->
                        headingDigits.find(styleId)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 6) ?: 1
                    styleId.contains("title", ignoreCase = true) -> 1
                    // 中文版 Word 内置标题样式的 styleId 常为纯数字（"1"~"6" 对应标题 1~6）
                    styleId.trim().toIntOrNull()?.let { it in 1..6 } == true -> styleId.trim().toInt()
                    outlineLevel != null && outlineLevel in 0..5 -> outlineLevel + 1
                    else -> 0
                }
                val bold = headingLevel > 0 || isBoldRunPresent(inner)
                if (text.isBlank()) {
                    // 折叠连续空段落
                    if (headingLevel == 0 && paragraphs.isNotEmpty() && paragraphs.last().text.isNotBlank()) {
                        paragraphs.add(DocParagraph("", 0, false))
                    }
                } else {
                    paragraphs.add(DocParagraph(text, headingLevel, bold))
                }
                totalChars += text.length
                if (totalChars >= MAX_DOC_CHARS) {
                    truncated = true
                    break
                }
            }
            while (paragraphs.isNotEmpty() && paragraphs.last().text.isBlank()) {
                paragraphs.removeAt(paragraphs.size - 1)
            }
            return DocPreview(paragraphs, truncated)
        }
    }

    private fun isBoldRunPresent(paragraphXml: String): Boolean {
        val boldTag = Regex("""<w:b(?:\s+w:val="([^"]*)")?\s*/>""").find(paragraphXml) ?: return false
        val value = boldTag.groupValues[1]
        return !(value.equals("0", true) || value.equals("false", true) || value.equals("off", true))
    }

    // ---------------------------------------------------------------------
    // PowerPoint (.pptx)
    // ---------------------------------------------------------------------

    fun parsePptx(file: File): PptPreview {
        ZipFile(file).use { zip ->
            val slideRegex = Regex("""ppt/slides/slide(\d+)\.xml""")
            val slideEntries = zip.entries().asSequence()
                .filter { slideRegex.matches(it.name) }
                .sortedBy { slideRegex.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                .toList()
            if (slideEntries.isEmpty()) {
                throw IllegalStateException("不是有效的 PowerPoint（.pptx）文档：未找到幻灯片")
            }
            val slides = mutableListOf<Slide>()
            var truncated = false
            for ((index, entry) in slideEntries.withIndex()) {
                if (index >= MAX_PPT_SLIDES) {
                    truncated = true
                    break
                }
                val xml = readEntryText(zip, entry, MAX_XML_BYTES)
                val lines = extractPptxLines(xml)
                slides.add(Slide("幻灯片 ${index + 1}", lines))
            }
            return PptPreview(slides, truncated)
        }
    }

    private fun extractPptxLines(xml: String): List<String> {
        val token = Regex(
            """<a:t(?:\s[^>]*)?>(.*?)</a:t>|</a:p>|<a:br(?:\s[^>]*)?/?>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val sb = StringBuilder()
        for (m in token.findAll(xml)) {
            val value = m.value
            when {
                value.startsWith("<a:t") -> sb.append(decodeXmlEntities(m.groupValues[1]))
                value.startsWith("<a:br") -> sb.append('\n')
                else -> sb.append('\n')
            }
        }
        return normalizeLines(sb.toString(), collapseBlank = false)
    }

    // ---------------------------------------------------------------------
    // Excel (.xlsx)
    // ---------------------------------------------------------------------

    fun parseXlsx(file: File): SheetPreview {
        ZipFile(file).use { zip ->
            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                ?: zip.entries().asSequence().firstOrNull {
                    it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml")
                }
                ?: throw IllegalStateException("不是有效的 Excel（.xlsx）文档：未找到工作表")
            val sharedStrings = readSharedStrings(zip)
            val sheetName = readFirstSheetName(zip) ?: "Sheet1"
            val xml = readEntryText(zip, sheetEntry, MAX_XML_BYTES)
            val (rows, truncated) = parseSheetRows(xml, sharedStrings)
            return SheetPreview(sheetName, rows, truncated)
        }
    }

    private fun readSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val xml = readEntryText(zip, entry, MAX_XML_BYTES)
        val siRegex = Regex("""<si(?:\s[^>]*)?>(.*?)</si>""", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("""<t(?:\s[^>]*)?>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
        val rPhRegex = Regex("""<rPh[\s\S]*?</rPh>""")
        val result = ArrayList<String>()
        for (si in siRegex.findAll(xml)) {
            val inner = rPhRegex.replace(si.groupValues[1], "")
            val text = StringBuilder()
            for (t in tRegex.findAll(inner)) {
                text.append(decodeXmlEntities(t.groupValues[1]))
            }
            result.add(text.toString())
        }
        return result
    }

    private fun readFirstSheetName(zip: ZipFile): String? {
        val entry = zip.getEntry("xl/workbook.xml") ?: return null
        return try {
            val xml = readEntryText(zip, entry, 256 * 1024)
            val m = Regex("""<sheet\b[^>]*\bname="([^"]*)"""").find(xml) ?: return null
            decodeXmlEntities(m.groupValues[1]).ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSheetRows(xml: String, sharedStrings: List<String>): Pair<List<List<String>>, Boolean> {
        val rowRegex = Regex("""<row\b[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("""<c\b([^>]*?)(?:/>|>(.*?)</c>)""", RegexOption.DOT_MATCHES_ALL)
        val vRegex = Regex("""<v(?:\s[^>]*)?>(.*?)</v>""", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("""<t(?:\s[^>]*)?>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
        val rAttr = Regex("""\br="([A-Z]+)\d+"""")
        val tAttr = Regex("""\bt="([^"]*)"""")

        val rows = mutableListOf<List<String>>()
        var truncated = false

        for (rowMatch in rowRegex.findAll(xml)) {
            if (rows.size >= MAX_XLSX_ROWS) {
                truncated = true
                break
            }
            val rowContent = rowMatch.groupValues[1]
            val cells = sortedMapOf<Int, String>()
            for (cell in cellRegex.findAll(rowContent)) {
                val attrs = cell.groupValues[1]
                val inner = cell.groupValues[2]
                val colLetters = rAttr.find(attrs)?.groupValues?.get(1)
                val colIndex = if (colLetters != null) columnIndex(colLetters) else (cells.keys.maxOrNull() ?: -1) + 1
                if (colIndex >= MAX_XLSX_COLS) {
                    truncated = true
                    continue
                }
                val type = tAttr.find(attrs)?.groupValues?.get(1) ?: ""
                val value = when {
                    inner.isBlank() -> ""
                    type == "s" -> {
                        val idx = vRegex.find(inner)?.groupValues?.get(1)?.trim()?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    type == "inlineStr" -> tRegex.findAll(inner).joinToString("") {
                        decodeXmlEntities(it.groupValues[1])
                    }
                    type == "b" -> if (vRegex.find(inner)?.groupValues?.get(1)?.trim() == "1") "TRUE" else "FALSE"
                    type == "str" || type == "e" -> decodeXmlEntities(vRegex.find(inner)?.groupValues?.get(1).orEmpty())
                    else -> vRegex.find(inner)?.groupValues?.get(1).orEmpty()
                }
                if (value.isNotEmpty()) cells[colIndex] = value
            }
            if (cells.isEmpty()) {
                rows.add(emptyList())
            } else {
                val width = (cells.keys.maxOrNull() ?: 0) + 1
                val row = MutableList(width) { "" }
                for ((idx, v) in cells) {
                    if (idx in row.indices) row[idx] = v
                }
                rows.add(row)
            }
        }

        // 去掉尾部空行
        while (rows.isNotEmpty() && rows.last().all { it.isBlank() }) {
            rows.removeAt(rows.size - 1)
        }
        return rows to truncated
    }

    private fun columnIndex(letters: String): Int {
        var idx = 0
        for (ch in letters.uppercase()) {
            if (ch in 'A'..'Z') idx = idx * 26 + (ch - 'A' + 1)
        }
        return (idx - 1).coerceAtLeast(0)
    }

    // ---------------------------------------------------------------------
    // 通用
    // ---------------------------------------------------------------------

    private fun readEntryText(zip: ZipFile, entry: ZipEntry, maxBytes: Int): String {
        zip.getInputStream(entry).use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
                if (total >= maxBytes) break
            }
            return String(out.toByteArray(), Charsets.UTF_8)
        }
    }

    private fun normalizeLines(raw: String, collapseBlank: Boolean = true): List<String> {
        val lines = raw.split('\n').map { it.trimEnd() }
        val result = ArrayList<String>(lines.size)
        for (line in lines) {
            if (collapseBlank && line.isBlank() && (result.isEmpty() || result.last().isBlank())) continue
            result.add(line)
        }
        while (result.isNotEmpty() && result.last().isBlank()) {
            result.removeAt(result.size - 1)
        }
        return result
    }

    private fun decodeXmlEntities(input: String): String {
        if (!input.contains('&')) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '&') {
                val semi = input.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 14)) {
                    val entity = input.substring(i + 1, semi)
                    val decoded: String? = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity.startsWith("#x") || entity.startsWith("#X") ->
                            entity.substring(2).toIntOrNull(16)?.let { codePointToStr(it) }
                        entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let { codePointToStr(it) }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun codePointToStr(codePoint: Int): String? {
        return try {
            if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else null
        } catch (_: Exception) {
            null
        }
    }
}
