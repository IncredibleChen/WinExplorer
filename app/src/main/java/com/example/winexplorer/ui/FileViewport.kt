package com.example.winexplorer.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.DetailsColumnStore
import com.example.winexplorer.ClipboardMode
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.GroupByColumn
import com.example.winexplorer.OfficeDocType
import com.example.winexplorer.R
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.ShizukuConnectionState
import com.example.winexplorer.SortColumn
import com.example.winexplorer.SortOrder
import com.example.winexplorer.ViewMode
import com.example.winexplorer.groupFileItems
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11WarningAmber
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun FileViewportPane(
    state: ExplorerUiState,
    visibleItems: List<FileItemParcel>,
    selectedItems: List<FileItemParcel>,
    isCompact: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onRequestCurrentDirProperties: () -> Unit,
    onRequestNewFolder: () -> Unit,
    onRequestNewFile: () -> Unit,
    onRequestShareCurrentDir: () -> Unit,
    onRequestMapNetworkDrive: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val localFocusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var blankContextMenuExpanded by remember { mutableStateOf(false) }
    var blankMenuAnchor by remember { mutableStateOf(IntOffset.Zero) }

    val openBlankMenuAt: (Offset) -> Unit = { pos ->
        blankMenuAnchor = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
        blankContextMenuExpanded = true
    }

    val currentRequestShare by rememberUpdatedState(LocalRequestShare.current)
    val currentSelectedItems by rememberUpdatedState(selectedItems)
    val currentPathState by rememberUpdatedState(state.currentPath)
    val onShareItem: (FileItemParcel) -> Unit = remember {
        { item ->
            val selected = currentSelectedItems
            val targets = if (selected.any { it.path == item.path }) {
                selected
            } else {
                listOf(item)
            }
            currentRequestShare(currentPathState, targets)
        }
    }

    val density = LocalDensity.current
    val appContext = LocalContext.current.applicationContext
    val columnStore = remember(appContext) { DetailsColumnStore(appContext) }
    var visibleColumnSet by remember { mutableStateOf(columnStore.loadVisibleColumns()) }
    var savedFractions by remember { mutableStateOf(columnStore.loadFractions()) }
    var showColumnChooser by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(win11.contentSurface)
    ) {
        val effectiveColumns = remember(visibleColumnSet, isCompact) {
            val base = SortColumn.entries.filter { it in visibleColumnSet }
            val filtered = if (isCompact) base.filter { it != SortColumn.TYPE } else base
            when {
                filtered.isEmpty() -> listOf(SortColumn.NAME)
                SortColumn.NAME in filtered -> filtered
                else -> listOf(SortColumn.NAME) + filtered
            }
        }
        val handleCount = (effectiveColumns.size - 1).coerceAtLeast(0)
        val extraBeforeColumns = (if (state.showItemCheckBoxes) 34.dp else 0.dp) + 28.dp + COLUMN_HANDLE_WIDTH * handleCount
        val columnsTotalDp = (maxWidth - 16.dp - extraBeforeColumns).coerceAtLeast(120.dp)
        val columnsTotalPx = with(density) { columnsTotalDp.toPx() }
        val minWidthsPx = COLUMN_MIN_WIDTHS.mapValues { with(density) { it.value.toPx() } }
        val visibleFractions = remember(savedFractions, effectiveColumns) {
            normalizedVisibleFractions(savedFractions, effectiveColumns)
        }

        // 布局用列宽比例：拖拽时直接吸附跟随手指；适配列宽、列显隐切换时做平滑过渡
        val layoutFractions = remember {
            val stored = columnStore.loadFractions()
            mutableStateMapOf<SortColumn, Float>().apply {
                SortColumn.entries.forEach { col ->
                    put(col, stored[col] ?: DetailsColumnStore.DEFAULT_FRACTIONS.getValue(col))
                }
            }
        }
        val columnAnimScope = rememberCoroutineScope()
        var columnAnimJob by remember { mutableStateOf<Job?>(null) }
        var layoutFractionsInitialized by remember { mutableStateOf(false) }

        fun snapColumnFractions(target: Map<SortColumn, Float>) {
            columnAnimJob?.cancel()
            columnAnimJob = null
            SortColumn.entries.forEach { col ->
                layoutFractions[col] = if (col in effectiveColumns) target[col] ?: 0f else 0f
            }
        }

        fun animateColumnFractions(target: Map<SortColumn, Float>) {
            columnAnimJob?.cancel()
            val starts = SortColumn.entries.associateWith { col ->
                layoutFractions[col] ?: DetailsColumnStore.DEFAULT_FRACTIONS.getValue(col)
            }
            val goals = SortColumn.entries.associateWith { col ->
                if (col in effectiveColumns) target[col] ?: 0f else 0f
            }
            columnAnimJob = columnAnimScope.launch {
                coroutineScope {
                    SortColumn.entries.forEach { col ->
                        val start = starts.getValue(col)
                        val goal = goals.getValue(col)
                        if (kotlin.math.abs(goal - start) < 0.0005f) {
                            layoutFractions[col] = goal
                        } else {
                            launch {
                                animate(
                                    initialValue = start,
                                    targetValue = goal,
                                    animationSpec = tween(durationMillis = 240, easing = ColumnFitEasing)
                                ) { value, _ ->
                                    layoutFractions[col] = value
                                }
                            }
                        }
                    }
                }
            }
        }

        LaunchedEffect(effectiveColumns) {
            val target = normalizedVisibleFractions(savedFractions, effectiveColumns)
            if (!layoutFractionsInitialized) {
                layoutFractionsInitialized = true
                snapColumnFractions(target)
            } else {
                animateColumnFractions(target)
            }
        }

        val animatedFractions = effectiveColumns.associateWith { col ->
            layoutFractions[col] ?: (visibleFractions[col] ?: 0f)
        }
        val animatedFractionSum = animatedFractions.values.sum().takeIf { it > 0f } ?: 1f
        val columnWidthsDp: Map<SortColumn, androidx.compose.ui.unit.Dp> =
            animatedFractions.mapValues { (_, f) ->
                with(density) { ((f / animatedFractionSum) * columnsTotalPx).toDp() }
            }

        fun applyResize(left: SortColumn, right: SortColumn, deltaPx: Float) {
            val frac = normalizedVisibleFractions(savedFractions, effectiveColumns)
            val leftW = columnsTotalPx * frac.getValue(left)
            val rightW = columnsTotalPx * frac.getValue(right)
            val minL = minWidthsPx.getValue(left)
            val minR = minWidthsPx.getValue(right)
            val delta = deltaPx.coerceIn(minL - leftW, rightW - minR)
            if (kotlin.math.abs(delta) < 0.01f) return
            val updated = frac.toMutableMap()
            updated[left] = (leftW + delta) / columnsTotalPx
            updated[right] = (rightW - delta) / columnsTotalPx
            val merged = savedFractions.toMutableMap()
            merged.putAll(updated)
            savedFractions = merged
            snapColumnFractions(updated)
        }

        fun commitFractions() {
            columnStore.saveFractions(savedFractions)
        }

        fun fitColumn(col: SortColumn) {
            if (col !in effectiveColumns) return
            val fitted = computeFittedColumnPx(col, visibleItems, state.showFileExtensions, isCompact, density)
            val currentPx = normalizedVisibleFractions(savedFractions, effectiveColumns)
                .mapValues { (_, f) -> f * columnsTotalPx }
            val others = effectiveColumns.filter { it != col }
            val sumMinOthers = others.sumOf { (minWidthsPx[it] ?: 0f).toDouble() }.toFloat()
            val maxTarget = (columnsTotalPx - sumMinOthers).coerceAtLeast(minWidthsPx.getValue(col))
            val target = fitted.coerceIn(minWidthsPx.getValue(col), maxTarget)
            val remaining = (columnsTotalPx - target).coerceAtLeast(0f)
            val newWidths = mutableMapOf<SortColumn, Float>()
            newWidths[col] = target
            others.forEach { c -> newWidths[c] = (minWidthsPx[c] ?: 0f).coerceAtMost(remaining) }
            val usedByOthers = others.sumOf { (newWidths[it] ?: 0f).toDouble() }.toFloat()
            val leftover = (remaining - usedByOthers).coerceAtLeast(0f)
            val currentOtherSum = others.sumOf { (currentPx[it] ?: 0f).toDouble() }.toFloat()
            if (leftover > 0f && others.isNotEmpty()) {
                if (currentOtherSum > 0f) {
                    others.forEach { c ->
                        newWidths[c] = newWidths.getValue(c) + leftover * (currentPx[c] ?: 0f) / currentOtherSum
                    }
                } else {
                    others.forEach { c -> newWidths[c] = newWidths.getValue(c) + leftover / others.size }
                }
            }
            val sum = newWidths.values.sum().takeIf { it > 0f } ?: 1f
            val normalized = newWidths.mapValues { (_, v) -> v / sum }
            val merged = savedFractions.toMutableMap()
            merged.putAll(normalized)
            savedFractions = merged
            columnStore.saveFractions(merged)
            animateColumnFractions(normalized)
        }

        fun fitAllColumns() {
            val desired = effectiveColumns.associateWith { col ->
                computeFittedColumnPx(col, visibleItems, state.showFileExtensions, isCompact, density)
            }
            val result = distributeFractions(desired, minWidthsPx, columnsTotalPx)
            if (result.isEmpty()) return
            val merged = savedFractions.toMutableMap()
            merged.putAll(result)
            savedFractions = merged
            columnStore.saveFractions(merged)
            animateColumnFractions(result)
        }

        fun toggleColumn(col: SortColumn) {
            if (col == SortColumn.NAME) return
            val next = if (col in visibleColumnSet) visibleColumnSet - col else visibleColumnSet + col
            visibleColumnSet = next
            columnStore.saveVisibleColumns(next)
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        if (state.viewMode == ViewMode.DETAILS) {
            DetailsHeaderRow(
                sortColumn = state.sortColumn,
                sortOrder = state.sortOrder,
                showCheckBoxSpacer = state.showItemCheckBoxes,
                columns = effectiveColumns,
                columnWidths = columnWidthsDp,
                visibleColumns = visibleColumnSet + SortColumn.NAME,
                onSortClick = actions::onSortHeaderClick,
                onResize = { left, right, delta -> applyResize(left, right, delta) },
                onResizeEnd = { commitFractions() },
                onFitColumn = { col -> fitColumn(col) },
                onFitAll = { fitAllColumns() },
                onToggleColumn = { col -> toggleColumn(col) },
                onShowColumnChooser = { showColumnChooser = true }
            )
            HorizontalDivider(color = win11.border, thickness = 1.dp)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .blankAreaPointerHandling(
                    key = state.currentPath,
                    onBlankTap = {
                        localFocusManager.clearFocus()
                        actions.clearSelection()
                    },
                    onBlankContextMenu = openBlankMenuAt
                )
        ) {
            when {
                state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = win11.accent
                            )
                            Text("正在读取目录...", fontSize = 13.sp, color = win11.textSecondary)
                        }
                    }
                }

                state.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Shield,
                                contentDescription = null,
                                tint = Win11WarningAmber,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = state.errorMessage,
                                color = win11.textPrimary,
                                fontSize = 14.sp
                            )
                            val normErrPath = state.currentPath.trimEnd('/')
                            val isExternalErrPath = !state.isSmbPath && (
                                normErrPath.startsWith("/mnt/media_rw/") ||
                                    normErrPath.startsWith("/mnt/pass_through/") ||
                                    normErrPath.startsWith("/mnt/user/0/") ||
                                    (normErrPath.startsWith("/storage/") &&
                                        !normErrPath.startsWith("/storage/emulated") &&
                                        normErrPath != "/storage/self") ||
                                    state.storageVolumes.any { !it.isPrimary && (normErrPath == it.path.trimEnd('/') || normErrPath.startsWith("${it.path.trimEnd('/')}/")) }
                                )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Win11DialogButton(
                                    label = "重试",
                                    win11 = win11,
                                    onClick = actions::refresh
                                )
                                if (isExternalErrPath) {
                                    Win11DialogButton(
                                        label = "授权访问外置设备 (SAF)",
                                        win11 = win11,
                                        onClick = { actions.requestSafAccess(state.currentPath) },
                                        primary = true
                                    )
                                }
                                if (!state.hasAllFilesAccess && !state.isRemotePath) {
                                    Win11DialogButton(
                                        label = "授予所有文件访问权限",
                                        win11 = win11,
                                        onClick = actions::requestAllFilesAccess
                                    )
                                }
                                when (state.shizukuState) {
                                    ShizukuConnectionState.PERMISSION_REQUIRED -> {
                                        Win11DialogButton(
                                            label = "授权 Shizuku",
                                            win11 = win11,
                                            onClick = actions::requestShizukuPermission
                                        )
                                    }
                                    ShizukuConnectionState.NOT_RUNNING -> {
                                        Win11DialogButton(
                                            label = "打开 Shizuku",
                                            win11 = win11,
                                            onClick = actions::openShizukuApp
                                        )
                                    }
                                    ShizukuConnectionState.BINDING,
                                    ShizukuConnectionState.CONNECTED -> Unit
                                }
                            }
                        }
                    }
                }

                visibleItems.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.searchQuery.isNotBlank()) "未找到匹配的文件" else "此文件夹为空（右键或长按空白处可新建/粘贴）",
                            color = win11.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                else -> {
                    val cutPaths = remember(state.clipboard) {
                        if (state.clipboard.mode == ClipboardMode.CUT) {
                            state.clipboard.items.mapTo(HashSet(state.clipboard.items.size)) { it.path }
                        } else {
                            emptySet()
                        }
                    }
                    val groups = remember(visibleItems, state.groupBy) {
                        groupFileItems(visibleItems, state.groupBy)
                    }
                    // 键盘 ↑/↓/Page/Home/End 切换选中项时，仅在目标项不可见时滚动到可见位置
                    LaunchedEffect(state.lastSelectedAnchorPath, state.viewMode, groups) {
                        val anchor = state.lastSelectedAnchorPath ?: return@LaunchedEffect
                        val isGrid = state.viewMode != ViewMode.DETAILS && state.viewMode != ViewMode.CONTENT
                        val visibleKeys = if (isGrid) {
                            gridState.layoutInfo.visibleItemsInfo.map { it.key }
                        } else {
                            listState.layoutInfo.visibleItemsInfo.map { it.key }
                        }
                        if (anchor in visibleKeys) return@LaunchedEffect
                        var flatIndex = 0
                        var targetIndex = -1
                        for ((_, groupItems) in groups) {
                            if (state.groupBy != GroupByColumn.NONE) flatIndex++
                            val pos = groupItems.indexOfFirst { it.path == anchor }
                            if (pos >= 0) {
                                targetIndex = flatIndex + pos
                                break
                            }
                            flatIndex += groupItems.size
                        }
                        if (targetIndex >= 0) {
                            if (isGrid) gridState.animateScrollToItem(targetIndex)
                            else listState.animateScrollToItem(targetIndex)
                        }
                    }
                    val isCompactView = state.isCompactView
                    val showItemCheckBoxes = state.showItemCheckBoxes
                    val showFileExtensions = state.showFileExtensions
                    val isSmbPath = state.isRemotePath
                    val pasteCount = state.clipboard.items.size
                    val currentPath = state.currentPath

                    when (state.viewMode) {
                        ViewMode.DETAILS, ViewMode.CONTENT -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = {
                                            if (state.viewMode == ViewMode.DETAILS) "detail_row" else "content_row"
                                        }
                                    ) { item ->
                                        if (state.viewMode == ViewMode.DETAILS) {
                                            FileDetailRow(
                                                item = item,
                                                columns = effectiveColumns,
                                                columnWidths = columnWidthsDp,
                                                isCompactView = isCompactView,
                                                showItemCheckBoxes = showItemCheckBoxes,
                                                showFileExtensions = showFileExtensions,
                                                isSmbPath = isSmbPath,
                                                pasteCount = pasteCount,
                                                currentPath = currentPath,
                                                isSelected = item.path in state.selectedPaths,
                                                isCutDimmed = item.path in cutPaths,
                                                isCompact = isCompact,
                                                actions = actions,
                                                onRequestRename = onRequestRename,
                                                onRequestDelete = onRequestDelete,
                                                onRequestProperties = onRequestProperties,
                                                onShareItem = onShareItem
                                            )
                                        } else {
                                            FileContentRow(
                                                item = item,
                                                showItemCheckBoxes = showItemCheckBoxes,
                                                showFileExtensions = showFileExtensions,
                                                isSmbPath = isSmbPath,
                                                pasteCount = pasteCount,
                                                currentPath = currentPath,
                                                isSelected = item.path in state.selectedPaths,
                                                isCutDimmed = item.path in cutPaths,
                                                actions = actions,
                                                onRequestRename = onRequestRename,
                                                onRequestDelete = onRequestDelete,
                                                onRequestProperties = onRequestProperties,
                                                onShareItem = onShareItem
                                            )
                                        }
                                    }
                                }
                                item(key = "__blank_tail__", contentType = "blank_tail") {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.LIST -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 190.dp),
                                contentPadding = PaddingValues(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "compact_list_tile" }
                                    ) { item ->
                                        FileCompactListTile(
                                            item = item,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.TILES -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 225.dp),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "tile_card" }
                                    ) { item ->
                                        FileTileCard(
                                            item = item,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.SMALL_ICONS, ViewMode.MEDIUM_ICONS, ViewMode.LARGE_ICONS, ViewMode.EXTRA_LARGE_ICONS -> {
                            val (cellMinWidth, iconSize) = when (state.viewMode) {
                                ViewMode.SMALL_ICONS -> 88.dp to 28.dp
                                ViewMode.MEDIUM_ICONS -> 110.dp to 44.dp
                                ViewMode.LARGE_ICONS -> 136.dp to 64.dp
                                ViewMode.EXTRA_LARGE_ICONS -> 168.dp to 88.dp
                                else -> 110.dp to 44.dp
                            }
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = cellMinWidth),
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "grid_icon_card" }
                                    ) { item ->
                                        FileGridIconCard(
                                            item = item,
                                            iconSize = iconSize,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BlankAreaContextMenu(
                expanded = blankContextMenuExpanded,
                anchorOffset = blankMenuAnchor,
                state = state,
                hasItems = visibleItems.isNotEmpty(),
                actions = actions,
                onDismiss = { blankContextMenuExpanded = false },
                onRequestNewFolder = onRequestNewFolder,
                onRequestNewFile = onRequestNewFile,
                onRequestCurrentDirProperties = onRequestCurrentDirProperties,
                onRequestShareCurrentDir = onRequestShareCurrentDir,
                onRequestMapNetworkDrive = onRequestMapNetworkDrive
            )
        }
    }

        if (showColumnChooser) {
            ChooseColumnsDialog(
                initialVisible = visibleColumnSet,
                onDismiss = { showColumnChooser = false },
                onConfirm = { next ->
                    visibleColumnSet = next
                    columnStore.saveVisibleColumns(next)
                }
            )
        }
    }
}

internal fun Modifier.blankAreaPointerHandling(
    key: Any?,
    onBlankTap: () -> Unit,
    onBlankContextMenu: (Offset) -> Unit
): Modifier = this.pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
        if (currentEvent.buttons.isSecondaryPressed) {
            down.consume()
            onBlankContextMenu(down.position)
            waitForUpOrCancellation(PointerEventPass.Main)
            return@awaitEachGesture
        }
        val deadline = System.currentTimeMillis() + viewConfiguration.longPressTimeoutMillis
        while (true) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val event = withTimeoutOrNull(remaining) {
                awaitPointerEvent(PointerEventPass.Main)
            }
            if (event == null) {
                val active = currentEvent.changes.firstOrNull { it.id == down.id }
                if (active != null && active.pressed && !active.isConsumed) {
                    active.consume()
                    onBlankContextMenu(active.position)
                }
                break
            }
            if (event.buttons.isSecondaryPressed) {
                val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (active != null && !active.isConsumed) {
                    event.changes.forEach { it.consume() }
                    onBlankContextMenu(active.position)
                    waitForUpOrCancellation(PointerEventPass.Main)
                }
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || change.isConsumed) {
                break
            }
            if (!change.pressed) {
                change.consume()
                onBlankTap()
                break
            }
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                break
            }
        }
    }
}

@Composable
internal fun GroupHeaderRow(
    title: String,
    count: Int
) {
    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$title ($count)",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.accent
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = win11.border,
            thickness = 1.dp
        )
    }
}

@Composable
internal fun BlankAreaContextMenu(
    expanded: Boolean,
    anchorOffset: IntOffset,
    state: ExplorerUiState,
    hasItems: Boolean,
    actions: WinExplorerActions,
    onDismiss: () -> Unit,
    onRequestNewFolder: () -> Unit,
    onRequestNewFile: () -> Unit,
    onRequestCurrentDirProperties: () -> Unit,
    onRequestShareCurrentDir: () -> Unit,
    onRequestMapNetworkDrive: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    var viewSubMenuExpanded by remember { mutableStateOf(false) }
    var showSubMenuExpanded by remember { mutableStateOf(false) }
    var sortSubMenuExpanded by remember { mutableStateOf(false) }
    var groupSubMenuExpanded by remember { mutableStateOf(false) }
    var newSubMenuExpanded by remember { mutableStateOf(false) }

    val closeAll = {
        showSubMenuExpanded = false
        viewSubMenuExpanded = false
        sortSubMenuExpanded = false
        groupSubMenuExpanded = false
        newSubMenuExpanded = false
        onDismiss()
    }

    Box(
        modifier = Modifier
            .offset { anchorOffset }
            .size(1.dp)
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = closeAll,
            offset = DpOffset.Zero
        ) {
            // 1. 查看 >
            Box {
                DropdownMenuItem(
                    text = { Text("查看", fontSize = 13.sp) },
                    leadingIcon = { Icon(AppIcons.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        sortSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = false
                        viewSubMenuExpanded = !viewSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = viewSubMenuExpanded,
                    onDismissRequest = {
                        showSubMenuExpanded = false
                        viewSubMenuExpanded = false
                    },
                    submenu = true
                ) {
                    ViewMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, fontSize = 13.sp) },
                            leadingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ActiveDotIcon(state.viewMode == mode)
                                    Icon(viewModeIcon(mode), contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = {
                                actions.setViewMode(mode)
                                closeAll()
                            }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("详细信息窗格", fontSize = 13.sp) },
                        enabled = !state.isThisPc,
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(state.rightPaneMode == RightPaneMode.DETAILS)
                                Icon(AppIcons.ViewSidebar, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            val next = if (state.rightPaneMode == RightPaneMode.DETAILS) RightPaneMode.NONE else RightPaneMode.DETAILS
                            actions.setRightPaneMode(next)
                            closeAll()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("预览窗格", fontSize = 13.sp) },
                        enabled = !state.isThisPc,
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(state.rightPaneMode == RightPaneMode.PREVIEW)
                                Icon(AppIcons.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            val next = if (state.rightPaneMode == RightPaneMode.PREVIEW) RightPaneMode.NONE else RightPaneMode.PREVIEW
                            actions.setRightPaneMode(next)
                            closeAll()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Box {
                        DropdownMenuItem(
                            text = { Text("显示", fontSize = 13.sp) },
                            trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { showSubMenuExpanded = !showSubMenuExpanded }
                        )
                        DropdownMenu(
                            expanded = showSubMenuExpanded,
                            onDismissRequest = { showSubMenuExpanded = false },
                            submenu = true
                        ) {
                            ShowSubMenuItem(
                                label = "导航窗格",
                                checked = state.isSidebarVisible,
                                icon = AppIcons.ViewSidebar,
                                onClick = {
                                    actions.toggleSidebar()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "紧凑视图",
                                checked = state.isCompactView,
                                icon = AppIcons.ViewCompact,
                                onClick = {
                                    actions.toggleCompactView()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "项目复选框",
                                checked = state.showItemCheckBoxes,
                                icon = AppIcons.CheckBox,
                                onClick = {
                                    actions.toggleItemCheckBoxes()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "文件扩展名",
                                checked = state.showFileExtensions,
                                icon = AppIcons.Description,
                                onClick = {
                                    actions.toggleFileExtensions()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "隐藏的项目",
                                checked = state.showHiddenFiles,
                                icon = AppIcons.Visibility,
                                onClick = {
                                    actions.toggleHiddenFiles()
                                    closeAll()
                                }
                            )
                        }
                    }
                }
            }

            // 2. 排序方式 >
            Box {
                DropdownMenuItem(
                    text = { Text("排序方式", fontSize = 13.sp) },
                    enabled = !state.isThisPc,
                    leadingIcon = { Icon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = false
                        sortSubMenuExpanded = !sortSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = sortSubMenuExpanded,
                    onDismissRequest = { sortSubMenuExpanded = false },
                    submenu = true
                ) {
                    SortColumn.entries.forEach { col ->
                        DropdownMenuItem(
                            text = { Text(col.label, fontSize = 13.sp) },
                            leadingIcon = { ActiveDotIcon(state.sortColumn == col) },
                            onClick = {
                                actions.setSort(col, state.sortOrder)
                                closeAll()
                            }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("递增", fontSize = 13.sp) },
                        leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.ASCENDING) },
                        onClick = {
                            actions.setSort(state.sortColumn, SortOrder.ASCENDING)
                            closeAll()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("递减", fontSize = 13.sp) },
                        leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.DESCENDING) },
                        onClick = {
                            actions.setSort(state.sortColumn, SortOrder.DESCENDING)
                            closeAll()
                        }
                    )
                }
            }

            // 3. 分组依据 >
            Box {
                DropdownMenuItem(
                    text = { Text("分组依据", fontSize = 13.sp) },
                    enabled = !state.isThisPc,
                    leadingIcon = { Icon(AppIcons.ViewList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        sortSubMenuExpanded = false
                        newSubMenuExpanded = false
                        groupSubMenuExpanded = !groupSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = groupSubMenuExpanded,
                    onDismissRequest = { groupSubMenuExpanded = false },
                    submenu = true
                ) {
                    GroupByColumn.entries.forEach { col ->
                        DropdownMenuItem(
                            text = { Text(col.label, fontSize = 13.sp) },
                            leadingIcon = { ActiveDotIcon(state.groupBy == col) },
                            onClick = {
                                actions.setGroupBy(col)
                                closeAll()
                            }
                        )
                    }
                }
            }

            // 4. 刷新
            DropdownMenuItem(
                text = { Text("刷新", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = { Text("F5", fontSize = 11.sp, color = win11.textSecondary) },
                onClick = {
                    closeAll()
                    actions.refresh()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            // 5. 粘贴（剪贴板为空时置灰保留，符合 Windows 11 右键菜单视觉习惯）
            val canPaste = !state.clipboard.isEmpty && !state.isVirtualRoot
            val pasteText = if (!state.clipboard.isEmpty) "粘贴 (${state.clipboard.items.size} 项)" else "粘贴"
            DropdownMenuItem(
                text = { Text(pasteText, fontSize = 13.sp) },
                enabled = canPaste,
                leadingIcon = { Icon(AppIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = { Text("Ctrl+V", fontSize = 11.sp, color = win11.textSecondary) },
                onClick = {
                    closeAll()
                    actions.pasteIntoDirectory(state.currentPath)
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            // 6. 新建 >
            Box {
                DropdownMenuItem(
                    text = { Text("新建", fontSize = 13.sp) },
                    enabled = !state.isVirtualRoot,
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        sortSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = !newSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = newSubMenuExpanded,
                    onDismissRequest = { newSubMenuExpanded = false },
                    submenu = true
                ) {
                    DropdownMenuItem(
                        text = { Text("文件夹", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_folder),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            onRequestNewFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("文本文档", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_text),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            onRequestNewFile()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.WORD.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_word),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.WORD)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.PPT.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_ppt),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.PPT)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.EXCEL.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_excel),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.EXCEL)
                        }
                    )
                }
            }

            if (!state.isVirtualRoot) {
                DropdownMenuItem(
                    text = { Text("全选", fontSize = 13.sp) },
                    enabled = hasItems,
                    leadingIcon = { Icon(AppIcons.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Text("Ctrl+A", fontSize = 11.sp, color = win11.textSecondary) },
                    onClick = {
                        closeAll()
                        actions.selectAll()
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            when {
                state.isThisPc -> {
                    DropdownMenuItem(
                        text = { Text("扫描存储设备", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_this_pc),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.refreshVolumes()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("映射网络驱动器...", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestMapNetworkDrive()
                        }
                    )
                }

                state.isNetwork -> {
                    DropdownMenuItem(
                        text = { Text("扫描局域网设备", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_network),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.scanNetwork()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("映射网络驱动器...", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestMapNetworkDrive()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("开启本机文件共享...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestShareCurrentDir()
                        }
                    )
                }

                else -> {
                    if (!state.isRemotePath) {
                        DropdownMenuItem(
                            text = { Text("共享此文件夹...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                closeAll()
                                onRequestShareCurrentDir()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("复制当前路径", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            actions.copyPathToClipboard(state.currentPath)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("属性", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestCurrentDirProperties()
                        }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            DropdownMenuItem(
                text = { Text("在终端中打开", fontSize = 13.sp) },
                leadingIcon = { Icon(AppIcons.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    closeAll()
                    actions.openTerminal()
                }
            )
            if (!state.isVirtualRoot) {
                DropdownMenuItem(
                    text = { Text("空间分析...", fontSize = 13.sp) },
                    leadingIcon = { Icon(AppIcons.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        closeAll()
                        actions.openSpaceAnalysis()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DetailsHeaderRow(
    sortColumn: SortColumn,
    sortOrder: SortOrder,
    showCheckBoxSpacer: Boolean,
    columns: List<SortColumn>,
    columnWidths: Map<SortColumn, Dp>,
    visibleColumns: Set<SortColumn>,
    onSortClick: (SortColumn) -> Unit,
    onResize: (SortColumn, SortColumn, Float) -> Unit,
    onResizeEnd: () -> Unit,
    onFitColumn: (SortColumn) -> Unit,
    onFitAll: () -> Unit,
    onToggleColumn: (SortColumn) -> Unit,
    onShowColumnChooser: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    var menuColumn by remember { mutableStateOf(SortColumn.NAME) }
    var menuAnchor by remember { mutableStateOf<IntRect?>(null) }
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val checkboxPx = with(density) { (if (showCheckBoxSpacer) 34.dp else 0.dp).toPx() }
    val handlePx = with(density) { COLUMN_HANDLE_WIDTH.toPx() }
    val widthsPx = columnWidths.mapValues { with(density) { it.value.toPx() } }
    val currentColumns by rememberUpdatedState(columns)
    val currentWidthsPx by rememberUpdatedState(widthsPx)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(win11.contentSurface)
            .padding(horizontal = 8.dp)
            .onGloballyPositioned { rowCoordinates = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            val change = event.changes.firstOrNull() ?: continue
                            val pos = change.position
                            change.consume()
                            var cursor = checkboxPx
                            var target = SortColumn.NAME
                            currentColumns.forEach { col ->
                                val w = currentWidthsPx[col] ?: 0f
                                if (pos.x >= cursor && pos.x <= cursor + w) target = col
                                cursor += w + handlePx
                            }
                            val coords = rowCoordinates
                            if (coords != null) {
                                val winPos = coords.localToWindow(pos)
                                menuColumn = target
                                menuAnchor = IntRect(
                                    winPos.x.roundToInt(),
                                    winPos.y.roundToInt(),
                                    winPos.x.roundToInt(),
                                    winPos.y.roundToInt()
                                )
                                menuOpen = true
                            }
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showCheckBoxSpacer) {
            Spacer(Modifier.width(34.dp))
        }
        columns.forEachIndexed { index, col ->
            SortableHeaderCell(
                column = col,
                activeColumn = sortColumn,
                sortOrder = sortOrder,
                alignEnd = col == SortColumn.SIZE,
                width = columnWidths[col] ?: 0.dp,
                onClick = { onSortClick(col) },
                onRequestMenu = { anchor ->
                    menuColumn = col
                    menuAnchor = anchor
                    menuOpen = true
                }
            )
            if (index < columns.lastIndex) {
                val nextCol = columns[index + 1]
                ColumnResizeHandle(
                    win11 = win11,
                    onDrag = { delta -> onResize(col, nextCol, delta) },
                    onDragEnd = onResizeEnd,
                    onDoubleTap = { onFitColumn(col) }
                )
            }
        }
        Spacer(Modifier.width(28.dp))
    }

    DetailsHeaderMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        anchorBounds = menuAnchor,
        targetColumn = menuColumn,
        visibleColumns = visibleColumns,
        onFitColumn = { col ->
            menuOpen = false
            onFitColumn(col)
        },
        onFitAll = {
            menuOpen = false
            onFitAll()
        },
        onToggleColumn = { col -> onToggleColumn(col) },
        onOtherColumns = {
            menuOpen = false
            onShowColumnChooser()
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SortableHeaderCell(
    column: SortColumn,
    activeColumn: SortColumn,
    sortOrder: SortOrder,
    onClick: () -> Unit,
    onRequestMenu: (IntRect?) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    alignEnd: Boolean = false
) {
    val win11 = LocalWin11Colors.current
    val isActive = column == activeColumn
    var cellCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .fillMaxHeight()
            .onGloballyPositioned { cellCoordinates = it }
            .clip(RoundedCornerShape(4.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    val rect = cellCoordinates?.boundsInWindow()?.let { r ->
                        IntRect(
                            r.left.roundToInt(),
                            r.top.roundToInt(),
                            r.right.roundToInt(),
                            r.bottom.roundToInt()
                        )
                    }
                    onRequestMenu(rect)
                }
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = column.label,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isActive) win11.accent else win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        if (isActive) {
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = if (sortOrder == SortOrder.ASCENDING) AppIcons.ArrowUpward else AppIcons.ArrowDownward,
                contentDescription = null,
                tint = win11.accent,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}
