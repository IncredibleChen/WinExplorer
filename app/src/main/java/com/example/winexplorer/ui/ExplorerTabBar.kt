package com.example.winexplorer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ExplorerTabUi
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.R
import com.example.winexplorer.ui.theme.LocalWin11Colors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Windows 11 资源管理器风格标签页栏：
 * - 标签页顶部圆角，激活标签使用内容面板色 + 描边，非激活透明/悬停高亮
 * - 「+」新建标签页（Ctrl+T）
 * - 关闭按钮（✕）/ 长按或右键菜单：在新窗口中打开标签页、关闭标签页
 * - 向下拖出标签页（竖向拖动超过阈值）→ 新窗口（Android 独立任务窗口；平板桌面/自由窗口模式下即独立窗口）
 */
@Composable
fun ExplorerTabBar(
    tabs: List<ExplorerTabUi>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: (String) -> Unit,
    onPopOutTab: (String) -> Unit
) {
    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(win11.toolbarBackground)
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
            displayedTabs.forEach { tab ->
                key(tab.id) {
                    val visibleState = remember(tab.id) {
                        MutableTransitionState(false).apply { targetState = true }
                    }
                    visibleState.targetState = tab.id in currentIds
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
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) },
                            onPopOut = { onPopOutTab(tab.id) }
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
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onPopOut: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf<IntRect?>(null) }
    val popOutThresholdPx = with(density) { 56.dp.toPx() }
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)

    fun openMenuAtTab() {
        val rect = coords?.boundsInWindow()?.let { r ->
            IntRect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
        }
        menuAnchor = rect
        menuOpen = true
    }

    Row(
        modifier = Modifier
            .padding(end = 2.dp)
            .height(34.dp)
            .widthIn(min = 96.dp, max = 190.dp)
            .clip(shape)
            .background(
                when {
                    active -> win11.contentSurface
                    hovered -> win11.hoverFill
                    else -> Color.Transparent
                }
            )
            .then(if (active) Modifier.border(1.dp, win11.border, shape) else Modifier)
            .onGloballyPositioned { coords = it }
            // 拖出标签页变成新窗口（向下拖出超过阈值）
            .pointerInput(tab.id) {
                val threshold = popOutThresholdPx
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var total = Offset.Zero
                    var triggered = false
                    while (!triggered) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        total += change.positionChange()
                        if (total.y > threshold && abs(total.y) > abs(total.x) * 1.15f) {
                            triggered = true
                            change.consume()
                            onPopOut()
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

private fun tabIconRes(path: String): Int = when {
    path == ExplorerUiState.THIS_PC_PATH -> R.drawable.win11_ic_this_pc
    path == ExplorerUiState.NETWORK_PATH || path.startsWith(ExplorerUiState.SMB_PREFIX) -> R.drawable.win11_ic_network
    path == ExplorerUiState.DEFAULT_ROOT_PATH -> R.drawable.win11_ic_drive_primary
    path == "/" -> R.drawable.win11_ic_drive_root
    else -> R.drawable.win11_ic_folder_documents
}
