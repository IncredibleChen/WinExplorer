package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceAnalysisLogicTest {

    private fun f(name: String, size: Long, dir: String = "/root") =
        SpaceAnalysisLogic.toSpaceFile("$dir/$name", name, size)

    @Test
    fun categorizesFilesByExtension() {
        assertEquals(SpaceCategory.IMAGES, SpaceAnalysisLogic.categoryFor("photo.jpg"))
        assertEquals(SpaceCategory.VIDEO, SpaceAnalysisLogic.categoryFor("clip.MP4"))
        assertEquals(SpaceCategory.AUDIO, SpaceAnalysisLogic.categoryFor("song.flac"))
        assertEquals(SpaceCategory.DOCUMENTS, SpaceAnalysisLogic.categoryFor("report.pdf"))
        assertEquals(SpaceCategory.ARCHIVES, SpaceAnalysisLogic.categoryFor("backup.zip"))
        assertEquals(SpaceCategory.APPS, SpaceAnalysisLogic.categoryFor("app.apk"))
        assertEquals(SpaceCategory.CODE, SpaceAnalysisLogic.categoryFor("main.kt"))
        assertEquals(SpaceCategory.OTHER, SpaceAnalysisLogic.categoryFor("blob.xyz"))
        assertEquals(SpaceCategory.OTHER, SpaceAnalysisLogic.categoryFor("README"))
    }

    @Test
    fun buildResultAggregatesCategoriesAndLargestFiles() {
        val files = listOf(
            f("a.jpg", 400, "/root/pics"),
            f("b.png", 100, "/root/pics"),
            f("v.mp4", 300, "/root/video"),
            f("doc.pdf", 150),
            f("x.bin", 50)
        )
        val result = SpaceAnalysisLogic.buildResult("/root", files, dirCount = 3)
        assertEquals(1000L, result.totalBytes)
        assertEquals(5, result.totalFiles)
        assertEquals(3, result.totalDirs)
        // 图片 500 > 视频 300 > 文档 150 > 其他 50
        assertEquals(
            listOf(SpaceCategory.IMAGES, SpaceCategory.VIDEO, SpaceCategory.DOCUMENTS, SpaceCategory.OTHER),
            result.categories.map { it.category }
        )
        assertEquals(500L, result.categories.first().bytes)
        assertEquals(2, result.categories.first().count)
        assertEquals(0.5f, result.categories.first().fraction, 0.0001f)
        assertEquals(listOf("a.jpg", "v.mp4", "doc.pdf", "b.png", "x.bin"), result.largestFiles.map { it.name })
        assertEquals(files.size, result.allFiles.size)
    }

    @Test
    fun filterFilesMatchesNameExtensionAndCategoryLabel() {
        val files = listOf(
            f("photo.JPG", 10),
            f("note.txt", 20),
            f("movie.mkv", 30)
        )
        assertEquals(listOf("photo.JPG"), SpaceAnalysisLogic.filterFiles(files, "jpg").map { it.name })
        assertEquals(listOf("note.txt"), SpaceAnalysisLogic.filterFiles(files, "note").map { it.name })
        assertEquals(listOf("movie.mkv"), SpaceAnalysisLogic.filterFiles(files, "视频").map { it.name })
        assertEquals(files, SpaceAnalysisLogic.filterFiles(files, "   "))
        assertTrue(SpaceAnalysisLogic.filterFiles(files, "不存在").isEmpty())
    }

    @Test
    fun duplicateCandidatesOnlyGroupSamePositiveSize() {
        val files = listOf(
            f("a.bin", 100), f("b.bin", 100), f("c.bin", 100),
            f("unique.bin", 42),
            f("empty1", 0), f("empty2", 0)
        )
        val candidates = SpaceAnalysisLogic.duplicateCandidates(files)
        assertEquals(1, candidates.size)
        assertEquals(setOf("a.bin", "b.bin", "c.bin"), candidates.first().map { it.name }.toSet())
        assertFalse(candidates.flatten().any { it.name.startsWith("empty") })
    }

    @Test
    fun buildDuplicateGroupsUsesHashAndDefaultsKeepFirst() {
        val files = listOf(
            f("a.bin", 100), f("b.bin", 100), f("c.bin", 100), f("d.bin", 100),
            f("e.bin", 50), f("f.bin", 50)
        )
        val hashes = mapOf(
            "/root/a.bin" to "h1",
            "/root/b.bin" to "h1",
            "/root/c.bin" to "h1",
            "/root/d.bin" to "h2",
            "/root/e.bin" to "h3",
            "/root/f.bin" to "h4" // 大小相同但内容不同 → 不算重复
        )
        val groups = SpaceAnalysisLogic.buildDuplicateGroups(files, hashes)
        assertEquals(1, groups.size)
        val g = groups.first()
        assertEquals(3, g.files.size)
        assertEquals(listOf("a.bin", "b.bin", "c.bin"), g.files.map { it.name })
        assertEquals(200L, g.reclaimableBytes)
        assertEquals(300L, g.totalBytes)

        val selected = SpaceAnalysisLogic.defaultSelectedDuplicatePaths(groups)
        assertEquals(setOf("/root/b.bin", "/root/c.bin"), selected)
        assertFalse("/root/a.bin" in selected)
    }

    @Test
    fun formatsPercentWithAtMostOneDecimal() {
        assertEquals("50%", SpaceAnalysisLogic.formatPercent(0.5f))
        assertEquals("12.5%", SpaceAnalysisLogic.formatPercent(0.125f))
        assertEquals("100%", SpaceAnalysisLogic.formatPercent(1f))
    }
}
