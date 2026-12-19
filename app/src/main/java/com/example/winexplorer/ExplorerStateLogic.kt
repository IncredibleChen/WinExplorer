package com.example.winexplorer

/**
 * 资源管理器的纯状态推导逻辑（不依赖 Android / Compose / 协程），
 * 供 ExplorerViewModel 调用并由 JVM 单元测试覆盖。
 */
object ExplorerStateLogic {

    data class SelectionResult(
        val selectedPaths: Set<String>,
        /** 新的选择锚点；为 null 表示保持原锚点不变（Shift 区间选择） */
        val anchorPath: String?
    )

    /** 规范化导航目标路径：保留虚拟位置，其余去除末尾斜杠 */
    fun normalizeNavigationPath(path: String): String = when (path) {
        ExplorerUiState.THIS_PC_PATH -> ExplorerUiState.THIS_PC_PATH
        ExplorerUiState.NETWORK_PATH -> ExplorerUiState.NETWORK_PATH
        "/" -> "/"
        else -> path.trimEnd('/')
    }

    /**
     * 计算点击列表项后的选择结果：
     * - Shift：从上次锚点到当前项的连续区间（Ctrl 组合时与现有选择取并集），锚点保持不变
     * - Ctrl：切换当前项的选中状态，并把锚点移到该项
     * - 普通点击：仅选中当前项，并设为锚点
     */
    fun selectionAfterItemClick(
        visiblePaths: List<String>,
        clickedPath: String,
        currentSelection: Set<String>,
        lastAnchorPath: String?,
        ctrlPressed: Boolean,
        shiftPressed: Boolean
    ): SelectionResult {
        if (shiftPressed && lastAnchorPath != null) {
            val anchorIdx = visiblePaths.indexOf(lastAnchorPath)
            val targetIdx = visiblePaths.indexOf(clickedPath)
            if (anchorIdx >= 0 && targetIdx >= 0) {
                val range = if (anchorIdx <= targetIdx) anchorIdx..targetIdx else targetIdx..anchorIdx
                val rangePaths = range.map { visiblePaths[it] }.toSet()
                val merged = if (ctrlPressed) currentSelection + rangePaths else rangePaths
                return SelectionResult(merged, null)
            }
        }
        if (ctrlPressed) {
            val next = if (clickedPath in currentSelection) {
                currentSelection - clickedPath
            } else {
                currentSelection + clickedPath
            }
            return SelectionResult(next, clickedPath)
        }
        return SelectionResult(setOf(clickedPath), clickedPath)
    }

    /**
     * 切换/恢复标签页时修正被中断的加载状态（[ExplorerUiState.isLoading]）：
     * - 普通目录且 isLoading=true：表示该标签上次目录加载途中被切走/取消，需要重新发起加载；
     * - 虚拟根（此电脑 / 网络）不经过目录加载流程，残留的 isLoading 直接复位，避免切回后卡在加载态。
     *
     * @return Pair(修正后的标签状态, 是否需要重新加载该标签的目录)
     */
    fun resumeTabLoading(state: ExplorerUiState): Pair<ExplorerUiState, Boolean> {
        if (!state.isLoading) return state to false
        return if (state.isVirtualRoot) {
            state.copy(isLoading = false) to false
        } else {
            state to true
        }
    }

    /** 复选框切换：加入或移除该项，并把锚点移到该项 */
    fun toggleItemInSelection(currentSelection: Set<String>, clickedPath: String): Set<String> =
        if (clickedPath in currentSelection) currentSelection - clickedPath else currentSelection + clickedPath

    /** 点击列头后的排序状态：同一列在升序/降序间切换，不同列切为升序 */
    fun nextSortState(
        currentColumn: SortColumn,
        currentOrder: SortOrder,
        clickedColumn: SortColumn
    ): Pair<SortColumn, SortOrder> {
        val newOrder = if (currentColumn == clickedColumn) {
            if (currentOrder == SortOrder.ASCENDING) SortOrder.DESCENDING else SortOrder.ASCENDING
        } else {
            SortOrder.ASCENDING
        }
        return clickedColumn to newOrder
    }
}
