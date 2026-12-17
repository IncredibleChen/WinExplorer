package com.example.winexplorer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.winexplorer.ui.theme.LocalWin11Colors
import kotlinx.coroutines.delay

/** 对话框退场动画时长（与 Win11DialogHost 的 exit 动画对齐，略有余量） */
internal const val WIN11_DIALOG_EXIT_MILLIS = 150L

/**
 * 兼容层：与 Material3 同名的 Windows 风格下拉菜单。
 * 所有旧调用点无需修改签名即可统一获得 Win11 浮层样式与动效、正确的锚点/子菜单定位与 Esc/外部点击关闭。
 */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    submenu: Boolean = false,
    anchorBounds: IntRect? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val offsetPx = remember(offset, density) {
        with(density) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) }
    }
    Win11FlyoutMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchorBounds = anchorBounds,
        placement = if (submenu) Win11MenuPlacement.SUBMENU_RIGHT else Win11MenuPlacement.BELOW_END,
        offsetPx = offsetPx,
        content = content
    )
}

/**
 * 兼容层：与 Material3 同名的 Windows 风格菜单项。
 * 支持 text / leadingIcon / trailingIcon 插槽与 enabled 状态，视觉与 Win11FlyoutMenuItem 完全一致。
 */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    Win11MenuRow(
        textContent = text,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier
    )
}

/** 供对话框按钮在存在退场动画时请求关闭（先播放退场动画，再真正移除对话框） */
@Stable
class Win11DialogController {
    internal var dismissAction: (() -> Unit)? = null

    fun dismiss() {
        dismissAction?.invoke()
    }
}

/**
 * Windows 风格对话框容器：
 * - 进入：淡入 + 0.95→1 缩放（190ms）
 * - 退出：淡出 + 缩回 0.97（140ms），动画结束后才调用外部 onDismissRequest
 * - 返回键/点击外部统一走 requestClose，避免瞬间消失
 */
@Composable
fun Win11DialogHost(
    onDismissRequest: () -> Unit,
    content: @Composable (requestClose: () -> Unit) -> Unit
) {
    Win11AnimatedDialog(
        onDismissRequest = onDismissRequest,
        controller = null,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { requestClose -> content(requestClose) }
}

@Composable
private fun Win11AnimatedDialog(
    onDismissRequest: () -> Unit,
    controller: Win11DialogController?,
    properties: DialogProperties,
    content: @Composable (requestClose: () -> Unit) -> Unit
) {
    val transition = remember { MutableTransitionState(false).apply { targetState = true } }
    val closingState = remember { mutableStateOf(false) }
    val requestClose: () -> Unit = remember {
        {
            if (!closingState.value) {
                closingState.value = true
                transition.targetState = false
            }
        }
    }
    val closing = closingState.value
    SideEffect {
        if (controller != null) controller.dismissAction = requestClose
    }
    DisposableEffect(controller) {
        onDispose { if (controller != null) controller.dismissAction = null }
    }
    androidx.compose.runtime.LaunchedEffect(closing) {
        if (closing) {
            delay(WIN11_DIALOG_EXIT_MILLIS)
            onDismissRequest()
        }
    }
    Dialog(onDismissRequest = requestClose, properties = properties) {
        AnimatedVisibility(
            visibleState = transition,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(durationMillis = 140, easing = LinearOutSlowInEasing)) +
                scaleIn(
                    initialScale = 0.95f,
                    animationSpec = tween(durationMillis = 190, easing = FlyoutDialogEaseOut),
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                ),
            exit = fadeOut(tween(durationMillis = 100, easing = FastOutLinearInEasing)) +
                scaleOut(
                    targetScale = 0.97f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                ),
            label = "Win11Dialog"
        ) {
            content(requestClose)
        }
    }
}

private val FlyoutDialogEaseOut = androidx.compose.animation.core.CubicBezierEasing(0.10f, 0.90f, 0.20f, 1.0f)

/**
 * 兼容层：与 Material3 同名的 Windows 风格对话框（统一 8dp 圆角、1dp 描边、浮层阴影与缩放淡入淡出）。
 * 额外支持 controller：让对话框内原有按钮调用 onDismiss 时也走退场动画。
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    controller: Win11DialogController? = null
) {
    val win11 = LocalWin11Colors.current
    Win11AnimatedDialog(
        onDismissRequest = onDismissRequest,
        controller = controller,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier.widthIn(min = 300.dp, max = 480.dp),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    val inheritedTextStyle = LocalTextStyle.current
                    if (title != null) {
                        CompositionLocalProvider(
                            LocalContentColor provides win11.textPrimary,
                            LocalTextStyle provides inheritedTextStyle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp,
                                color = win11.textPrimary
                            )
                        ) {
                            title()
                        }
                    }
                    if (text != null) {
                        Spacer(Modifier.height(10.dp))
                        CompositionLocalProvider(
                            LocalContentColor provides win11.textPrimary,
                            LocalTextStyle provides inheritedTextStyle.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                letterSpacing = 0.sp,
                                color = win11.textPrimary
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 440.dp)
                            ) {
                                text()
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}
