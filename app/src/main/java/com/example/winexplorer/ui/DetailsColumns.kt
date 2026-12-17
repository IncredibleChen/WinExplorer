package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.winexplorer.DetailsColumnStore
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.SortColumn
import com.example.winexplorer.describeFileType
import com.example.winexplorer.displayName
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import kotlin.math.roundToInt

/** 列分隔拖拽柄宽度（同时用于表头与行的对齐间距） */
internal val COLUMN_HANDLE_WIDTH = 8.dp

/** 各列最小宽度 */
internal val COLUMN_MIN_WIDTHS: Map<SortColumn, Dp> = mapOf(
    SortColumn.NAME to 72.dp,
    SortColumn.DATE_MODIFIED to 68.dp,
    SortColumn.TYPE to 56.dp,
    SortColumn.SIZE to 52.dp,
    SortColumn.DATE_CREATED to 84.dp,
    SortColumn.AUTHOR to 60.dp
)

/** 将已保存的全列比例与当前可见列结合，归一化为「可见列比例」（和为 1）。 */
internal fun normalizedVisibleFractions(
    saved: Map<SortColumn, Float>,
    visible: List<SortColumn>
): Map<SortColumn, Float> {
    if (visible.isEmpty()) return emptyMap()
    val weights = visible.associateWith { col ->
        saved[col]?.takeIf { it > 0f } ?: DetailsColumnStore.DEFAULT_FRACTIONS.getValue(col)
    }
    val sum = weights.values.sum().takeIf { it > 0f } ?: 1f
    return weights.mapValues { (_, v) -> v / sum }
}

/**
 * 按「期望宽度」分配可见列：尽量贴合期望值，同时保证每列不小于最小宽度并填满总宽度。
 * 返回各列占总宽度的比例（和为 1）。
 */
internal fun distributeFractions(
    desiredPx: Map<SortColumn, Float>,
    minPx: Map<SortColumn, Float>,
    totalPx: Float
): Map<SortColumn, Float> {
    if (desiredPx.isEmpty() || totalPx <= 0f) return emptyMap()
    val cols = desiredPx.keys.toList()
    val desiredSum = desiredPx.values.sum().takeIf { it > 0f } ?: 1f
    val widths = desiredPx.mapValues { (_, v) -> v * totalPx / desiredSum }.toMutableMap()

    for (round in 0 until cols.size + 1) {
        val pinned = cols.filter { (widths[it] ?: 0f) < (minPx[it] ?: 0f) - 0.01f }
        if (pinned.isEmpty()) break
        pinned.forEach { widths[it] = minPx[it] ?: 0f }
        val free = cols.filter { it !in pinned }
        if (free.isEmpty()) break
        val pinnedSum = pinned.sumOf { (widths[it] ?: 0f).toDouble() }.toFloat()
        val freeTotal = (totalPx - pinnedSum).coerceAtLeast(0f)
        val freeDesiredSum = free.sumOf { (desiredPx[it] ?: 0f).toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
        free.forEach { c -> widths[c] = freeTotal * (desiredPx.getValue(c) / freeDesiredSum) }
    }

    val sum = widths.values.sum().takeIf { it > 0f } ?: 1f
    return widths.mapValues { (_, v) -> v / sum }
}

/** 估算某列「调整为合适大小」时所需的像素宽度。 */
internal fun computeFittedColumnPx(
    column: SortColumn,
    items: List<FileItemParcel>,
    showFileExtensions: Boolean,
    isCompact: Boolean,
    density: Density
): Float {
    fun spPx(sp: Float): Float = with(density) { sp.sp.toPx() }
    fun measure(text: String, sizePx: Float): Float {
        val paint = android.graphics.Paint().apply {
            textSize = sizePx
            typeface = android.graphics.Typeface.DEFAULT
        }
        return paint.measureText(text)
    }
    val pad = with(density) { 14.dp.toPx() }
    val width = when (column) {
        SortColumn.NAME -> {
            val header = measure("名称", spPx(12f)) + with(density) { (12.dp + 3.dp).toPx() }
            val iconAndGap = with(density) { (20.dp + 8.dp).toPx() }
            val maxItem = items.maxOfOrNull {
                measure(it.displayName(showFileExtensions), spPx(if (isCompact) 12f else 13f))
            } ?: 0f
            maxOf(header, iconAndGap + maxItem)
        }
        SortColumn.DATE_MODIFIED -> {
            val header = measure("修改日期", spPx(12f))
            val maxItem = items.maxOfOrNull {
                val text = if (isCompact) {
                    formatTimestamp(it.lastModified).substringBefore(' ')
                } else {
                    formatTimestamp(it.lastModified)
                }
                measure(text, spPx(if (isCompact) 11f else 12f))
            } ?: 0f
            maxOf(header, maxItem)
        }
        SortColumn.TYPE -> {
            val header = measure("类型", spPx(12f))
            val maxItem = items.maxOfOrNull { measure(describeFileType(it), spPx(12f)) } ?: 0f
            maxOf(header, maxItem)
        }
        SortColumn.SIZE -> {
            val header = measure("大小", spPx(12f))
            val maxItem = items.maxOfOrNull {
                if (it.isDirectory) 0f else measure(formatFileSize(it.size), spPx(12f))
            } ?: 0f
            maxOf(header, maxItem)
        }
        SortColumn.DATE_CREATED -> {
            val header = measure("创建日期", spPx(12f))
            val maxItem = items.maxOfOrNull {
                val created = it.createdDate
                if (created <= 0L) return@maxOfOrNull 0f
                val text = if (isCompact) {
                    formatTimestamp(created).substringBefore(' ')
                } else {
                    formatTimestamp(created)
                }
                measure(text, spPx(if (isCompact) 11f else 12f))
            } ?: 0f
            maxOf(header, maxItem)
        }
        SortColumn.AUTHOR -> {
            val header = measure("作者", spPx(12f))
            val maxItem = items.maxOfOrNull {
                if (it.author.isBlank()) 0f else measure(it.author, spPx(12f))
            } ?: 0f
            maxOf(header, maxItem)
        }
    }
    return (width + pad).coerceAtLeast(with(density) { 48.dp.toPx() })
}

/** 表头列分隔线上的拖拽调整柄：左右拖动调整相邻两列宽度，双击自动适配左列。 */
@Composable
internal fun ColumnResizeHandle(
    win11: Win11Colors,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val density = LocalDensity.current
    val stepPx = with(density) { 16.dp.toPx() }
    Box(
        modifier = modifier
            .width(COLUMN_HANDLE_WIDTH)
            .fillMaxHeight()
            .semantics {
                contentDescription = "调整列宽，双击自动适配左侧列"
                onClick(label = "自动适配列宽") {
                    currentOnDoubleTap()
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction("向左调整列宽") {
                        currentOnDrag(-stepPx)
                        currentOnDragEnd()
                        true
                    },
                    CustomAccessibilityAction("向右调整列宽") {
                        currentOnDrag(stepPx)
                        currentOnDragEnd()
                        true
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        currentOnDragEnd()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnDragEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.x)
                    }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { currentOnDoubleTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(if (dragging) 2.dp else 1.dp)
                .fillMaxHeight()
                .background(if (dragging) win11.accent else win11.border)
        )
    }
}

/** 表头右键/长按菜单（Windows 详细信息视图列头菜单） */
@Composable
internal fun DetailsHeaderMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: IntRect?,
    targetColumn: SortColumn?,
    visibleColumns: Set<SortColumn>,
    onFitColumn: (SortColumn) -> Unit,
    onFitAll: () -> Unit,
    onToggleColumn: (SortColumn) -> Unit,
    onOtherColumns: () -> Unit
) {
    Win11FlyoutMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchorBounds = anchorBounds
    ) {
        Win11FlyoutMenuItem(
            text = "将列调整为合适的大小(S)",
            onClick = {
                onDismissRequest()
                onFitColumn(targetColumn ?: SortColumn.NAME)
            }
        )
        Win11FlyoutMenuItem(
            text = "将所有列调整为合适的大小(A)",
            onClick = {
                onDismissRequest()
                onFitAll()
            }
        )
        Win11FlyoutDivider()
        SortColumn.entries.forEach { col ->
            val checked = col in visibleColumns
            val enabled = col != SortColumn.NAME
            val tint = LocalWin11Colors.current.let { if (enabled) it.textPrimary else it.textSecondary.copy(alpha = 0.45f) }
            Win11FlyoutMenuItem(
                text = col.label,
                enabled = enabled,
                leadingIcon = {
                    if (checked) {
                        Box(
                            modifier = Modifier.size(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                },
                onClick = { onToggleColumn(col) }
            )
        }
        Win11FlyoutDivider()
        Win11FlyoutMenuItem(
            text = "其他(M)...",
            onClick = {
                onDismissRequest()
                onOtherColumns()
            }
        )
    }
}

/** 「选择详细信息」列选择对话框（Windows 列头菜单「其他(M)...」） */
@Composable
internal fun ChooseColumnsDialog(
    initialVisible: Set<SortColumn>,
    onDismiss: () -> Unit,
    onConfirm: (Set<SortColumn>) -> Unit
) {
    val win11 = LocalWin11Colors.current
    var draft by remember { mutableStateOf(initialVisible) }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.width(340.dp),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "选择详细信息",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = win11.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11IconButton(onClick = requestClose, buttonSize = 32.dp) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        shape = RoundedCornerShape(4.dp),
                        color = win11.contentSurfaceAlt,
                        border = BorderStroke(1.dp, win11.border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "详细信息列（名称列始终显示）",
                                fontSize = 11.sp,
                                color = win11.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SortColumn.entries.forEach { col ->
                                Win11CheckRow(
                                    label = col.label,
                                    checked = col in draft,
                                    win11 = win11,
                                    enabled = col != SortColumn.NAME,
                                    onCheckedChange = { checked ->
                                        draft = if (checked) draft + col else draft - col
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        Win11DialogButton("确定", win11 = win11, primary = true, onClick = {
                            val result = draft.filter { it != SortColumn.NAME }.toSet() + SortColumn.NAME
                            onConfirm(result)
                            requestClose()
                        })
                        Win11DialogButton("取消", win11 = win11, onClick = requestClose)
                    }
                }
            }
        }
    }
}
