package com.example.winexplorer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

/**
 * Windows 11 风格对话框控件集：
 * - 统一 4dp 圆角、1dp 细边、悬停/按下/聚焦颜色过渡与按压缩放动效
 * - 禁用 ripple，交互反馈完全使用 hoverFill / selectionFill / accent 动画
 */

@Composable
fun Win11DialogButton(
    label: String,
    win11: Win11Colors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
    loading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !loading
    val primaryBase = if (danger) Win11DangerRed else win11.accent
    val bgTarget = when {
        !enabled -> win11.contentSurfaceAlt
        primary -> when {
            pressed -> lerp(primaryBase, Color.Black, 0.12f)
            hovered -> lerp(primaryBase, Color.White, 0.14f)
            else -> primaryBase
        }
        pressed -> win11.selectionFill
        hovered -> win11.hoverFill
        else -> win11.contentSurface
    }
    val bg by animateColorAsState(bgTarget, tween(durationMillis = 120), label = "Win11BtnBg")
    val borderTarget = when {
        primary -> Color.Transparent
        !enabled -> win11.border.copy(alpha = 0.55f)
        pressed -> win11.accent.copy(alpha = 0.85f)
        hovered -> lerp(win11.border, win11.accent, 0.35f)
        else -> win11.border
    }
    val borderColor by animateColorAsState(borderTarget, tween(durationMillis = 120), label = "Win11BtnBorder")
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "Win11BtnScale"
    )
    val fg = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.45f)
        primary -> if (danger) Color.White else if (win11.isDark) Color(0xFF0A2E4A) else Color.White
        danger -> Win11DangerRed
        else -> win11.textPrimary
    }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .height(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .hoverable(interaction, enabled = active)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.6.dp,
                color = fg
            )
        } else if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                leadingIcon()
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (primary) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun Win11IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    buttonSize: Dp = 28.dp,
    content: @Composable () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        when {
            !enabled -> Color.Transparent
            pressed -> win11.selectionFill
            hovered -> win11.hoverFill
            else -> Color.Transparent
        },
        tween(durationMillis = 110),
        label = "Win11IconBtnBg"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.9f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "Win11IconBtnScale"
    )
    val fg = if (enabled) win11.textPrimary else win11.textSecondary.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .hoverable(interaction, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            content()
        }
    }
}

@Composable
fun Win11TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    win11: Win11Colors = LocalWin11Colors.current,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    isPassword: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    supportingText: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> win11.border.copy(alpha = 0.55f)
            focused -> win11.accent
            hovered -> lerp(win11.border, win11.textSecondary, 0.45f)
            else -> win11.border
        },
        animationSpec = tween(durationMillis = 140),
        label = "Win11FieldBorder"
    )
    val underlineAlpha by animateFloatAsState(
        targetValue = if (focused && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "Win11FieldUnderline"
    )
    val shape = RoundedCornerShape(4.dp)
    Column(modifier = modifier) {
        if (label != null) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (focused) win11.accent else win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .clip(shape)
                .background(if (enabled) win11.contentSurfaceAlt else win11.contentSurfaceAlt.copy(alpha = 0.5f))
                .border(1.dp, borderColor, shape)
                .hoverable(interaction, enabled = enabled)
        ) {
            val baseStyle = LocalTextStyle.current
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                textStyle = baseStyle.copy(
                    color = if (enabled) win11.textPrimary else win11.textSecondary.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    letterSpacing = 0.sp
                ),
                cursorBrush = SolidColor(win11.accent),
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                interactionSource = interaction,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 8.dp,
                        end = if (trailingIcon != null) 32.dp else 8.dp,
                        top = 7.dp,
                        bottom = 7.dp
                    ),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                fontSize = 12.sp,
                                color = win11.textSecondary.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )
            if (trailingIcon != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    trailingIcon()
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(win11.accent.copy(alpha = underlineAlpha))
            )
        }
        if (supportingText != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = supportingText,
                fontSize = 10.sp,
                color = win11.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun Win11Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    win11: Win11Colors = LocalWin11Colors.current
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // Windows 11 开关：轨道 40×20，滑块 12dp，左右留白 4dp
    val thumbOffset = animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = tween(durationMillis = 150),
        label = "Win11SwitchThumb"
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> win11.contentSurfaceAlt
            checked -> if (hovered) lerp(win11.accent, Color.White, 0.12f) else win11.accent
            hovered -> win11.hoverFill
            else -> win11.contentSurfaceAlt
        },
        animationSpec = tween(durationMillis = 140),
        label = "Win11SwitchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> win11.border.copy(alpha = 0.5f)
            checked -> win11.accent
            hovered -> lerp(win11.border, win11.textSecondary, 0.5f)
            else -> win11.textSecondary.copy(alpha = 0.6f)
        },
        animationSpec = tween(durationMillis = 140),
        label = "Win11SwitchBorder"
    )
    val thumbColor = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.45f)
        checked -> if (win11.isDark) Color(0xFF0A2E4A) else Color.White
        else -> win11.textSecondary
    }
    Box(
        modifier = modifier
            .width(40.dp)
            .height(20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .hoverable(interaction, enabled = enabled)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = null,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        with(density) { thumbOffset.value.toPx() }.roundToInt(),
                        0
                    )
                }
                .size(12.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
fun Win11ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    win11: Win11Colors = LocalWin11Colors.current
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> win11.contentSurfaceAlt
            selected -> win11.selectionFill
            pressed -> win11.selectionFill
            hovered -> win11.hoverFill
            else -> win11.contentSurface
        },
        animationSpec = tween(durationMillis = 130),
        label = "Win11ChipBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> win11.border.copy(alpha = 0.5f)
            selected -> win11.accent
            hovered -> lerp(win11.border, win11.accent, 0.35f)
            else -> win11.border
        },
        animationSpec = tween(durationMillis = 130),
        label = "Win11ChipBorder"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "Win11ChipScale"
    )
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .height(30.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .hoverable(interaction, enabled = enabled)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal,
            color = when {
                !enabled -> win11.textSecondary.copy(alpha = 0.45f)
                selected -> win11.accent
                else -> win11.textPrimary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun Win11RadioIndicator(
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    win11: Win11Colors = LocalWin11Colors.current
) {
    val ringColor by animateColorAsState(
        targetValue = when {
            !enabled -> win11.textSecondary.copy(alpha = 0.35f)
            selected -> win11.accent
            else -> win11.textSecondary.copy(alpha = 0.85f)
        },
        animationSpec = tween(durationMillis = 130),
        label = "Win11RadioRing"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "Win11RadioDot"
    )
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(1.5.dp, ringColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                }
                .clip(CircleShape)
                .background(if (enabled) win11.accent else win11.textSecondary.copy(alpha = 0.35f))
        )
    }
}

/**
 * 列表 / 卡片内使用的 Win11 复选框：视觉为 20dp 圆角 4dp 方框，宿主保留足够点击热区。
 */
@Composable
fun Win11ItemCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val win11 = LocalWin11Colors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            pressed -> win11.selectionFill
            hovered -> win11.hoverFill
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 110),
        label = "Win11ItemCheckBg"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .hoverable(interaction, enabled = enabled)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interaction,
                indication = null,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        Win11CheckBox(checked = checked, enabled = enabled, win11 = win11)
    }
}
