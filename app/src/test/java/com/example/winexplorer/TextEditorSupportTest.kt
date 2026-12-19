package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class TextEditorSupportTest {

    @Test
    fun decodesUtf8AndPreservesBomEncodings() {
        val utf8Bytes = "你好，WinExplorer".toByteArray(StandardCharsets.UTF_8)
        val utf8 = TextEditorSupport.decodeText(utf8Bytes)
        assertNotNull(utf8)
        assertEquals(TextEncoding.UTF8, utf8!!.encoding)
        assertEquals("你好，WinExplorer", utf8.text)

        val withBom = TextEncoding.UTF8_BOM.bom + "hello".toByteArray(StandardCharsets.UTF_8)
        val decodedBom = TextEditorSupport.decodeText(withBom)
        assertEquals(TextEncoding.UTF8_BOM, decodedBom?.encoding)
        assertEquals("hello", decodedBom?.text)

        val utf16 = TextEncoding.UTF16_LE.bom + "笔记 abc".toByteArray(Charset.forName("UTF-16LE"))
        val decoded16 = TextEditorSupport.decodeText(utf16)
        assertEquals(TextEncoding.UTF16_LE, decoded16?.encoding)
        assertEquals("笔记 abc", decoded16?.text)
    }

    @Test
    fun fallsBackToGbkAndRejectsBinary() {
        val gbkText = "中文内容测试"
        val gbkBytes = gbkText.toByteArray(Charset.forName("GBK"))
        val decoded = TextEditorSupport.decodeText(gbkBytes)
        assertNotNull(decoded)
        assertEquals(TextEncoding.GBK, decoded!!.encoding)
        assertEquals(gbkText, decoded.text)

        // NUL 字节 → 二进制
        assertNull(TextEditorSupport.decodeText(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x01)))
        // 大量控制字符 → 二进制
        val binary = ByteArray(64) { 0x01 }
        assertNull(TextEditorSupport.decodeText(binary))
    }

    @Test
    fun encodeRoundTripsWithOriginalEncodingAndBom() {
        listOf(TextEncoding.UTF8, TextEncoding.UTF8_BOM, TextEncoding.UTF16_LE, TextEncoding.UTF16_BE, TextEncoding.GBK)
            .forEach { enc ->
                val text = "Line1\n第二行 中文"
                val bytes = TextEditorSupport.encodeText(text, enc)
                val decoded = TextEditorSupport.decodeText(bytes)
                assertNotNull("encoding $enc should decode", decoded)
                assertEquals(text, decoded!!.text)
                assertEquals(enc, decoded.encoding)
            }
    }

    @Test
    fun recognizesLanguagesAndEditableExtensions() {
        assertEquals(SyntaxLanguage.KOTLIN, TextEditorSupport.languageFor("MainActivity.kt"))
        assertEquals(SyntaxLanguage.PYTHON, TextEditorSupport.languageFor("script.py"))
        assertEquals(SyntaxLanguage.JSON, TextEditorSupport.languageFor("data.json"))
        assertEquals(SyntaxLanguage.SHELL, TextEditorSupport.languageFor("Dockerfile"))
        assertTrue(TextEditorSupport.isEditableExtension("txt"))
        assertTrue(TextEditorSupport.isEditableExtension("YAML"))
        assertFalse(TextEditorSupport.isEditableExtension("jpg"))
    }

    @Test
    fun tokenizerProducesKeywordStringCommentAndNumberSpans() {
        val code = "fun main() {\n  // note\n  val s = \"hi\"\n  val n = 42\n}"
        val spans = TextEditorSupport.tokenize(code, SyntaxLanguage.KOTLIN)
        fun textOf(span: SyntaxSpan) = code.substring(span.start, span.end)

        val keywords = spans.filter { it.kind == SyntaxKind.KEYWORD }.map(::textOf)
        assertTrue("fun" in keywords)
        assertTrue("val" in keywords)
        val comments = spans.filter { it.kind == SyntaxKind.COMMENT }.map(::textOf)
        assertEquals(listOf("// note"), comments)
        val strings = spans.filter { it.kind == SyntaxKind.STRING }.map(::textOf)
        assertEquals(listOf("\"hi\""), strings)
        val numbers = spans.filter { it.kind == SyntaxKind.NUMBER }.map(::textOf)
        assertEquals(listOf("42"), numbers)

        // 纯文本不产生高亮
        assertTrue(TextEditorSupport.tokenize(code, SyntaxLanguage.PLAIN).isEmpty())
        // 无空白重叠且按顺序排列
        var lastEnd = 0
        spans.forEach { span ->
            assertTrue(span.start >= lastEnd)
            assertTrue(span.end > span.start)
            lastEnd = span.end
        }
    }

    @Test
    fun highlightDisablesAboveThreshold() {
        val short = "a".repeat(TextEditorSupport.HIGHLIGHT_MAX_CHARS)
        assertTrue(TextEditorSupport.canHighlight(short))
        assertFalse(TextEditorSupport.canHighlight("$short!"))
    }
}
