package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.TerminalUiState
import com.example.winexplorer.TerminalLineKind
import com.example.winexplorer.ui.theme.LocalWin11Colors

private val TerminalBackground = Color(0xFF101418)
private val TerminalInputBackground = Color(0xFF1B222B)
private val TerminalBorder = Color(0xFF2D333B)
private val TerminalText = Color(0xFFE6EDF3)
private val TerminalMuted = Color(0xFF8B949E)
private val TerminalPrompt = Color(0xFF7FDBCA)
private val TerminalError = Color(0xFFFF7B72)

private val QUICK_COMMANDS = listOf("ls -la", "pwd", "df -h", "id", "whoami", "uname -a")

/**
 * 内置终端 / ADB Shell 对话框：
 * - 通过 Shizuku 特权进程执行 shell 命令，默认工作目录为打开终端时的当前目录；
 * - 固定深色终端外观、等宽字体、输出区自动滚动到底部；
 * - 支持快捷命令、清屏、运行中状态与错误退出码提示。
 */
@Composable
fun TerminalDialog(
    state: TerminalUiState,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    Win11DialogHost(onDismissRequest = onClose) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 820.dp) 840.dp else maxWidth
            val dialogHeight = (maxHeight * 0.88f).coerceAtLeast(320.dp)
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .height(dialogHeight),
                shape = RoundedCornerShape(8.dp),
                color = TerminalBackground,
                border = BorderStroke(1.dp, TerminalBorder),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 标题栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "终端 · ADB Shell",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TerminalText
                        )
                        Text(
                            text = state.cwd,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TerminalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TerminalTextAction("清屏", enabled = state.lines.isNotEmpty(), onClick = onClear)
                        TerminalTextAction("关闭", enabled = true, onClick = onClose)
                    }

                    // 输出区
                    val scrollState = rememberScrollState()
                    LaunchedEffect(state.lines.size) {
                        scrollState.scrollTo(scrollState.maxValue)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF0A0E12), RoundedCornerShape(4.dp))
                            .border(1.dp, TerminalBorder, RoundedCornerShape(4.dp))
                            .verticalScroll(scrollState)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (state.lines.isEmpty()) {
                            Text(
                                text = "输入命令后回车执行，例如 ls、pwd、df -h。命令在 Shizuku Shell 进程中运行。",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TerminalMuted
                            )
                        }
                        state.lines.forEach { line ->
                            val color = when (line.kind) {
                                TerminalLineKind.COMMAND -> TerminalPrompt
                                TerminalLineKind.ERROR -> TerminalError
                                TerminalLineKind.INFO -> TerminalMuted
                                TerminalLineKind.OUTPUT -> TerminalText
                            }
                            Text(
                                text = line.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = color
                            )
                        }
                    }

                    // 快捷命令
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QUICK_COMMANDS.forEach { cmd ->
                            val interaction = remember(cmd) { MutableInteractionSource() }
                            Text(
                                text = cmd,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (state.isRunning) TerminalMuted.copy(alpha = 0.5f) else TerminalPrompt,
                                maxLines = 1,
                                modifier = Modifier
                                    .background(TerminalInputBackground, RoundedCornerShape(4.dp))
                                    .border(1.dp, TerminalBorder, RoundedCornerShape(4.dp))
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        enabled = !state.isRunning,
                                        onClick = { onQuickCommand(cmd) }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 输入行
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "$",
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TerminalPrompt
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .background(TerminalInputBackground, RoundedCornerShape(4.dp))
                                .border(1.dp, TerminalBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (state.input.isEmpty()) {
                                Text(
                                    text = if (state.isRunning) "命令执行中..." else "输入 shell 命令（回车执行）",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TerminalMuted
                                )
                            }
                            BasicTextField(
                                value = state.input,
                                onValueChange = onInputChange,
                                enabled = !state.isRunning,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TerminalText
                                ),
                                cursorBrush = SolidColor(TerminalPrompt),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Win11DialogButton(
                            label = if (state.isRunning) "执行中" else "运行",
                            win11 = LocalWin11Colors.current,
                            primary = true,
                            enabled = !state.isRunning && state.input.isNotBlank(),
                            loading = state.isRunning,
                            onClick = onSubmit
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalTextAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = text,
        fontSize = 12.sp,
        color = if (enabled) TerminalText else TerminalMuted.copy(alpha = 0.5f),
        modifier = Modifier
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    )
}
