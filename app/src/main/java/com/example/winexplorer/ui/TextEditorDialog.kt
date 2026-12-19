package com.example.winexplorer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.SyntaxKind
import com.example.winexplorer.SyntaxLanguage
import com.example.winexplorer.TextEditorState
import com.example.winexplorer.TextEditorSupport
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen

/**
 * 内置文本 / 代码编辑器（Win11 风格大尺寸对话框）：
 * - 等宽字体 + 基础语法高亮（大文本自动关闭高亮以保证输入流畅）；
 * - 显示语言、编码、只读 / 未保存状态；
 * - 支持只读大文件提示与远程文件只读打开提示。
 */
@Composable
fun TextEditorDialog(
    state: TextEditorState,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Win11DialogHost(onDismissRequest = onClose) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 760.dp) 780.dp else maxWidth
            val dialogHeight = (maxHeight * 0.92f).coerceAtLeast(300.dp)
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .height(dialogHeight),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 标题栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.item.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = win11.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                EditorBadge(state.language.label, win11.accent)
                                EditorBadge(state.encoding.label, win11.textSecondary)
                                if (state.readOnly) EditorBadge("只读", win11.warningAmber())
                                if (state.isDirty) EditorBadge("未保存", win11.accent)
                            }
                        }
                        Win11DialogButton(
                            label = "关闭",
                            win11 = win11,
                            onClick = requestClose
                        )
                    }

                    val infoMessage = state.error ?: state.message
                    if (infoMessage != null) {
                        Text(
                            text = infoMessage,
                            fontSize = 12.sp,
                            color = if (state.error != null) Win11DangerRed else win11.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 编辑区
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                            .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                    ) {
                        if (state.isLoading) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.width(26.dp),
                                    strokeWidth = 2.5.dp,
                                    color = win11.accent
                                )
                                Text(
                                    text = "正在读取文本文件...",
                                    fontSize = 12.sp,
                                    color = win11.textSecondary,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        } else {
                            val keywordColor = if (win11.isDark) Color(0xFF569CD6) else Color(0xFF0033B3)
                            val stringColor = if (win11.isDark) Color(0xFFCE9178) else Color(0xFFA31515)
                            val commentColor = if (win11.isDark) Color(0xFF6A9955) else Color(0xFF008000)
                            val numberColor = if (win11.isDark) Color(0xFFB5CEA8) else Color(0xFF098658)
                            val transformation = remember(
                                state.language,
                                state.highlightEnabled,
                                win11.textPrimary,
                                keywordColor,
                                stringColor,
                                commentColor,
                                numberColor
                            ) {
                                if (state.highlightEnabled) {
                                    SyntaxHighlightTransformation(
                                        language = state.language,
                                        baseColor = win11.textPrimary,
                                        keywordColor = keywordColor,
                                        stringColor = stringColor,
                                        commentColor = commentColor,
                                        numberColor = numberColor
                                    )
                                } else {
                                    VisualTransformation.None
                                }
                            }
                            BasicTextField(
                                value = state.text,
                                onValueChange = onTextChange,
                                readOnly = state.readOnly,
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = win11.textPrimary
                                ),
                                cursorBrush = SolidColor(win11.accent),
                                visualTransformation = transformation,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                            )
                        }
                    }

                    // 底部操作栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = buildString {
                                append("${state.text.length} 字符")
                                if (state.byteSize > 0L) append(" · 原文件 ${state.byteSize} 字节")
                                if (!state.highlightEnabled && !state.isLoading) append(" · 已关闭高亮")
                                if (state.readOnly) append(" · 只读")
                            },
                            fontSize = 11.sp,
                            color = win11.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!state.readOnly) {
                            Win11DialogButton(
                                label = if (state.isSaving) "保存中..." else "保存",
                                win11 = win11,
                                primary = true,
                                enabled = state.isDirty && !state.isSaving && !state.isLoading,
                                loading = state.isSaving,
                                onClick = onSave
                            )
                        }
                        Win11DialogButton(
                            label = "关闭",
                            win11 = win11,
                            onClick = requestClose
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorBadge(text: String, color: Color) {
    val win11 = LocalWin11Colors.current
    Text(
        text = text,
        fontSize = 10.sp,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .background(win11.contentSurfaceAlt, RoundedCornerShape(3.dp))
            .border(1.dp, win11.border, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

private fun com.example.winexplorer.ui.theme.Win11Colors.warningAmber(): Color =
    if (isDark) Color(0xFFFCE100) else Color(0xFF9D5D00)

/** 带单条缓存的语法高亮 VisualTransformation：文本未变化时直接复用上次结果 */
private class SyntaxHighlightTransformation(
    private val language: SyntaxLanguage,
    private val baseColor: Color,
    private val keywordColor: Color,
    private val stringColor: Color,
    private val commentColor: Color,
    private val numberColor: Color
) : VisualTransformation {
    private var cachedSource: String? = null
    private var cachedResult: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        if (source == cachedSource && cachedResult != null) {
            return TransformedText(cachedResult!!, OffsetMapping.Identity)
        }
        if (source.length > TextEditorSupport.HIGHLIGHT_MAX_CHARS) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val spans = TextEditorSupport.tokenize(source, language)
        val highlighted: AnnotatedString = buildAnnotatedString {
            var cursor = 0
            for (span in spans) {
                if (span.start > cursor) {
                    pushStyle(SpanStyle(color = baseColor))
                    append(source, cursor, span.start)
                    pop()
                }
                val color = when (span.kind) {
                    SyntaxKind.KEYWORD -> keywordColor
                    SyntaxKind.STRING -> stringColor
                    SyntaxKind.COMMENT -> commentColor
                    SyntaxKind.NUMBER -> numberColor
                }
                pushStyle(SpanStyle(color = color))
                append(source, span.start, span.end.coerceAtMost(source.length))
                pop()
                cursor = span.end.coerceAtMost(source.length)
            }
            if (cursor < source.length) {
                pushStyle(SpanStyle(color = baseColor))
                append(source, cursor, source.length)
                pop()
            }
        }
        cachedSource = source
        cachedResult = highlighted
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
