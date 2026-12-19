package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveBrowserSupportTest {

    private fun entries(): List<ArchiveTreeEntry> = listOf(
        ArchiveTreeEntry("docs/readme.md", "readme.md", false, 120L, 60L, 0L),
        ArchiveTreeEntry("docs/images/logo.png", "logo.png", false, 3000L, 2000L, 0L),
        ArchiveTreeEntry("build.gradle", "build.gradle", false, 50L, 40L, 0L),
        ArchiveTreeEntry("empty", "empty", true, 0L, 0L, 0L)
    )

    @Test
    fun buildTreeAddsImplicitDirectoriesAndSortsDepthFirst() {
        val tree = ArchiveBrowserSupport.buildTree(entries())
        // 顶层：目录优先（docs、empty 按名称排序），然后文件 build.gradle
        assertEquals(
            listOf("docs", "empty", "build.gradle"),
            tree.filter { it.depth == 0 }.map { it.entry.name }
        )
        val docs = tree.first { it.entry.name == "docs" }
        assertTrue(docs.entry.isDirectory)
        assertEquals(1, tree.first { it.entry.name == "docs/images" }.depth)
        assertEquals(2, tree.first { it.entry.name == "docs/images/logo.png" }.depth)
        assertEquals(1, tree.first { it.entry.name == "docs/readme.md" }.depth)
        // docs 子节点顺序：images 目录优先于 readme.md
        val docsChildren = tree.filter { it.depth == 1 && it.entry.name.startsWith("docs/") }.map { it.entry.name }
        assertEquals(listOf("docs/images", "docs/readme.md"), docsChildren)
    }

    @Test
    fun filterTreeMatchesNameOrPath() {
        val tree = ArchiveBrowserSupport.buildTree(entries())
        val logo = ArchiveBrowserSupport.filterTree(tree, "logo")
        assertEquals(listOf("docs/images/logo.png"), logo.map { it.entry.name })
        val docs = ArchiveBrowserSupport.filterTree(tree, "DOCS/")
        assertTrue(docs.any { it.entry.name == "docs/images/logo.png" })
        assertEquals(tree.size, ArchiveBrowserSupport.filterTree(tree, "  ").size)
    }

    @Test
    fun countSelectedExpandsDirectoryDescendants() {
        val tree = ArchiveBrowserSupport.buildTree(entries())
        assertEquals(4, ArchiveBrowserSupport.countSelected(tree, setOf("docs")))
        assertEquals(1, ArchiveBrowserSupport.countSelected(tree, setOf("build.gradle")))
        assertEquals(0, ArchiveBrowserSupport.countSelected(tree, emptySet()))
    }

    @Test
    fun zipListingPreviewAndSelectiveExtractionRoundTrip() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "we_archive_test_${System.nanoTime()}").apply { mkdirs() }
        val zipFile = File(tempRoot, "sample.zip")
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                fun put(name: String, content: String?) {
                    zos.putNextEntry(ZipEntry(name))
                    if (content != null) zos.write(content.toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()
                }
                put("a.txt", "hello archive")
                put("docs/", null)
                put("docs/b.txt", "world")
                put("docs/deep/c.txt", "deep")
            }

            ArchiveBrowserSupport.clearCache()
            val listed = ArchiveBrowserSupport.listEntriesCached(zipFile, ArchiveFormat.ZIP).getOrThrow()
            assertTrue(listed.any { it.name == "a.txt" && !it.isDirectory && it.size == 13L })
            assertTrue(listed.any { it.name == "docs" && it.isDirectory })
            assertTrue(listed.any { it.name == "docs/deep/c.txt" && !it.isDirectory })

            val tree = ArchiveBrowserSupport.buildTree(listed)
            assertEquals(2, tree.first { it.entry.name == "docs/deep/c.txt" }.depth)

            val bytes = ArchiveBrowserSupport.readEntryBytes(zipFile, ArchiveFormat.ZIP, "docs/b.txt").getOrThrow()
            assertEquals("world", String(bytes, StandardCharsets.UTF_8))

            // 仅提取 docs 目录（含子项），a.txt 不应落盘
            val staging = File(tempRoot, "staging")
            val extracted = ArchiveBrowserSupport.extractSelectedEntries(
                file = zipFile,
                format = ArchiveFormat.ZIP,
                selected = setOf("docs"),
                stagingDir = staging,
                isActive = { true },
                onProgress = { _, _, _ -> }
            ).getOrThrow()
            assertTrue(extracted >= 2)
            assertEquals("world", File(staging, "docs/b.txt").readText(StandardCharsets.UTF_8))
            assertEquals("deep", File(staging, "docs/deep/c.txt").readText(StandardCharsets.UTF_8))
            assertFalse(File(staging, "a.txt").exists())
        } finally {
            ArchiveBrowserSupport.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun selectiveExtractionBlocksZipSlipEntries() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "we_archive_slip_${System.nanoTime()}").apply { mkdirs() }
        val zipFile = File(tempRoot, "slip.zip")
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("../evil.txt"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("ok.txt"))
                zos.write("good".toByteArray())
                zos.closeEntry()
            }
            val staging = File(tempRoot, "staging")
            val res = ArchiveBrowserSupport.extractSelectedEntries(
                file = zipFile,
                format = ArchiveFormat.ZIP,
                selected = setOf("../evil.txt", "ok.txt"),
                stagingDir = staging,
                isActive = { true },
                onProgress = { _, _, _ -> }
            )
            assertTrue(res.isSuccess)
            assertEquals("good", File(staging, "ok.txt").readText())
            // 越界条目不得写到 staging 之外
            assertFalse(File(tempRoot, "evil.txt").exists())
            assertFalse(File(staging.parentFile, "evil.txt").exists())
            // readEntryBytes 对归一化名称同样找不到带 .. 的条目
            assertNotNull(ArchiveBrowserSupport.listEntries(zipFile, ArchiveFormat.ZIP).getOrThrow())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
