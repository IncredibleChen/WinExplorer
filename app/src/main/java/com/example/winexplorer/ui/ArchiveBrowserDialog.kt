package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ArchiveBrowserState
import com.example.winexplorer.ArchiveTreeNode
import com.example.winexplorer.R
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

/**
 * 压缩包内浏览与按需提取对话框：
 * - 左侧：树形缩进条目列表 + 筛选 + 多选（目录勾选包含其全部子项，无需完整解压）；
 * - 右侧：所选条目预览（文本按编码解码，二进制提示提取后查看）；
 * - 底部：提取勾选项（保持目录结构写入压缩包所在目录）、进度、取消。
 */
@Composable
fun ArchiveBrowserDialog(
    state: ArchiveBrowserState,
    onQueryChange: (String) -> Unit,
    onToggleSelect: (ArchiveTreeNode) -> Unit,
    onPreview: (String) -> Unit,
    onClosePreview: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onExtract: () -> Unit,
    onCancelExtract: () -> Unit,
    onClose: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Win11DialogHost(onDismissRequest = { if (state.isExtracting) onCancelExtract() else onClose() }) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 800.dp) 820.dp else maxWidth
            val dialogHeight = (maxHeight * 0.9f).coerceAtLeast(360.dp)
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .height(dialogHeight),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 标题
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "浏览压缩包 · ${state.archive.name}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = win11.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${state.format.label} · ${state.entries.size} 项")
                                    val dirs = state.entries.count { it.entry.isDirectory }
                                    append("（${dirs} 个文件夹）")
                                    if (state.selected.isNotEmpty()) append(" · 已选 ${state.selected.size} 项")
                                },
                                fontSize = 11.sp,
                                color = win11.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Win11DialogButton(
                            label = "关闭",
                            win11 = win11,
                            enabled = !state.isExtracting,
                            onClick = requestClose
                        )
                    }

                    // 工具栏：筛选 + 全选/清除
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (state.query.isEmpty()) {
                                Text("筛选条目（名称 / 路径）", fontSize = 12.sp, color = win11.textSecondary)
                            }
                            BasicTextField(
                                value = state.query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                enabled = !state.isExtracting,
                                textStyle = TextStyle(fontSize = 12.sp, color = win11.textPrimary),
                                cursorBrush = SolidColor(win11.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Win11DialogButton(
                            label = "全选文件",
                            win11 = win11,
                            enabled = state.entries.isNotEmpty() && !state.isExtracting,
                            onClick = onSelectAll
                        )
                        Win11DialogButton(
                            label = "清除选择",
                            win11 = win11,
                            enabled = state.selected.isNotEmpty() && !state.isExtracting,
                            onClick = onClearSelection
                        )
                    }

                    // 错误 / 进度 / 提示
                    if (state.error != null) {
                        Text(
                            text = state.error,
                            fontSize = 12.sp,
                            color = Win11DangerRed,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.isExtracting) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = state.message ?: "正在提取...",
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${state.progressDone}/${state.progressTotal}",
                                    fontSize = 11.sp,
                                    color = win11.textSecondary
                                )
                                Win11DialogButton(
                                    label = "取消提取",
                                    win11 = win11,
                                    danger = true,
                                    onClick = onCancelExtract
                                )
                            }
                            ExtractionProgressBar(
                                fraction = if (state.progressTotal > 0) {
                                    state.progressDone.toFloat() / state.progressTotal.toFloat()
                                } else {
                                    0f
                                },
                                accent = win11.accent
                            )
                        }
                    } else if (state.message != null) {
                        Text(
                            text = state.message,
                            fontSize = 12.sp,
                            color = win11.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 主体：列表 + 预览
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                        ) {
                            when {
                                state.isLoading -> Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp,
                                        color = win11.accent
                                    )
                                    Text(
                                        text = "正在读取压缩包目录...",
                                        fontSize = 12.sp,
                                        color = win11.textSecondary,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }

                                state.entries.isEmpty() && state.error == null -> Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("压缩包为空", fontSize = 12.sp, color = win11.textSecondary)
                                }

                                else -> {
                                    val filtered = remember(state.entries, state.query) {
                                        com.example.winexplorer.ArchiveBrowserSupport.filterTree(state.entries, state.query)
                                    }
                                    if (filtered.isEmpty()) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("没有匹配的条目", fontSize = 12.sp, color = win11.textSecondary)
                                        }
                                    } else {
                                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                                            items(
                                                items = filtered,
                                                key = { it.entry.name },
                                                contentType = { if (it.entry.isDirectory) "arc_dir" else "arc_file" }
                                            ) { node ->
                                                ArchiveEntryRow(
                                                    node = node,
                                                    selected = isArchiveNodeSelected(node, state.selected),
                                                    previewing = state.previewEntry == node.entry.name,
                                                    enabled = !state.isExtracting,
                                                    onToggle = { onToggleSelect(node) },
                                                    onPreview = { onPreview(node.entry.name) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 右侧预览区
                        if (state.previewEntry != null) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .weight(0.85f)
                                    .fillMaxHeight()
                                    .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                                    .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = state.previewEntry.substringAfterLast('/'),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = win11.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "关闭",
                                            fontSize = 11.sp,
                                            color = win11.accent,
                                            modifier = Modifier
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = onClosePreview
                                                )
                                                .padding(4.dp)
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when {
                                            state.previewLoading -> Column(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp,
                                                    color = win11.accent
                                                )
                                            }

                                            state.previewBinary -> Text(
                                                text = "二进制文件，未直接预览。\n勾选后点击「提取选中」，提取到目录后再打开查看。",
                                                fontSize = 12.sp,
                                                color = win11.textSecondary,
                                                lineHeight = 18.sp
                                            )

                                            else -> Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(rememberScrollState())
                                            ) {
                                                Text(
                                                    text = state.previewText.orEmpty(),
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp,
                                                    color = win11.textPrimary
                                                )
                                                if (state.previewTruncated) {
                                                    Text(
                                                        text = "\n[内容已截断，仅预览前部分]",
                                                        fontSize = 11.sp,
                                                        color = win11.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 底部操作
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "勾选文件或文件夹后仅提取所选内容（保持目录结构）到压缩包所在目录，不会完整解压",
                            fontSize = 11.sp,
                            color = win11.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11DialogButton(
                            label = "提取选中 (${state.selected.size})",
                            win11 = win11,
                            primary = true,
                            enabled = state.selected.isNotEmpty() && !state.isExtracting && !state.isLoading,
                            loading = state.isExtracting,
                            onClick = onExtract
                        )
                    }
                }
            }
        }
    }
}

private fun isArchiveNodeSelected(node: ArchiveTreeNode, selected: Set<String>): Boolean {
    val name = node.entry.name
    if (name in selected) return true
    if (node.entry.isDirectory) {
        return selected.any { it == name || it.startsWith("$name/") || name.startsWith("$it/") }
    }
    return selected.any { it.isNotEmpty() && name.startsWith("$it/") }
}

@Composable
private fun ArchiveEntryRow(
    node: ArchiveTreeNode,
    selected: Boolean,
    previewing: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onPreview: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val entry = node.entry
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        previewing -> win11.selectionFill
        selected -> win11.selectionFill.copy(alpha = 0.35f)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = { if (entry.isDirectory) onToggle() else onPreview() }
            )
            .padding(start = (6 + node.depth * 14).dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Win11ItemCheckbox(
            checked = selected,
            onCheckedChange = { onToggle() },
            enabled = enabled,
            modifier = Modifier.size(22.dp)
        )
        if (entry.isDirectory) {
            Image(
                painter = painterResource(R.drawable.win11_ic_folder),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        } else {
            Icon(
                imageVector = AppIcons.Description,
                contentDescription = null,
                tint = win11.textSecondary,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = entry.displayName,
            fontSize = 12.sp,
            color = win11.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!entry.isDirectory) {
            Text(
                text = formatFileSize(entry.size),
                fontSize = 11.sp,
                color = win11.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ExtractionProgressBar(fraction: Float, accent: Color) {
    val win11 = LocalWin11Colors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(win11.contentSurfaceAlt, RoundedCornerShape(3.dp))
            .border(1.dp, win11.border, RoundedCornerShape(3.dp))
    ) {
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(f)
                    .height(6.dp)
                    .background(accent, RoundedCornerShape(3.dp))
            )
        }
    }
}
