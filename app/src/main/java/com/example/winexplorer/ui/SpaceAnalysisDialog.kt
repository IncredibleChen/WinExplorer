package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.DuplicateGroup
import com.example.winexplorer.SpaceAnalysisLogic
import com.example.winexplorer.SpaceAnalysisState
import com.example.winexplorer.SpaceCategory
import com.example.winexplorer.SpaceFile
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

private fun categoryColor(category: SpaceCategory): Color = when (category) {
    SpaceCategory.IMAGES -> Color(0xFF4FC3F7)
    SpaceCategory.VIDEO -> Color(0xFFBA68C8)
    SpaceCategory.AUDIO -> Color(0xFF4DD0A5)
    SpaceCategory.DOCUMENTS -> Color(0xFFFFB74D)
    SpaceCategory.ARCHIVES -> Color(0xFFF06292)
    SpaceCategory.APPS -> Color(0xFF9575CD)
    SpaceCategory.CODE -> Color(0xFF7986CB)
    SpaceCategory.OTHER -> Color(0xFF90A4AE)
}

/**
 * 空间分析与重复文件查找对话框：
 * - 扫描阶段：已扫描数量 + 当前路径 + 取消；
 * - 占用分布：分类占比条 + 占用排行 + 文件筛选（名称 / 扩展名 / 类别）+ 定位；
 * - 重复文件：仅对大小相同的候选做 SHA-256 校验，支持勾选、默认保留每组第一份、删除所选副本。
 */
@Composable
fun SpaceAnalysisDialog(
    state: SpaceAnalysisState,
    onFilterChange: (String) -> Unit,
    onRescan: () -> Unit,
    onCancelScan: () -> Unit,
    onStartDuplicateScan: () -> Unit,
    onToggleDuplicate: (String) -> Unit,
    onDeleteSelectedDuplicates: () -> Unit,
    onLocate: (SpaceFile) -> Unit,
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
            val dialogWidth = if (maxWidth >= 820.dp) 840.dp else maxWidth
            val dialogHeight = (maxHeight * 0.92f).coerceAtLeast(340.dp)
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
                    // 标题栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "空间分析",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = win11.textPrimary
                            )
                            Text(
                                text = state.rootPath,
                                fontSize = 11.sp,
                                color = win11.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Win11DialogButton(
                            label = "重新扫描",
                            win11 = win11,
                            enabled = !state.isScanning && !state.isHashing && !state.isDeleting && state.rootPath.isNotBlank(),
                            onClick = onRescan
                        )
                        Win11DialogButton(
                            label = "关闭",
                            win11 = win11,
                            enabled = !state.isDeleting,
                            onClick = requestClose
                        )
                    }

                    if (state.error != null) {
                        Text(
                            text = state.error,
                            fontSize = 12.sp,
                            color = Win11DangerRed,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val result = state.result
                    when {
                        state.isScanning -> {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(30.dp),
                                    strokeWidth = 2.5.dp,
                                    color = win11.accent
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "正在扫描存储占用...已扫描 ${state.scannedCount} 项",
                                    fontSize = 13.sp,
                                    color = win11.textPrimary
                                )
                                Text(
                                    text = state.scannedPath,
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Win11DialogButton(
                                    label = "取消扫描",
                                    win11 = win11,
                                    danger = true,
                                    onClick = onCancelScan
                                )
                            }
                        }

                        result == null -> {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = state.message ?: "尚未扫描",
                                    fontSize = 13.sp,
                                    color = win11.textSecondary
                                )
                                Spacer(Modifier.height(10.dp))
                                Win11DialogButton(
                                    label = "开始扫描",
                                    win11 = win11,
                                    primary = true,
                                    enabled = !state.isScanning,
                                    onClick = onRescan
                                )
                            }
                        }

                        else -> {
                            // 统计摘要
                            Text(
                                text = "总计 ${formatFileSize(result.totalBytes)} · ${result.totalFiles} 个文件 · ${result.totalDirs} 个文件夹",
                                fontSize = 12.sp,
                                color = win11.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.message != null && !state.isHashing && state.duplicateGroups.isEmpty()) {
                                Text(
                                    text = state.message!!,
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 占用分布条
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                result.categories.take(6).forEach { usage ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = usage.category.label,
                                            fontSize = 11.sp,
                                            color = win11.textPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.width(74.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(8.dp)
                                                .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                                                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                                        ) {
                                            val f = usage.fraction.coerceIn(0f, 1f)
                                            if (f > 0f) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(f)
                                                        .height(8.dp)
                                                        .background(categoryColor(usage.category), RoundedCornerShape(4.dp))
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${formatFileSize(usage.bytes)} · ${usage.count} 项 · ${SpaceAnalysisLogic.formatPercent(usage.fraction)}",
                                            fontSize = 10.sp,
                                            color = win11.textSecondary,
                                            maxLines = 1,
                                            modifier = Modifier.width(150.dp)
                                        )
                                    }
                                }
                            }

                            // 筛选框
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                                    .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
                                    .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (state.filter.isEmpty()) {
                                    Text(
                                        "筛选文件（名称 / 路径 / 扩展名 / 类别，如 apk、图片）",
                                        fontSize = 12.sp,
                                        color = win11.textSecondary
                                    )
                                }
                                BasicTextField(
                                    value = state.filter,
                                    onValueChange = onFilterChange,
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = 12.sp, color = win11.textPrimary),
                                    cursorBrush = SolidColor(win11.accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            val filteredFiles = remember(result, state.filter) {
                                if (state.filter.isBlank()) {
                                    result.largestFiles
                                } else {
                                    SpaceAnalysisLogic.filterFiles(result.allFiles, state.filter)
                                }
                            }
                            val listTitle = if (state.filter.isBlank()) {
                                "占用最大的 ${result.largestFiles.size} 个文件"
                            } else {
                                "筛选结果 ${filteredFiles.size} 项（最多显示前 200 项）"
                            }
                            val shownFiles = if (state.filter.isBlank()) filteredFiles else filteredFiles.take(200)

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                item(key = "files_header") {
                                    Text(
                                        text = listTitle,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = win11.textPrimary,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                                if (shownFiles.isEmpty()) {
                                    item(key = "files_empty") {
                                        Text(
                                            text = "没有匹配的文件",
                                            fontSize = 12.sp,
                                            color = win11.textSecondary
                                        )
                                    }
                                } else {
                                    items(
                                        items = shownFiles,
                                        key = { "sf_${it.path}" },
                                        contentType = { "space_file" }
                                    ) { file ->
                                        SpaceFileRow(
                                            file = file,
                                            enabled = !state.isDeleting,
                                            onLocate = { onLocate(file) }
                                        )
                                    }
                                }

                                // 重复文件区
                                item(key = "dup_header") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "重复文件",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = win11.textPrimary
                                        )
                                        if (state.duplicateGroups.isEmpty() && !state.isHashing) {
                                            Text(
                                                text = state.message ?: "对大小相同的候选文件进行 SHA-256 校验，找出内容完全相同的副本。",
                                                fontSize = 11.sp,
                                                color = win11.textSecondary
                                            )
                                            Win11DialogButton(
                                                label = "查找重复文件",
                                                win11 = win11,
                                                enabled = !state.isScanning && !state.isDeleting,
                                                onClick = onStartDuplicateScan
                                            )
                                        }
                                        if (state.isHashing) {
                                            Text(
                                                text = "正在校验内容指纹 ${state.hashedCount}/${state.hashTotal}...",
                                                fontSize = 11.sp,
                                                color = win11.textSecondary
                                            )
                                            SpaceProgressBar(
                                                fraction = if (state.hashTotal > 0) {
                                                    state.hashedCount.toFloat() / state.hashTotal.toFloat()
                                                } else {
                                                    0f
                                                },
                                                color = win11.accent
                                            )
                                            Win11DialogButton(
                                                label = "取消查找",
                                                win11 = win11,
                                                onClick = onCancelScan
                                            )
                                        }
                                    }
                                }

                                if (state.duplicateGroups.isNotEmpty()) {
                                    item(key = "dup_actions") {
                                        DuplicateActions(
                                            state = state,
                                            onDelete = onDeleteSelectedDuplicates
                                        )
                                    }
                                    item(key = "dup_groups") {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            state.duplicateGroups.forEach { group ->
                                                DuplicateGroupCard(
                                                    group = group,
                                                    selected = state.selectedForDeletion,
                                                    enabled = !state.isDeleting,
                                                    onToggle = onToggleDuplicate,
                                                    onLocate = onLocate
                                                )
                                            }
                                        }
                                    }
                                }
                                item(key = "bottom_spacer") { Spacer(Modifier.height(8.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceFileRow(file: SpaceFile, enabled: Boolean, onLocate: () -> Unit) {
    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = file.category.label,
            fontSize = 10.sp,
            color = categoryColor(file.category),
            maxLines = 1,
            modifier = Modifier
                .width(64.dp)
                .background(categoryColor(file.category).copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                fontSize = 12.sp,
                color = win11.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.path,
                fontSize = 10.sp,
                color = win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formatFileSize(file.size),
            fontSize = 11.sp,
            color = win11.textPrimary,
            maxLines = 1
        )
        SpaceTextAction("定位", enabled = enabled, onClick = onLocate)
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selected: Set<String>,
    enabled: Boolean,
    onToggle: (String) -> Unit,
    onLocate: (SpaceFile) -> Unit
) {
    val win11 = LocalWin11Colors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
            .border(1.dp, win11.border, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "${group.files.size} 个相同副本 · 每个 ${formatFileSize(group.size)} · 可释放 ${formatFileSize(group.reclaimableBytes)}",
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        group.files.forEach { file ->
            val checked = file.path in selected
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Win11ItemCheckbox(
                    checked = checked,
                    onCheckedChange = { onToggle(file.path) },
                    enabled = enabled,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        fontSize = 12.sp,
                        color = win11.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = file.path,
                        fontSize = 10.sp,
                        color = win11.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SpaceTextAction("定位", enabled = enabled, onClick = { onLocate(file) })
            }
        }
    }
}

@Composable
private fun DuplicateActions(
    state: SpaceAnalysisState,
    onDelete: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    var confirm by remember(state.duplicateGroups, state.selectedForDeletion.size, state.isDeleting) {
        mutableStateOf(false)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = state.message ?: "发现 ${state.duplicateGroups.size} 组重复文件",
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!confirm) {
                Win11DialogButton(
                    label = "删除所选副本 (${state.selectedForDeletion.size})",
                    win11 = win11,
                    danger = true,
                    enabled = state.selectedForDeletion.isNotEmpty() && !state.isDeleting && !state.isHashing,
                    loading = state.isDeleting,
                    onClick = { confirm = true }
                )
            } else {
                Text(
                    text = "确认删除 ${state.selectedForDeletion.size} 个副本？此操作不可撤销。",
                    fontSize = 11.sp,
                    color = Win11DangerRed,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Win11DialogButton(
                    label = "取消",
                    win11 = win11,
                    enabled = !state.isDeleting,
                    onClick = { confirm = false }
                )
                Win11DialogButton(
                    label = "确认删除",
                    win11 = win11,
                    danger = true,
                    enabled = !state.isDeleting,
                    loading = state.isDeleting,
                    onClick = {
                        confirm = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun SpaceTextAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val win11 = LocalWin11Colors.current
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = text,
        fontSize = 11.sp,
        color = if (enabled) win11.accent else win11.textSecondary.copy(alpha = 0.5f),
        maxLines = 1,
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

@Composable
private fun SpaceProgressBar(fraction: Float, color: Color) {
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
                    .background(color, RoundedCornerShape(3.dp))
            )
        }
    }
}
