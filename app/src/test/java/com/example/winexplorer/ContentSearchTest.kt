package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ContentSearchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeText(name: String, text: String, charset: Charset = Charsets.UTF_8): File {
        val file = tempFolder.newFile(name)
        FileOutputStream(file).use { it.write(text.toByteArray(charset)) }
        return file
    }

    private fun writeZip(name: String, entries: Map<String, String>): File {
        val file = tempFolder.newFile(name)
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            entries.forEach { (entryName, content) ->
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return file
    }

    @Test
    fun findsUtf8AcrossChunkBoundary() {
        val text = "a".repeat(20_000) + "关键词Needle"
        val file = writeText("utf8.txt", text)
        assertTrue(ContentSearch.searchFile(file, "txt", "needle", ContentSearch.MAX_LOCAL_BYTES))
        assertFalse(ContentSearch.searchFile(file, "txt", "missing", ContentSearch.MAX_LOCAL_BYTES))
    }

    @Test
    fun detectsGbkText() {
        val file = writeText("gbk.log", "这是一段中文日志，包含目标关键字，结束", Charset.forName("GBK"))
        assertTrue(ContentSearch.searchFile(file, "log", "目标关键字", ContentSearch.MAX_LOCAL_BYTES))
        assertFalse(ContentSearch.searchFile(file, "log", "不存在", ContentSearch.MAX_LOCAL_BYTES))
    }

    @Test
    fun detectsUtf16Text() {
        val file = writeText("utf16.txt", "UTF16 中文 Needle", Charsets.UTF_16)
        assertTrue(ContentSearch.searchFile(file, "txt", "中文 needle", ContentSearch.MAX_LOCAL_BYTES))
    }

    @Test
    fun searchesDocxRunsJoined() {
        val file = writeZip(
            "sample.docx",
            mapOf(
                "word/document.xml" to
                    "<w:document><w:body><w:p><w:r><w:t>Hello</w:t></w:r>" +
                    "<w:r><w:t>World 测试标题</w:t></w:r></w:p></w:body></w:document>"
            )
        )
        assertTrue(ContentSearch.searchFile(file, "docx", "HelloWorld", ContentSearch.MAX_LOCAL_BYTES))
        assertTrue(ContentSearch.searchFile(file, "docx", "测试标题", ContentSearch.MAX_LOCAL_BYTES))
        assertFalse(ContentSearch.searchFile(file, "docx", "NotFound", ContentSearch.MAX_LOCAL_BYTES))
    }

    @Test
    fun searchesXlsxSharedStringsAndSlides() {
        val xlsx = writeZip(
            "sample.xlsx",
            mapOf(
                "xl/sharedStrings.xml" to "<sst><si><t>季度报表</t></si><si><t>Revenue 2026</t></si></sst>",
                "xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row><c><v>0</v></c></row></sheetData></worksheet>"
            )
        )
        assertTrue(ContentSearch.searchFile(xlsx, "xlsx", "季度报表", ContentSearch.MAX_LOCAL_BYTES))
        assertTrue(ContentSearch.searchFile(xlsx, "xlsx", "revenue", ContentSearch.MAX_LOCAL_BYTES))

        val pptx = writeZip(
            "sample.pptx",
            mapOf(
                "ppt/slides/slide1.xml" to "<p:sld><a:t>第一页标题</a:t></p:sld>",
                "ppt/notesSlides/notesSlide1.xml" to "<p:notes><a:t>演讲者备注内容</a:t></p:notes>"
            )
        )
        assertTrue(ContentSearch.searchFile(pptx, "pptx", "第一页标题", ContentSearch.MAX_LOCAL_BYTES))
        assertTrue(ContentSearch.searchFile(pptx, "pptx", "演讲者备注", ContentSearch.MAX_LOCAL_BYTES))
    }

    @Test
    fun respectsSizeLimitAndCancellation() {
        val file = writeText("limit.txt", "a".repeat(4096) + "Needle")
        assertFalse(ContentSearch.searchFile(file, "txt", "Needle", 1024))
        assertTrue(ContentSearch.searchFile(file, "txt", "Needle", 8192))
        assertFalse(ContentSearch.searchFile(file, "txt", "Needle", 8192) { false })
    }

    @Test
    fun previewTextDetectsEncodingAndTruncates() {
        val gbk = writeText("preview.txt", "中文预览内容", Charset.forName("GBK"))
        assertEquals("中文预览内容", ContentSearch.readPreviewText(gbk))

        val longFile = writeText("long.txt", "a".repeat(200_000))
        val preview = ContentSearch.readPreviewText(longFile, maxBytes = 1024)
        assertTrue(preview.length <= 1024)
    }
}
