package com.example.winexplorer.ui

import android.content.ClipData
import android.graphics.Canvas
import android.graphics.Point
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ExplorerTabUi
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.R
import com.example.winexplorer.TabBarBounds
import com.example.winexplorer.TabDragDescriptor
import com.example.winexplorer.TabDropSide
import com.example.winexplorer.TabDropTarget
import com.example.winexplorer.TabLayoutInfo
import com.example.winexplorer.TabMergeLogic
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 解析当前拖拽会话的标签描述：
 * - ACTION_DRAG_STARTED / ENTERED / LOCATION 阶段系统只提供 ClipDescription（ClipData 仅在 ACTION_DROP 可用），
 *   因此把编码后的描述同时写入 ClipDescription.label，保证任何窗口在 shouldStart 阶段都能识别并接受拖拽；
 * - ACTION_DROP 阶段优先读 label，缺失时回退 ClipData 文本。
 */
internal fun DragAndDropEvent.tabMergeDescriptor(): TabDragDescriptor? {
    val androidEvent = toAndroidDragEvent()
    TabDragDescriptor.decodeClipText(androidEvent.clipDescription?.label?.toString())?.let { return it }
    val item = androidEvent.clipData?.let { clip -> if (clip.itemCount > 0) clip.getItemAt(0) else null }
    return TabDragDescriptor.decodeClipText(item?.text?.toString() ?: item?.uri?.toString())
}

/**
 * Windows 11 资源管理器风格标签页栏：
 * - 标签页顶部圆角，激活标签使用内容面板色 + 描边，非激活透明/悬停高亮
 * - 「+」新建标签页（Ctrl+T）；关闭按钮（✕）/ 长按或右键菜单：在新窗口中打开标签页、关闭标签页
 * - 拖动任意标签页（鼠标/触控，移动超过阈值）发起系统跨窗口 DragAndDrop：
 *   · 拖到另一个 WinExplorer 窗口的标签栏，按其标签左/右半区插入并显示强调色插入指示线；
 *     松开后目标窗口合并标签并激活显示其内容，来源窗口移除该标签（唯一标签时关闭窗口）；
 *   · 拖拽中离开原始位置达到分离距离（纵向离开标签栏，见 TabMergeLogic）→ 立即分离为独立窗口；
 *   · 拖出本窗口后松手且未被其他窗口接受、或松手位置距原始位置超过分离距离 → 回退为弹出独立窗口
 *     （由 ViewModel 在拖拽结束后处理）。
 * - 标签栏本身是落点目标（dragAndDropTarget），按 TabMergeLogic 解析落点与插入位置。
 */
@Composable
fun ExplorerTabBar(
    tabs: List<ExplorerTabUi>,
    activeTabId: String,
    windowId: String,
    onSelectTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: (String) -> Unit,
    onPopOutTab: (String) -> Unit,
    onPrepareMergeDrag: (String) -> TabDragDescriptor?,
    onAcceptMergeDrop: (TabDragDescriptor, String, TabDropSide) -> Boolean,
    onTabDragOrigin: (Offset) -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current

    // 目标窗口的落点状态：标签栏热区（根坐标）、各标签水平范围、当前插入位置预览
    val barBoundsState = remember { mutableStateOf<Rect?>(null) }
    val tabBounds = remember { mutableStateMapOf<String, Rect>() }
    val dropPreviewState = remember { mutableStateOf<TabDropTarget?>(null) }
    val tabsLatest = rememberUpdatedState(tabs)
    val acceptDropLatest = rememberUpdatedState(onAcceptMergeDrop)
    val prepareDragLatest = rememberUpdatedState(onPrepareMergeDrag)
    val dragOriginLatest = rememberUpdatedState(onTabDragOrigin)

    val dropTarget = remember(windowId) {
        object : DragAndDropTarget {
            private val slopPx: Float = with(density) { 8.dp.toPx() }

            private fun resolve(event: DragAndDropEvent): TabDropTarget? {
                val bar = barBoundsState.value ?: return null
                val visible = tabsLatest.value.mapNotNull { uiTab ->
                    tabBounds[uiTab.id]?.let { rect ->
                        TabLayoutInfo(uiTab.id, rect.left, rect.right)
                    }
                }
                if (visible.isEmpty()) return null
                val androidEvent = event.toAndroidDragEvent()
                return TabMergeLogic.resolveDrop(
                    x = androidEvent.x,
                    y = androidEvent.y,
                    bar = TabBarBounds(bar.left, bar.top, bar.right, bar.bottom),
                    tabs = visible,
                    verticalSlop = slopPx
                )
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val descriptor = event.tabMergeDescriptor()
                dropPreviewState.value = null
                if (descriptor == null) return false
                if (!TabMergeLogic.isAcceptableSource(descriptor.sourceWindowId, windowId)) return false
                val target = resolve(event) ?: return false
                return acceptDropLatest.value(descriptor, target.targetTabId, target.side)
            }

            override fun onEntered(event: DragAndDropEvent) {
                dropPreviewState.value = resolve(event)
            }

            override fun onMoved(event: DragAndDropEvent) {
                dropPreviewState.value = resolve(event)
            }

            override fun onExited(event: DragAndDropEvent) {
                dropPreviewState.value = null
            }

            override fun onEnded(event: DragAndDropEvent) {
                dropPreviewState.value = null
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(win11.toolbarBackground)
            .onGloballyPositioned { barBoundsState.value = it.boundsInRoot() }
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    val descriptor = event.tabMergeDescriptor()
                    descriptor != null &&
                        TabMergeLogic.isAcceptableSource(descriptor.sourceWindowId, windowId)
                },
                target = dropTarget
            )
            .padding(start = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // 标签与「+」按钮同处一个横向滚动容器：「+」紧跟最后一个标签右侧（Windows 11 行为）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.Bottom
        ) {
            val currentIds = remember(tabs) { tabs.map { it.id }.toSet() }
            var displayedTabs by remember { mutableStateOf(tabs) }
            LaunchedEffect(tabs) {
                val merged = displayedTabs.map { old ->
                    tabs.firstOrNull { it.id == old.id } ?: old
                }.toMutableList()
                tabs.forEach { fresh ->
                    if (displayedTabs.none { it.id == fresh.id }) merged.add(fresh)
                }
                displayedTabs = merged
                if (merged.any { it.id !in currentIds }) {
                    // 等退场动效播完再移除已关闭标签的占位项
                    delay(230)
                    displayedTabs = displayedTabs.filter { it.id in currentIds }
                }
            }
            LaunchedEffect(tabs.map { it.id }) {
                val alive = tabs.map { it.id }.toSet()
                val stale = tabBounds.keys.filter { it !in alive }
                stale.forEach { tabBounds.remove(it) }
            }
            displayedTabs.forEach { tab ->
                key(tab.id) {
                    val visibleState = remember(tab.id) {
                        MutableTransitionState(false).apply { targetState = true }
                    }
                    visibleState.targetState = tab.id in currentIds
                    val dropSide = dropPreviewState.value
                        ?.takeIf { it.targetTabId == tab.id }
                        ?.side
                    AnimatedVisibility(
                        visibleState = visibleState,
                        enter = fadeIn(tween(140, easing = LinearOutSlowInEasing)) +
                            expandHorizontally(
                                animationSpec = tween(180, easing = LinearOutSlowInEasing),
                                expandFrom = Alignment.Start
                            ),
                        exit = fadeOut(tween(90, easing = FastOutLinearInEasing)) +
                            shrinkHorizontally(
                                animationSpec = tween(160, easing = FastOutLinearInEasing),
                                shrinkTowards = Alignment.End
                            ),
                        modifier = Modifier.align(Alignment.Bottom)
                    ) {
                        ExplorerTabItem(
                            tab = tab,
                            active = tab.id == activeTabId,
                            canClose = tabs.size > 1,
                            dropSide = dropSide,
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) },
                            onPopOut = { onPopOutTab(tab.id) },
                            onPrepareMergeDrag = { prepareDragLatest.value(tab.id) },
                            onDragOrigin = { origin -> dragOriginLatest.value(origin) },
                            onBoundsChange = { id, rect ->
                                if (tabBounds[id] != rect) {
                                    tabBounds[id] = rect
                                }
                            }
                        )
                    }
                }
            }

            // 新建标签页按钮：紧邻最后一个标签
            val plusInteraction = remember { MutableInteractionSource() }
            val plusHovered by plusInteraction.collectIsHoveredAsState()
            val plusPressed by plusInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .align(Alignment.Bottom)
                    .padding(start = 4.dp, bottom = 3.dp)
                    .size(30.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        when {
                            plusPressed -> win11.selectionFill
                            plusHovered -> win11.hoverFill
                            else -> Color.Transparent
                        }
                    )
                    .hoverable(plusInteraction)
                    .clickable(interactionSource = plusInteraction, indication = null, onClick = onNewTab),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新建标签页 (Ctrl+T)",
                    tint = win11.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerTabItem(
    tab: ExplorerTabUi,
    active: Boolean,
    canClose: Boolean,
    dropSide: TabDropSide?,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onPopOut: () -> Unit,
    onPrepareMergeDrag: () -> TabDragDescriptor?,
    onDragOrigin: (Offset) -> Unit,
    onBoundsChange: (String, Rect) -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf<IntRect?>(null) }
    val prepareDragLatest = rememberUpdatedState(onPrepareMergeDrag)
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (dropSide != null) 1f else 0f,
        animationSpec = tween(120),
        label = "TabDropIndicator"
    )

    fun openMenuAtTab() {
        val rect = coords?.boundsInWindow()?.let { r ->
            IntRect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
        }
        menuAnchor = rect
        menuOpen = true
    }

    Box(
        modifier = Modifier
            .padding(end = 2.dp)
            .height(34.dp)
            .widthIn(min = 96.dp, max = 190.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    when {
                        active -> win11.contentSurface
                        hovered -> win11.hoverFill
                        else -> Color.Transparent
                    }
                )
                .then(if (active) Modifier.border(1.dp, win11.border, shape) else Modifier)
                .onGloballyPositioned {
                    coords = it
                    onBoundsChange(tab.id, it.boundsInRoot())
                }
                // 拖动任意标签页：移动超过阈值即发起系统跨窗口拖拽（合并到其他窗口 / 拖出窗口外新建窗口）
                .pointerInput(tab.id) {
                    val slop = viewConfiguration.touchSlop.coerceAtLeast(with(density) { 8.dp.toPx() })
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var total = Offset.Zero
                        var triggered = false
                        while (!triggered) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            total += change.positionChange()
                            if (total.getDistance() > slop) {
                                triggered = true
                                change.consume()
                                val descriptor = prepareDragLatest.value()
                                if (descriptor != null) {
                                    // 记录标签中心（根坐标）作为分离距离的原始位置基准
                                    coords?.boundsInRoot()?.center?.let(onDragOrigin)
                                    val size = coords?.size
                                    val shadowW = size?.width?.takeIf { it > 0 }
                                        ?: with(density) { 150.dp.roundToPx() }
                                    val shadowH = size?.height?.takeIf { it > 0 }
                                        ?: with(density) { 34.dp.roundToPx() }
                                    startTabMergeDrag(view, descriptor, win11, shadowW, shadowH)
                                }
                            }
                        }
                    }
                }
                // 鼠标右键打开标签页菜单
                .pointerInput(tab.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.forEach { it.consume() }
                                openMenuAtTab()
                            }
                        }
                    }
                }
                .hoverable(interaction)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onSelect,
                    onLongClick = { openMenuAtTab() }
                )
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Image(
                painter = painterResource(tabIconRes(tab.path)),
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = tab.title,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                color = if (active) win11.textPrimary else win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (active || hovered) {
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onClose
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭标签页",
                        tint = win11.textSecondary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // 插入位置提示：目标标签左/右边缘的强调色竖线（淡入淡出）
        if (indicatorAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(
                        if (dropSide == TabDropSide.BEFORE) Alignment.CenterStart else Alignment.CenterEnd
                    )
                    .padding(vertical = 3.dp)
                    .width(2.dp)
                    .fillMaxHeight()
                    .alpha(indicatorAlpha)
                    .background(win11.accent, RoundedCornerShape(1.dp))
            )
        }
    }

    if (menuOpen) {
        Win11FlyoutMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            anchorBounds = menuAnchor
        ) {
            Win11FlyoutMenuItem(
                text = "在新窗口中打开标签页",
                onClick = {
                    menuOpen = false
                    onPopOut()
                }
            )
            Win11FlyoutMenuItem(
                text = "关闭标签页",
                enabled = canClose,
                onClick = {
                    menuOpen = false
                    onClose()
                }
            )
        }
    }
}

/** 发起系统跨窗口拖拽：ClipData 只携带编码后的 token 与来源窗口 id，状态负载留在进程内注册表 */
private fun startTabMergeDrag(
    view: View,
    descriptor: TabDragDescriptor,
    win11: Win11Colors,
    shadowWidthPx: Int,
    shadowHeightPx: Int
): Boolean {
    // label 在 ACTION_DRAG_STARTED 阶段即可跨窗口读取（ClipData 仅 DROP 阶段可用）
    val clip = ClipData.newPlainText(descriptor.encode(), descriptor.encode())
    val density = view.resources.displayMetrics.density
    val shadow = TabDragShadowBuilder(
        view = view,
        widthPx = shadowWidthPx.coerceAtLeast(1),
        heightPx = shadowHeightPx.coerceAtLeast(1),
        density = density,
        surfaceColor = win11.contentSurface.toArgb(),
        accentColor = win11.accent.toArgb()
    )
    return runCatching {
        view.startDragAndDrop(clip, shadow, descriptor, View.DRAG_FLAG_GLOBAL)
    }.getOrDefault(false)
}

/** 拖拽影子：按标签页尺寸绘制圆角卡片 + 强调色描边（避免默认整窗截图影子过大） */
private class TabDragShadowBuilder(
    view: View,
    private val widthPx: Int,
    private val heightPx: Int,
    private val density: Float,
    private val surfaceColor: Int,
    private val accentColor: Int
) : View.DragShadowBuilder(view) {

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(widthPx, heightPx)
        outShadowTouchPoint.set(widthPx / 2, heightPx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val radius = 8f * density
        val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceColor
        }
        canvas.drawRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radius, radius, fill)
        val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        canvas.drawRoundRect(
            stroke.strokeWidth / 2f,
            stroke.strokeWidth / 2f,
            widthPx - stroke.strokeWidth / 2f,
            heightPx - stroke.strokeWidth / 2f,
            radius,
            radius,
            stroke
        )
    }
}

private fun tabIconRes(path: String): Int = when {
    path == ExplorerUiState.THIS_PC_PATH -> R.drawable.win11_ic_this_pc
    path == ExplorerUiState.NETWORK_PATH || path.startsWith(ExplorerUiState.SMB_PREFIX) ||
        path.startsWith(ExplorerUiState.WEBDAV_PREFIX) -> R.drawable.win11_ic_network
    path == ExplorerUiState.DEFAULT_ROOT_PATH -> R.drawable.win11_ic_drive_primary
    path == "/" -> R.drawable.win11_ic_drive_root
    else -> R.drawable.win11_ic_folder_documents
}
