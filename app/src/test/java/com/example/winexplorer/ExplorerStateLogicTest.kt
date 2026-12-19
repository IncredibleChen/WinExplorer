package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerStateLogicTest {

    private val visible = listOf("/a", "/b", "/c", "/d", "/e")

    @Test
    fun normalizePathTrimsTrailingSlashButKeepsVirtualPaths() {
        assertEquals("/storage/emulated/0", ExplorerStateLogic.normalizeNavigationPath("/storage/emulated/0///"))
        assertEquals("/", ExplorerStateLogic.normalizeNavigationPath("/"))
        assertEquals(
            ExplorerUiState.THIS_PC_PATH,
            ExplorerStateLogic.normalizeNavigationPath(ExplorerUiState.THIS_PC_PATH)
        )
        assertEquals(
            ExplorerUiState.NETWORK_PATH,
            ExplorerStateLogic.normalizeNavigationPath(ExplorerUiState.NETWORK_PATH)
        )
        assertEquals(
            "smb://drive/Share/dir",
            ExplorerStateLogic.normalizeNavigationPath("smb://drive/Share/dir/")
        )
    }

    @Test
    fun plainClickSelectsOnlyClickedItemAndSetsAnchor() {
        val result = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/c",
            currentSelection = setOf("/a", "/b"),
            lastAnchorPath = "/a",
            ctrlPressed = false,
            shiftPressed = false
        )
        assertEquals(setOf("/c"), result.selectedPaths)
        assertEquals("/c", result.anchorPath)
    }

    @Test
    fun ctrlClickTogglesItemAndMovesAnchor() {
        val added = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/c",
            currentSelection = setOf("/a"),
            lastAnchorPath = "/a",
            ctrlPressed = true,
            shiftPressed = false
        )
        assertEquals(setOf("/a", "/c"), added.selectedPaths)
        assertEquals("/c", added.anchorPath)

        val removed = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/a",
            currentSelection = setOf("/a", "/c"),
            lastAnchorPath = "/c",
            ctrlPressed = true,
            shiftPressed = false
        )
        assertEquals(setOf("/c"), removed.selectedPaths)
        assertEquals("/a", removed.anchorPath)
    }

    @Test
    fun shiftClickSelectsRangeAndKeepsAnchor() {
        val result = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/d",
            currentSelection = setOf("/a"),
            lastAnchorPath = "/b",
            ctrlPressed = false,
            shiftPressed = true
        )
        assertEquals(setOf("/b", "/c", "/d"), result.selectedPaths)
        assertNull(result.anchorPath)
    }

    @Test
    fun ctrlShiftClickUnionsExistingSelectionWithRange() {
        val result = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/a",
            currentSelection = setOf("/e"),
            lastAnchorPath = "/b",
            ctrlPressed = true,
            shiftPressed = true
        )
        assertEquals(setOf("/a", "/b", "/e"), result.selectedPaths)
        assertNull(result.anchorPath)
    }

    @Test
    fun shiftClickWithMissingAnchorFallsBackToSingleSelection() {
        val result = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = visible,
            clickedPath = "/c",
            currentSelection = setOf("/a", "/b"),
            lastAnchorPath = null,
            ctrlPressed = false,
            shiftPressed = true
        )
        assertEquals(setOf("/c"), result.selectedPaths)
        assertEquals("/c", result.anchorPath)
    }

    @Test
    fun toggleItemInSelectionAddsAndRemoves() {
        assertEquals(setOf("/a", "/b"), ExplorerStateLogic.toggleItemInSelection(setOf("/a"), "/b"))
        assertEquals(setOf("/a"), ExplorerStateLogic.toggleItemInSelection(setOf("/a", "/b"), "/b"))
    }

    @Test
    fun resumeTabLoadingRequestsReloadForInterruptedDirectoryLoad() {
        val loading = ExplorerUiState(
            currentPath = "/storage/emulated/0/Download",
            isLoading = true
        )
        val (resolved, needReload) = ExplorerStateLogic.resumeTabLoading(loading)
        assertTrue(needReload)
        assertEquals(loading, resolved)

        val idle = ExplorerUiState(currentPath = "/storage/emulated/0/Download", isLoading = false)
        val (unchanged, noReload) = ExplorerStateLogic.resumeTabLoading(idle)
        assertFalse(noReload)
        assertEquals(idle, unchanged)
    }

    @Test
    fun resumeTabLoadingClearsStaleFlagOnVirtualRoots() {
        listOf(ExplorerUiState.THIS_PC_PATH, ExplorerUiState.NETWORK_PATH).forEach { path ->
            val (resolved, needReload) = ExplorerStateLogic.resumeTabLoading(
                ExplorerUiState(currentPath = path, isLoading = true)
            )
            assertFalse("虚拟根不应触发目录加载重试: $path", needReload)
            assertFalse("虚拟根残留加载态应被复位: $path", resolved.isLoading)
            assertEquals(path, resolved.currentPath)
        }
    }

    @Test
    fun sortHeaderClickTogglesSameColumnAndResetsDifferentColumn() {
        assertEquals(
            SortColumn.SIZE to SortOrder.DESCENDING,
            ExplorerStateLogic.nextSortState(SortColumn.SIZE, SortOrder.ASCENDING, SortColumn.SIZE)
        )
        assertEquals(
            SortColumn.SIZE to SortOrder.ASCENDING,
            ExplorerStateLogic.nextSortState(SortColumn.SIZE, SortOrder.DESCENDING, SortColumn.SIZE)
        )
        assertEquals(
            SortColumn.NAME to SortOrder.ASCENDING,
            ExplorerStateLogic.nextSortState(SortColumn.SIZE, SortOrder.DESCENDING, SortColumn.NAME)
        )
    }
}
