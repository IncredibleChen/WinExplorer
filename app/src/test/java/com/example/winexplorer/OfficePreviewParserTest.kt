package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficePreviewParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
    fun parsesDocxParagraphsHeadingsAndBold() {
        val docx = writeZip(
            "doc.docx",
            mapOf(
                "word/document.xml" to """
                    <w:document><w:body>
                      <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>计划标题</w:t></w:r></w:p>
                      <w:p><w:r><w:t>普通</w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>加粗</w:t></w:r></w:p>
                      <w:p><w:r><w:t>A</w:t></w:r><w:r><w:tab/></w:r><w:r><w:t>B</w:t></w:r></w:p>
                    </w:body></w:document>
                """.trimIndent()
            )
        )
        val preview = OfficePreviewParser.parseDocx(docx)
        assertEquals(3, preview.paragraphs.size)
        assertEquals("计划标题", preview.paragraphs[0].text)
        assertEquals(1, preview.paragraphs[0].headingLevel)
        assertEquals("普通加粗", preview.paragraphs[1].text)
        assertTrue(preview.paragraphs[1].bold)
        assertEquals("A\tB", preview.paragraphs[2].text)
        assertFalse(preview.truncated)
    }

    @Test
    fun parsesXlsxSheetNameAndSharedStringRows() {
        val xlsx = writeZip(
            "book.xlsx",
            mapOf(
                "xl/workbook.xml" to "<workbook><sheets><sheet name=\"销售数据\" sheetId=\"1\"/></sheets></workbook>",
                "xl/sharedStrings.xml" to "<sst><si><t>产品</t></si><si><t>手机</t></si></sst>",
                "xl/worksheets/sheet1.xml" to """
                    <worksheet><sheetData>
                      <row r="1"><c r="A1" t="s"><v>0</v></c></row>
                      <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>1200</v></c></row>
                    </sheetData></worksheet>
                """.trimIndent()
            )
        )
        val preview = OfficePreviewParser.parseXlsx(xlsx)
        assertEquals("销售数据", preview.sheetName)
        assertEquals("产品", preview.rows[0][0])
        assertEquals("手机", preview.rows[1][0])
        assertEquals("1200", preview.rows[1][1])
    }

    @Test
    fun parsesPptxSlideOrder() {
        val pptx = writeZip(
            "deck.pptx",
            mapOf(
                "ppt/slides/slide2.xml" to "<p:sld><a:p><a:r><a:t>第二页</a:t></a:r></a:p></p:sld>",
                "ppt/slides/slide1.xml" to "<p:sld><a:p><a:r><a:t>第一页</a:t></a:r></a:p></p:sld>"
            )
        )
        val preview = OfficePreviewParser.parsePptx(pptx)
        assertEquals(2, preview.slides.size)
        assertEquals("幻灯片 1", preview.slides[0].title)
        assertTrue(preview.slides[0].lines.contains("第一页"))
        assertTrue(preview.slides[1].lines.contains("第二页"))
    }
}
