package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabMergeLogicTest {

    private val bar = TabBarBounds(left = 0f, top = 0f, right = 600f, bottom = 38f)
    private val tabs = listOf(
        TabLayoutInfo("A", 10f, 110f),
        TabLayoutInfo("B", 114f, 214f),
        TabLayoutInfo("C", 218f, 318f)
    )

    @Test
    fun resolveDropDetectsLeftAndRightEdgeZones() {
        // A: 10..110，边缘热区 32px（左边缘 10..42，右边缘 78..110）
        assertEquals(TabDropTarget("A", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(12f, 20f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(42f, 20f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.AFTER), TabMergeLogic.resolveDrop(78f, 20f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.AFTER), TabMergeLogic.resolveDrop(109f, 20f, bar, tabs))
        // 中间区域以中线 60 为界
        assertEquals(TabDropTarget("A", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(50f, 20f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.AFTER), TabMergeLogic.resolveDrop(70f, 20f, bar, tabs))
        // 多标签：B 左右边缘
        assertEquals(TabDropTarget("B", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(120f, 20f, bar, tabs))
        assertEquals(TabDropTarget("B", TabDropSide.AFTER), TabMergeLogic.resolveDrop(210f, 20f, bar, tabs))
        // simple midpoint check: C left half / right half
        assertEquals(TabDropTarget("C", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(260f, 20f, bar, tabs))
        assertEquals(TabDropTarget("C", TabDropSide.AFTER), TabMergeLogic.resolveDrop(290f, 20f, bar, tabs))
    }

    @Test
    fun resolveDropHandlesGapsOuterEdgesAndVerticalTolerance() {
        assertEquals(TabDropTarget("A", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(-20f, 20f, bar, tabs))
        assertEquals(TabDropTarget("C", TabDropSide.AFTER), TabMergeLogic.resolveDrop(450f, 20f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.AFTER), TabMergeLogic.resolveDrop(111f, 20f, bar, tabs))
        assertEquals(TabDropTarget("B", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(113f, 20f, bar, tabs))
        assertNull(TabMergeLogic.resolveDrop(50f, 45f, bar, tabs))
        assertNull(TabMergeLogic.resolveDrop(50f, -5f, bar, tabs))
        assertEquals(TabDropTarget("A", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(50f, 43f, bar, tabs, verticalSlop = 6f))
        assertNull(TabMergeLogic.resolveDrop(50f, 20f, bar, emptyList()))
        assertNull(TabMergeLogic.resolveDrop(50f, 20f, TabBarBounds(0f, 0f, 0f, 0f), tabs))
    }

    @Test
    fun resolveDropSingleTabUsesHalves() {
        val single = listOf(TabLayoutInfo("only", 0f, 100f))
        val singleBar = TabBarBounds(0f, 0f, 400f, 38f)
        assertEquals(TabDropTarget("only", TabDropSide.BEFORE), TabMergeLogic.resolveDrop(5f, 10f, singleBar, single))
        assertEquals(TabDropTarget("only", TabDropSide.AFTER), TabMergeLogic.resolveDrop(99f, 10f, singleBar, single))
        assertEquals(TabDropTarget("only", TabDropSide.AFTER), TabMergeLogic.resolveDrop(300f, 10f, singleBar, single))
    }

    @Test
    fun buildMergedOrderInsertsBeforeOrAfterAcrossMultipleTabs() {
        val existing = listOf("A", "B", "C")
        assertEquals(listOf("A", "X", "B", "C"), TabMergeLogic.buildMergedOrder(existing, null, "X", "B", TabDropSide.BEFORE))
        assertEquals(listOf("A", "B", "X", "C"), TabMergeLogic.buildMergedOrder(existing, null, "X", "B", TabDropSide.AFTER))
        assertEquals(listOf("X", "A", "B", "C"), TabMergeLogic.buildMergedOrder(existing, null, "X", "A", TabDropSide.BEFORE))
        assertEquals(listOf("A", "B", "C", "X"), TabMergeLogic.buildMergedOrder(existing, null, "X", "C", TabDropSide.AFTER))
    }

    @Test
    fun buildMergedOrderHandlesMissingTargetAndNullSideAsAppend() {
        val existing = listOf("A", "B")
        assertEquals(listOf("A", "B", "X"), TabMergeLogic.buildMergedOrder(existing, null, "X", null, null))
        assertEquals(listOf("A", "B", "X"), TabMergeLogic.buildMergedOrder(existing, null, "X", "gone", TabDropSide.BEFORE))
        assertEquals(listOf("X"), TabMergeLogic.buildMergedOrder(emptyList(), null, "X", "A", TabDropSide.AFTER))
    }

    @Test
    fun buildMergedOrderDeduplicatesSameOriginTab() {
        val existing = listOf("A", "B", "C")
        assertEquals(listOf("B", "A", "C"), TabMergeLogic.buildMergedOrder(existing, "A", "A", "C", TabDropSide.BEFORE))
        assertEquals(listOf("B", "C", "A"), TabMergeLogic.buildMergedOrder(existing, "A", "A", "C", TabDropSide.AFTER))
        assertEquals(listOf("A", "B", "C"), TabMergeLogic.buildMergedOrder(existing, "B", "B", "B", TabDropSide.BEFORE))
        assertEquals(listOf("A", "B", "C"), TabMergeLogic.buildMergedOrder(existing, "B", "B", "B", TabDropSide.AFTER))
        assertEquals(listOf("A", "B", "C"), TabMergeLogic.buildMergedOrder(existing, "C", "C", "C", TabDropSide.AFTER))
    }

    @Test
    fun dragDescriptorRoundTripsAndRejectsInvalidPayloads() {
        val descriptor = TabDragDescriptor(token = "drag-1", sourceWindowId = "win-2", title = "下载")
        val encoded = descriptor.encode()
        val decoded = TabDragDescriptor.decodeClipText(encoded)
        assertEquals("drag-1", decoded?.token)
        assertEquals("win-2", decoded?.sourceWindowId)
        assertNull(TabDragDescriptor.decodeClipText(null))
        assertNull(TabDragDescriptor.decodeClipText("other|drag-1|win-2"))
        assertNull(TabDragDescriptor.decodeClipText("winexplorer-tab-merge|drag-1"))
        assertNull(TabDragDescriptor.decodeClipText("winexplorer-tab-merge||win-2"))
        assertNull(TabDragDescriptor.decodeClipText("winexplorer-tab-merge|drag-1|"))
    }

    @Test
    fun acceptableSourceRejectsSelfAndBlankWindowIds() {
        assertTrue(TabMergeLogic.isAcceptableSource("win-2", "win-1"))
        assertFalse(TabMergeLogic.isAcceptableSource("win-1", "win-1"))
        assertFalse(TabMergeLogic.isAcceptableSource("", "win-1"))
        assertFalse(TabMergeLogic.isAcceptableSource("win-1", ""))
    }

    @Test
    fun shouldDetachDuringDragWhenLeavingTabStripVertically() {
        val threshold = 72f
        // 仍在顶部标签栏带内（纵向偏移不足阈值）：不分离，保留横向拖拽合并路径
        assertFalse(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 19f, thresholdPx = threshold))
        assertFalse(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 80f, thresholdPx = threshold))
        // 横向大幅移动但纵向仍贴近标签栏：不触发即时分离
        assertFalse(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 20f, thresholdPx = threshold))
        // 纵向离开达到阈值：立即分离（上下方向均判定，边界值含等于）
        assertTrue(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 91f, thresholdPx = threshold))
        assertTrue(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 19f - 72f, thresholdPx = threshold))
        assertFalse(TabMergeLogic.shouldDetachDuringDrag(originY = 19f, currentY = 96f, thresholdPx = 0f))
    }

    @Test
    fun shouldDetachOnReleaseUsesDistanceOrLeftWindow() {
        val threshold = 72f
        // 松手在原始位置附近：取消，保持原样
        assertFalse(TabMergeLogic.shouldDetachOnRelease(100f, 19f, 120f, 30f, threshold, leftSourceWindow = false))
        // 任意方向距离达到阈值：分离
        assertTrue(TabMergeLogic.shouldDetachOnRelease(100f, 19f, 100f + 72f, 19f, threshold, leftSourceWindow = false))
        assertTrue(TabMergeLogic.shouldDetachOnRelease(100f, 19f, 100f, 19f + 80f, threshold, leftSourceWindow = false))
        assertFalse(TabMergeLogic.shouldDetachOnRelease(100f, 19f, 150f, 69f, threshold, leftSourceWindow = false))
        // 离开过来源窗口：无论距离都分离
        assertTrue(TabMergeLogic.shouldDetachOnRelease(100f, 19f, 100f, 19f, threshold, leftSourceWindow = true))
        // 阈值为 0 时仅出窗判定生效
        assertFalse(TabMergeLogic.shouldDetachOnRelease(0f, 0f, 10f, 10f, 0f, leftSourceWindow = false))
    }

    @Test
    fun registryClaimsPoppedAndDragPayloadOnlyOnce() {
        TabTransferRegistry.clearAll()
        val state = ExplorerUiState(currentPath = "/storage/emulated/0/Download")
        TabTransferRegistry.registerPopped(TabTransferRegistry.PoppedRecord("pop-1", "origin-1", state))
        assertEquals("origin-1", TabTransferRegistry.claimPopped("pop-1")?.originKey)
        assertNull(TabTransferRegistry.claimPopped("pop-1"))

        TabTransferRegistry.registerDragPayload(
            TabTransferRegistry.DragPayload("drag-1", "tab-2", "origin-2", "win-2", state)
        )
        val taken = TabTransferRegistry.takeDragPayload("drag-1")
        assertEquals("win-2", taken?.sourceWindowId)
        assertEquals("tab-2", taken?.tabId)
        assertEquals("origin-2", taken?.originKey)
        assertEquals("/storage/emulated/0/Download", taken?.state?.currentPath)
        assertNull(TabTransferRegistry.takeDragPayload("drag-1"))

        TabTransferRegistry.reportMergeOutcome("drag-1", true, "win-2", "win-1", "origin-2")
        assertTrue(TabTransferRegistry.outcomes.value.containsKey("drag-1"))
        TabTransferRegistry.consumeOutcome("drag-1")
        assertFalse(TabTransferRegistry.outcomes.value.containsKey("drag-1"))
        TabTransferRegistry.clearAll()
    }
}
