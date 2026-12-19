package com.example.winexplorer

import com.example.winexplorer.network.WebDavXml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

class WebDavXmlTest {

    private fun parse(xml: String) =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(InputSource(StringReader(xml)))

    @Test
    fun multiStatusIsWellFormedAndEveryElementUsesDavPrefix() {
        val inner =
            WebDavXml.response(
                href = "/",
                displayName = "内部存储",
                isDir = true,
                size = 0L,
                modifiedMillis = 1_797_691_980_000L,
                contentType = "httpd/unix-directory"
            ) +
                WebDavXml.response(
                    href = "/a%20b.txt",
                    displayName = "a & b.txt",
                    isDir = false,
                    size = 1234L,
                    modifiedMillis = 1_797_691_980_000L,
                    contentType = "text/plain"
                )
        val xml = WebDavXml.multiStatus(inner)
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"utf-8\"?>"))
        val doc = parse(xml)
        val root = doc.documentElement
        assertEquals("D:multistatus", root.tagName)
        assertEquals("DAV:", root.namespaceURI)
        val all = doc.getElementsByTagName("*")
        assertTrue(all.length > 10)
        for (i in 0 until all.length) {
            val el = all.item(i) as Element
            // Windows MiniRedir 不识别默认命名空间，所有元素必须带显式 D: 前缀
            assertTrue("element without D: prefix: ${el.tagName}", el.tagName.startsWith("D:"))
            assertEquals("DAV:", el.namespaceURI)
        }
        assertEquals(2, doc.getElementsByTagName("D:response").length)
    }

    @Test
    fun responseIncludesAllPropertiesWindowsRequires() {
        val dirXml = WebDavXml.response(
            href = "/",
            displayName = "内部存储",
            isDir = true,
            size = 4096L, // 目录即使传入大小也应输出 0
            modifiedMillis = 1_797_691_980_000L,
            contentType = "httpd/unix-directory"
        )
        val dirDoc = parse(WebDavXml.multiStatus(dirXml))
        val dirProps = listOf(
            "D:displayname", "D:resourcetype", "D:getcontentlength", "D:getcontenttype",
            "D:getlastmodified", "D:creationdate", "D:getetag", "D:supportedlock", "D:lockdiscovery"
        )
        dirProps.forEach { tag ->
            assertEquals("missing $tag", 1, dirDoc.getElementsByTagName(tag).length)
        }
        assertEquals("0", dirDoc.getElementsByTagName("D:getcontentlength").item(0).textContent)
        assertEquals(
            1,
            dirDoc.getElementsByTagName("D:resourcetype").item(0).let { rt ->
                (rt as Element).getElementsByTagName("D:collection").length
            }
        )
        assertEquals("HTTP/1.1 200 OK", dirDoc.getElementsByTagName("D:status").item(0).textContent)

        val fileXml = WebDavXml.response(
            href = "/note.txt",
            displayName = "note.txt",
            isDir = false,
            size = 1234L,
            modifiedMillis = 1_797_691_980_000L,
            contentType = "text/plain"
        )
        val fileDoc = parse(WebDavXml.multiStatus(fileXml))
        assertEquals("1234", fileDoc.getElementsByTagName("D:getcontentlength").item(0).textContent)
        assertEquals("text/plain", fileDoc.getElementsByTagName("D:getcontenttype").item(0).textContent)
        assertEquals(0, fileDoc.getElementsByTagName("D:collection").length)
        val modified = fileDoc.getElementsByTagName("D:getlastmodified").item(0).textContent
        assertTrue(
            "getlastmodified must be RFC 1123 GMT, was: $modified",
            Regex("^(Mon|Tue|Wed|Thu|Fri|Sat|Sun), \\d{2} (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \\d{4} \\d{2}:\\d{2}:\\d{2} GMT$")
                .matches(modified)
        )
        val created = fileDoc.getElementsByTagName("D:creationdate").item(0).textContent
        assertTrue(Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$").matches(created))
        val etag = fileDoc.getElementsByTagName("D:getetag").item(0).textContent
        assertTrue(etag.startsWith("\"") && etag.endsWith("\""))
    }

    @Test
    fun responseEscapesXmlSpecialCharacters() {
        val name = "a & <b> \"c\" 'd' 中文.txt"
        val xml = WebDavXml.multiStatus(
            WebDavXml.response(
                href = "/a%20%26%20b.txt",
                displayName = name,
                isDir = false,
                size = 1L,
                modifiedMillis = 1_700_000_000_000L,
                contentType = "text/plain"
            )
        )
        val doc = parse(xml)
        assertEquals(name, doc.getElementsByTagName("D:displayname").item(0).textContent)
    }

    @Test
    fun httpDateMatchesRfc1123InGmtAcrossEpochs() {
        val millis = 1_797_691_980_000L
        val expected = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)
        )
        assertEquals(expected, WebDavXml.formatHttpDate(millis))
        assertEquals("Thu, 01 Jan 1970 00:00:00 GMT", WebDavXml.formatHttpDate(0L))
        assertEquals("Thu, 01 Jan 1970 00:00:00 GMT", WebDavXml.formatHttpDate(-5L))
    }

    @Test
    fun lockResponseIsWellFormedAndPrefixed() {
        val token = "opaquelocktoken:1234-abcd"
        val doc = parse(WebDavXml.lockResponseXml(token, "/docs/a%20b.txt"))
        assertEquals("D:prop", doc.documentElement.tagName)
        assertEquals(token, doc.getElementsByTagName("D:locktoken").item(0).textContent)
        assertEquals("/docs/a%20b.txt", doc.getElementsByTagName("D:lockroot").item(0).textContent)
        assertEquals("Second-3600", doc.getElementsByTagName("D:timeout").item(0).textContent)
        assertNotNull(doc.getElementsByTagName("D:activelock").item(0))
        val all = doc.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val el = all.item(i) as Element
            assertTrue(el.tagName.startsWith("D:"))
            assertEquals("DAV:", el.namespaceURI)
        }
    }

    @Test
    fun etagIsQuotedAndDeterministic() {
        val a = WebDavXml.etagFor(1024L, 1_700_000_000_000L)
        val b = WebDavXml.etagFor(1024L, 1_700_000_000_000L)
        val c = WebDavXml.etagFor(1025L, 1_700_000_000_000L)
        assertEquals(a, b)
        assertTrue(a != c)
        assertTrue(a.startsWith("\"") && a.endsWith("\""))
    }
}
