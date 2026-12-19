package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerModelsTest {

    private fun file(
        name: String,
        modified: Long = 0L,
        created: Long = 0L,
        author: String = "",
        size: Long = 0L,
        dir: Boolean = false,
        hidden: Boolean = false
    ) = FileItemParcel(
        name = name,
        path = "/test/$name",
        isDirectory = dir,
        size = size,
        lastModified = modified,
        isHidden = hidden,
        createdDate = created,
        author = author
    )

    @Test
    fun sortsByCreatedDateAndAuthor() {
        val a = file("a.txt", created = 300L, author = "beta")
        val b = file("b.txt", created = 100L, author = "alpha")
        val c = file("c.txt", created = 200L, author = "gamma")

        val byCreatedAsc = sortFileItems(listOf(a, b, c), SortColumn.DATE_CREATED, SortOrder.ASCENDING)
        assertEquals(listOf("b.txt", "c.txt", "a.txt"), byCreatedAsc.map { it.name })

        val byAuthorDesc = sortFileItems(listOf(a, b, c), SortColumn.AUTHOR, SortOrder.DESCENDING)
        assertEquals(listOf("c.txt", "a.txt", "b.txt"), byAuthorDesc.map { it.name })
    }

    @Test
    fun directoriesStayBeforeFilesRegardlessOfColumn() {
        val dir = file("zFolder", created = 1L, dir = true)
        val f1 = file("a.txt", created = 2L)
        val f2 = file("b.txt", created = 3L)
        val sorted = sortFileItems(listOf(f1, dir, f2), SortColumn.DATE_CREATED, SortOrder.ASCENDING)
        assertEquals("zFolder", sorted.first().name)
        assertEquals(listOf("a.txt", "b.txt"), sorted.drop(1).map { it.name })
    }

    @Test
    fun visibleItemsHonorsContentMatchesAndSearchHiddenOption() {
        val hidden = file("note.txt", hidden = true)
        val normal = file("report.txt")
        val state = ExplorerUiState(
            items = listOf(hidden, normal),
            searchQuery = "needle",
            contentMatches = setOf(normal.path),
            folderOptions = FolderOptionsState(searchIncludeHidden = false)
        )
        assertEquals(listOf("report.txt"), state.visibleItems.map { it.name })

        val hiddenMatch = state.copy(contentMatches = setOf(hidden.path))
        assertTrue(hiddenMatch.visibleItems.isEmpty())

        val includeHidden = state.copy(
            contentMatches = setOf(hidden.path),
            folderOptions = state.folderOptions.copy(searchIncludeHidden = true)
        )
        assertEquals(listOf("note.txt"), includeHidden.visibleItems.map { it.name })
    }

    @Test
    fun groupsByCreatedDateBuckets() {
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        val items = listOf(
            file("today.txt", modified = now),
            file("week.txt", modified = now - 3 * day),
            file("old.txt", modified = now - 40 * day)
        )
        val groups = groupFileItems(items, GroupByColumn.DATE_MODIFIED)
        val todayGroup = groups.firstOrNull { it.first == "今天" }
        assertTrue(todayGroup != null && todayGroup.second.any { it.name == "today.txt" })
        val oldGroup = groups.firstOrNull { it.first == "更早" }
        assertTrue(oldGroup != null && oldGroup.second.any { it.name == "old.txt" })
    }

    @Test
    fun volumeUsedFractionClampsAndHandlesUnknownCapacity() {
        fun volume(total: Long, available: Long) = StorageVolumeParcel(
            id = "v", label = "U 盘", path = "/storage/v",
            totalBytes = total, availableBytes = available,
            isPrimary = false, isRemovable = true
        )

        val normal = volume(total = 100L, available = 25L)
        assertEquals(75L, normal.usedBytes)
        assertEquals(0.75f, normal.usedFraction, 0.0001f)

        // 可用容量大于总量（异常数据）：已用按 0 处理，比例不高亮溢出
        val overAvailable = volume(total = 100L, available = 150L)
        assertEquals(0L, overAvailable.usedBytes)
        assertEquals(0f, overAvailable.usedFraction, 0.0001f)

        // 负可用容量：已用按满盘处理
        val negativeAvailable = volume(total = 100L, available = -5L)
        assertEquals(100L, negativeAvailable.usedBytes)
        assertEquals(1f, negativeAvailable.usedFraction, 0.0001f)

        // 容量未知（0）：不绘制比例
        val unknown = volume(total = 0L, available = 0L)
        assertEquals(0L, unknown.usedBytes)
        assertEquals(0f, unknown.usedFraction, 0.0001f)
    }

    @Test
    fun displayNameHidesExtensionOnlyForFiles() {
        assertEquals("report", file("report.txt").displayName(showExtensions = false))
        assertEquals("report.txt", file("report.txt").displayName(showExtensions = true))
        assertEquals("folder.name", file("folder.name", dir = true).displayName(showExtensions = false))
    }
}
