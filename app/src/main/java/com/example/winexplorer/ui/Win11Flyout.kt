package com.example.winexplorer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

/**
 * Windows 11 风格浮出菜单：
 * - 自锚点向下展开：纵向展开 + 淡入 + 0.97→1 轻微缩放（约 180ms，Fluent 减速曲线）
 * - 关闭：淡出 + 向上收拢（约 110ms）
 * - 8dp 圆角 + 1dp 描边 + 浮层阴影，焦点/外部点击/返回键自动关闭
 */
private val FlyoutEaseOut = CubicBezierEasing(0.10f, 0.90f, 0.20f, 1.0f)
private val FlyoutScaleOrigin = TransformOrigin(1f, 0f)

/** 菜单相对锚点的摆放方式 */
enum class Win11MenuPlacement {
    /** 工具栏/按钮浮出：在锚点下方、右缘对齐 */
    BELOW_END,
    /** 鼠标右键/长按：以落点（小锚点）为基准向右下展开，越界自动翻转 */
    CONTEXT_POINT,
    /** 级联子菜单：在父菜单项右侧、顶对齐展开，右侧空间不足时翻到左侧 */
    SUBMENU_RIGHT
}

@Composable
fun Win11FlyoutMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: IntRect? = null,
    placement: Win11MenuPlacement = Win11MenuPlacement.BELOW_END,
    offsetPx: IntOffset = IntOffset.Zero,
    minWidth: Dp = 136.dp,
    maxWidth: Dp = 272.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = expanded
    if (!transition.currentState && !transition.targetState) return

    Popup(
        popupPositionProvider = remember(density, anchorBounds, placement, offsetPx) {
            Win11FlyoutPositionProvider(
                gapPx = with(density) { 4.dp.roundToPx() },
                marginPx = with(density) { 8.dp.roundToPx() },
                explicitAnchor = anchorBounds,
                placement = placement,
                offsetPx = offsetPx
            )
        },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        AnimatedVisibility(
            visibleState = transition,
            enter = fadeIn(tween(durationMillis = 120, easing = LinearOutSlowInEasing)) +
                expandVertically(
                    animationSpec = tween(durationMillis = 180, easing = FlyoutEaseOut),
                    expandFrom = Alignment.Top
                ) +
                scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(durationMillis = 180, easing = FlyoutEaseOut),
                    transformOrigin = FlyoutScaleOrigin
                ),
            exit = fadeOut(tween(durationMillis = 80, easing = FastOutLinearInEasing)) +
                shrinkVertically(
                    animationSpec = tween(durationMillis = 110, easing = FastOutLinearInEasing),
                    shrinkTowards = Alignment.Top
                ) +
                scaleOut(
                    targetScale = 0.97f,
                    animationSpec = tween(durationMillis = 110, easing = FastOutLinearInEasing),
                    transformOrigin = FlyoutScaleOrigin
                ),
            label = "Win11Flyout"
        ) {
            // Windows 11 浮层：深色模式略亮于窗口、浅色模式接近纯白，配 1dp 细边与大阴影柔和抬升层级
            val menuSurface = if (win11.isDark) win11.toolbarBackground else win11.contentSurfaceAlt
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = menuSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 12.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        // 宽度按最宽菜单项的固有宽度自适应，避免固定宽度造成右侧大片留白
                        .widthIn(min = minWidth, max = maxWidth)
                        .width(IntrinsicSize.Max)
                        .padding(vertical = 4.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun Win11FlyoutMenuItem(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Win11MenuRow(
        textContent = {
            Text(
                text = text,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = leadingIcon,
        trailingIcon = null,
        enabled = enabled,
        danger = danger,
        onClick = onClick
    )
}

/** 通用 Windows 菜单项行：支持任意文本插槽与尾部（快捷键提示 / 子菜单箭头）插槽 */
@Composable
internal fun Win11MenuRow(
    textContent: @Composable () -> Unit,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false
) {
    val win11 = LocalWin11Colors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        !enabled -> Color.Transparent
        pressed -> win11.selectionFill
        hovered -> win11.hoverFill
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.45f)
        danger -> Win11DangerRed
        else -> win11.textPrimary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 0.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .hoverable(interaction, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .heightIn(min = 32.dp)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                // Windows 11 菜单图标 16dp 高：单图标 / 「圆点 + 图标」组合都按内容展开，超出的高度约束到 16dp
                Box(
                    modifier = Modifier
                        .widthIn(min = 16.dp)
                        .heightIn(max = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    leadingIcon()
                }
            }
        }
        Box {
            // 保留外层主题注入的用户字体，仅覆盖菜单字号/行高/颜色；不设 weight 让菜单宽度按内容收敛
            val inheritedTextStyle = LocalTextStyle.current
            CompositionLocalProvider(
                LocalContentColor provides fg,
                LocalTextStyle provides inheritedTextStyle.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    letterSpacing = 0.sp,
                    color = fg
                )
            ) {
                textContent()
            }
        }
        if (trailingIcon != null) {
            Spacer(Modifier.weight(1f))
            CompositionLocalProvider(
                LocalContentColor provides if (enabled) win11.textSecondary else win11.textSecondary.copy(alpha = 0.45f)
            ) {
                Box(
                    modifier = Modifier.heightIn(max = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    trailingIcon()
                }
            }
        }
    }
}

@Composable
fun Win11FlyoutDivider() {
    val win11 = LocalWin11Colors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        HorizontalDivider(color = win11.border, thickness = 1.dp)
    }
}

/**
 * 浮出菜单位置：
 * - BELOW_END：默认贴锚点下方、右缘对齐
 * - CONTEXT_POINT / 1dp 级小锚点：以落点为左上角向右下展开，越界翻转
 * - SUBMENU_RIGHT：子菜单展在父项右侧，空间不足翻到左侧
 */
private class Win11FlyoutPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int,
    private val explicitAnchor: IntRect? = null,
    private val placement: Win11MenuPlacement = Win11MenuPlacement.BELOW_END,
    private val offsetPx: IntOffset = IntOffset.Zero
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val anchor = explicitAnchor ?: anchorBounds
        val popupW = popupContentSize.width
        val popupH = popupContentSize.height
        val margin = marginPx
        val gap = gapPx
        val effectivePlacement = when {
            anchor.width <= 2 && anchor.height <= 2 && placement == Win11MenuPlacement.BELOW_END ->
                Win11MenuPlacement.CONTEXT_POINT
            else -> placement
        }
        val belowY = anchor.bottom + gap
        val raw = when (effectivePlacement) {
            Win11MenuPlacement.SUBMENU_RIGHT -> {
                val right = anchor.right + gap
                if (right + popupW <= windowSize.width - margin) {
                    IntOffset(right, anchor.top - gap)
                } else {
                    IntOffset(anchor.left - popupW - gap, anchor.top - gap)
                }
            }

            Win11MenuPlacement.CONTEXT_POINT -> {
                val x = if (anchor.left + popupW <= windowSize.width - margin) {
                    anchor.left
                } else {
                    anchor.left - popupW
                }
                val y = if (anchor.top + popupH <= windowSize.height - margin) {
                    anchor.top
                } else {
                    anchor.top - popupH
                }
                IntOffset(x, y)
            }

            Win11MenuPlacement.BELOW_END -> {
                // 优先左缘对齐锚点（Windows 11 命令栏下拉习惯）；右侧空间不足时改为右缘对齐
                val left = anchor.left
                val x = if (left + popupW <= windowSize.width - margin) {
                    left
                } else {
                    anchor.right - popupW
                }
                IntOffset(x, belowY)
            }
        }
        val x = (raw.x + offsetPx.x).coerceIn(margin, (windowSize.width - popupW - margin).coerceAtLeast(margin))
        val y = (raw.y + offsetPx.y).coerceIn(margin, (windowSize.height - popupH - margin).coerceAtLeast(margin))
        return IntOffset(x, y)
    }
}
