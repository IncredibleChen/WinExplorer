package com.example.winexplorer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.winexplorer.FontSettingsManager
import com.example.winexplorer.FontSettingsState
import com.example.winexplorer.ImportedFont
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

private val Win11FontTabs = listOf("常规", "字体列表", "预览")

private val LIST_SIZE_COL_WIDTH = 68.dp
private val LIST_DATE_COL_WIDTH = 112.dp
private val LIST_DIVIDER_WIDTH = 8.dp

/**
 * Windows 11「文件夹选项卡」风格的字体设置对话框：
 * - 选项卡：常规 / 字体列表 / 预览
 * - 常规：中文字体、英文字体分组（单选）
 * - 字体列表：详细信息视图（名称/大小/修改日期），仅「名称」列右缘可拖动调整列宽，双击恢复默认
 * - 预览：使用当前选择的字体实时渲染中英文示例
 * - 底部：确定 / 取消 / 应用（仅在有改动时可用）
 */
@Composable
fun FontSettingsDialog(
    manager: FontSettingsManager,
    onDismiss: () -> Unit,
    onApplied: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val initial = remember { manager.loadState() }
    var saved by remember { mutableStateOf(initial) }
    var current by remember { mutableStateOf(initial) }
    var imported by remember { mutableStateOf(manager.listImportedFonts()) }
    var selectedTab by remember { mutableStateOf(0) }
    var selectedFontId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var messageIsError by remember { mutableStateOf(false) }
    val hasChanges = current != saved

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            manager.importFont(uri).onSuccess { font ->
                imported = manager.listImportedFonts()
                selectedFontId = font.id
                selectedTab = 1
                messageIsError = false
                message = "已导入：${font.file.name}"
            }.onFailure { err ->
                messageIsError = true
                message = "导入失败：${err.message ?: "未知错误"}"
            }
        }
    }

    fun applyCurrent() {
        manager.saveState(current)
        saved = current
        onApplied()
    }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            // 平板宽屏固定 560dp，手机窄屏自适应可用宽度
            val dialogWidth = if (maxWidth >= 600.dp) 560.dp else maxWidth
            // 固定内容区高度，切换选项卡时对话框尺寸不跳动
            val panelHeight = (maxHeight * 0.48f).coerceIn(210.dp, 336.dp)

            Surface(
                modifier = Modifier.width(dialogWidth),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 标题栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "字体设置",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = win11.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = requestClose, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭",
                                tint = win11.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // 选项卡栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Win11FontTabs.forEachIndexed { index, title ->
                            Win11DialogTab(
                                title = title,
                                selected = selectedTab == index,
                                win11 = win11,
                                onClick = { selectedTab = index }
                            )
                        }
                    }

                    // 内容面板
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(panelHeight),
                        shape = RoundedCornerShape(topStart = 0.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        color = win11.contentSurfaceAlt,
                        border = BorderStroke(1.dp, win11.border)
                    ) {
                        when (selectedTab) {
                            0 -> FontGeneralTab(
                                win11 = win11,
                                imported = imported,
                                current = current,
                                onCjkChange = { current = current.copy(cjkFontId = it) },
                                onLatinChange = { current = current.copy(latinFontId = it) },
                                onImport = { picker.launch(arrayOf("*/*")) }
                            )

                            1 -> FontListTab(
                                win11 = win11,
                                imported = imported,
                                selectedFontId = selectedFontId,
                                onSelect = { selectedFontId = it },
                                onImport = { picker.launch(arrayOf("*/*")) },
                                onDelete = {
                                    val id = selectedFontId
                                    if (id != null) {
                                        val target = imported.firstOrNull { it.id == id }
                                        val deleted = manager.deleteFont(id)
                                        saved = manager.loadState()
                                        current = current.copy(
                                            cjkFontId = if (current.cjkFontId == id) FontSettingsManager.FONT_SYSTEM else current.cjkFontId,
                                            latinFontId = if (current.latinFontId == id) FontSettingsManager.FONT_SYSTEM else current.latinFontId
                                        )
                                        imported = manager.listImportedFonts()
                                        selectedFontId = null
                                        messageIsError = !deleted
                                        message = if (deleted) "已删除：${target?.file?.name ?: "字体"}" else "删除失败"
                                        onApplied()
                                    }
                                }
                            )

                            else -> FontPreviewTab(win11 = win11, manager = manager, current = current)
                        }
                    }

                    // 底部按钮栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = message,
                            fontSize = 11.sp,
                            color = if (messageIsError) Win11DangerRed else win11.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11DialogButton("确定", win11 = win11, primary = true, onClick = {
                            applyCurrent()
                            requestClose()
                        })
                        Win11DialogButton("取消", win11 = win11, onClick = requestClose)
                        Win11DialogButton("应用", win11 = win11, enabled = hasChanges, onClick = { applyCurrent() })
                    }
                }
            }
        }
    }
}

@Composable
private fun Win11DialogTab(
    title: String,
    selected: Boolean,
    win11: Win11Colors,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
    Box(
        modifier = Modifier
            .padding(end = 2.dp)
            .height(32.dp)
            .clip(shape)
            .background(
                when {
                    selected -> win11.contentSurfaceAlt
                    hovered -> win11.hoverFill
                    else -> Color.Transparent
                }
            )
            .then(if (selected) Modifier.border(1.dp, win11.border, shape) else Modifier)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) win11.textPrimary else win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FontGeneralTab(
    win11: Win11Colors,
    imported: List<ImportedFont>,
    current: FontSettingsState,
    onCjkChange: (String) -> Unit,
    onLatinChange: (String) -> Unit,
    onImport: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Win11GroupBox(title = "中文字体", win11 = win11) {
            Win11RadioRow(
                label = "系统默认",
                selected = current.cjkFontId == FontSettingsManager.FONT_SYSTEM,
                win11 = win11,
                onClick = { onCjkChange(FontSettingsManager.FONT_SYSTEM) }
            )
            imported.forEach { font ->
                Win11RadioRow(
                    label = font.displayName,
                    selected = current.cjkFontId == font.id,
                    win11 = win11,
                    trailing = font.file.extension.uppercase(),
                    onClick = { onCjkChange(font.id) }
                )
            }
        }

        Win11GroupBox(title = "英文字体（英文 / 数字）", win11 = win11) {
            Win11RadioRow(
                label = "系统默认",
                selected = current.latinFontId == FontSettingsManager.FONT_SYSTEM,
                win11 = win11,
                onClick = { onLatinChange(FontSettingsManager.FONT_SYSTEM) }
            )
            Win11RadioRow(
                label = "系统衬线（Serif）",
                selected = current.latinFontId == FontSettingsManager.FONT_SERIF,
                win11 = win11,
                onClick = { onLatinChange(FontSettingsManager.FONT_SERIF) }
            )
            Win11RadioRow(
                label = "系统等宽（Monospace）",
                selected = current.latinFontId == FontSettingsManager.FONT_MONOSPACE,
                win11 = win11,
                onClick = { onLatinChange(FontSettingsManager.FONT_MONOSPACE) }
            )
            imported.forEach { font ->
                Win11RadioRow(
                    label = font.displayName,
                    selected = current.latinFontId == font.id,
                    win11 = win11,
                    trailing = font.file.extension.uppercase(),
                    onClick = { onLatinChange(font.id) }
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Win11DialogButton("导入字体文件…", win11 = win11, onClick = onImport)
            Text(
                text = "支持 .ttf / .otf / .ttc，导入后在“字体列表”中管理",
                fontSize = 10.sp,
                color = win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FontListTab(
    win11: Win11Colors,
    imported: List<ImportedFont>,
    selectedFontId: String?,
    onSelect: (String?) -> Unit,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Win11DialogButton("导入字体文件…", win11 = win11, onClick = onImport)
            Win11DialogButton(
                label = "删除所选",
                win11 = win11,
                enabled = selectedFontId != null,
                danger = true,
                onClick = onDelete
            )
            Text(
                text = "拖动“名称”列右缘调整列宽，双击恢复",
                fontSize = 10.sp,
                color = win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                .background(win11.contentSurface)
        ) {
            if (imported.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("尚未导入字体", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = win11.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "点击“导入字体文件…”添加 .ttf / .otf / .ttc 字体。",
                        fontSize = 11.sp,
                        color = win11.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val totalPx = with(density) { maxWidth.toPx() }
                    val dividerPx = with(density) { LIST_DIVIDER_WIDTH.toPx() }
                    val sizeColPx = with(density) { LIST_SIZE_COL_WIDTH.toPx() }
                    val dateColPx = with(density) { LIST_DATE_COL_WIDTH.toPx() }
                    val minNamePx = with(density) { 72.dp.toPx() }
                    val maxNamePx = (totalPx - dividerPx - sizeColPx - dateColPx).coerceAtLeast(minNamePx)

                    var nameColPx by remember { mutableStateOf(maxNamePx) }
                    var draggingDivider by remember { mutableStateOf(false) }
                    LaunchedEffect(maxNamePx, minNamePx) {
                        nameColPx = nameColPx.coerceIn(minNamePx, maxNamePx)
                    }
                    val nameWidth = with(density) { nameColPx.toDp() }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // 列标题
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .background(win11.contentSurfaceAlt),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(nameWidth)
                                    .fillMaxHeight()
                                    .padding(start = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "名称",
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // 可拖动列宽调整柄（触控热区 8dp × 整行高度，双击恢复默认）
                            Box(
                                modifier = Modifier
                                    .width(LIST_DIVIDER_WIDTH)
                                    .fillMaxHeight()
                                    .pointerInput(minNamePx, maxNamePx) {
                                        detectDragGestures(
                                            onDragStart = { draggingDivider = true },
                                            onDragEnd = { draggingDivider = false },
                                            onDragCancel = { draggingDivider = false },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                nameColPx = (nameColPx + dragAmount.x).coerceIn(minNamePx, maxNamePx)
                                            }
                                        )
                                    }
                                    .pointerInput(maxNamePx) {
                                        detectTapGestures(onDoubleTap = { nameColPx = maxNamePx })
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(if (draggingDivider) 2.dp else 1.dp)
                                        .fillMaxHeight()
                                        .background(if (draggingDivider) win11.accent else win11.border)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(LIST_SIZE_COL_WIDTH)
                                    .fillMaxHeight()
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = "大小",
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(LIST_DATE_COL_WIDTH)
                                    .fillMaxHeight()
                                    .padding(start = 8.dp, end = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "修改日期",
                                    fontSize = 11.sp,
                                    color = win11.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = win11.border)

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            items(imported, key = { it.id }) { font ->
                                val selected = font.id == selectedFontId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .background(if (selected) win11.selectionFill else Color.Transparent)
                                        .clickable { onSelect(if (selected) null else font.id) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .width(nameWidth)
                                            .fillMaxHeight()
                                            .padding(start = 8.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.TextFormat,
                                            contentDescription = null,
                                            tint = win11.accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = font.file.name,
                                            fontSize = 12.sp,
                                            color = win11.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(Modifier.width(LIST_DIVIDER_WIDTH))
                                    Text(
                                        text = formatFileSize(font.file.length()),
                                        fontSize = 11.sp,
                                        color = win11.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier
                                            .width(LIST_SIZE_COL_WIDTH)
                                            .padding(horizontal = 6.dp)
                                    )
                                    Text(
                                        text = formatTimestamp(font.file.lastModified()),
                                        fontSize = 11.sp,
                                        color = win11.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .width(LIST_DATE_COL_WIDTH)
                                            .padding(start = 8.dp, end = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontPreviewTab(
    win11: Win11Colors,
    manager: FontSettingsManager,
    current: FontSettingsState
) {
    val previewFamily = remember(current) {
        runCatching { manager.resolveFontFamily(current) }.getOrNull()
    }
    val paper = if (win11.isDark) Color(0xFF2A2A2A) else Color.White
    val ink = if (win11.isDark) Color(0xFFEDEDED) else Color(0xFF1F1F1F)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Win11GroupBox(title = "字体预览", win11 = win11) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(4.dp),
                color = paper,
                border = BorderStroke(1.dp, win11.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "永和九年，岁在癸丑，暮春之初，会于会稽山阴之兰亭。",
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        color = ink,
                        fontFamily = previewFamily ?: FontFamily.Default,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "The quick brown fox jumps over the lazy dog. 0123456789",
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = ink,
                        fontFamily = previewFamily ?: FontFamily.Default,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    HorizontalDivider(color = win11.border)
                    Text(
                        text = "中文：${fontLabel(current.cjkFontId)}    英文：${fontLabel(current.latinFontId)}",
                        fontSize = 11.sp,
                        color = win11.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = "切换字体后此处即时预览；点击“应用”或“确定”后应用到主界面。",
            fontSize = 10.sp,
            color = win11.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun fontLabel(fontId: String): String = when {
    fontId == FontSettingsManager.FONT_SYSTEM -> "系统默认"
    fontId == FontSettingsManager.FONT_SERIF -> "系统衬线"
    fontId == FontSettingsManager.FONT_MONOSPACE -> "系统等宽"
    fontId.startsWith(FontSettingsManager.FILE_PREFIX) -> fontId.removePrefix(FontSettingsManager.FILE_PREFIX)
    else -> fontId
}

@Composable
fun Win11GroupBox(
    title: String,
    win11: Win11Colors,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            content = content
        )
        Text(
            text = title,
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 8.dp, end = 8.dp)
                .background(win11.contentSurfaceAlt)
                .padding(horizontal = 4.dp)
        )
    }
}

@Composable
fun Win11RadioRow(
    label: String,
    selected: Boolean,
    win11: Win11Colors,
    trailing: String? = null,
    enabled: Boolean = true,
    supportingText: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (hovered && enabled) win11.hoverFill else Color.Transparent)
            .hoverable(interaction, enabled = enabled)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            enabled = enabled,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = win11.accent,
                unselectedColor = win11.textSecondary,
                disabledSelectedColor = win11.textSecondary.copy(alpha = 0.4f),
                disabledUnselectedColor = win11.textSecondary.copy(alpha = 0.4f)
            )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = if (enabled) win11.textPrimary else win11.textSecondary.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    fontSize = 10.sp,
                    color = win11.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                fontSize = 10.sp,
                color = win11.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun Win11CheckRow(
    label: String,
    checked: Boolean,
    win11: Win11Colors,
    enabled: Boolean = true,
    supportingText: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (hovered && enabled) win11.hoverFill else Color.Transparent)
            .hoverable(interaction, enabled = enabled)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                onCheckedChange(!checked)
            }
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Win11CheckBox(checked = checked, enabled = enabled, win11 = win11)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = if (enabled) win11.textPrimary else win11.textSecondary.copy(alpha = 0.55f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (supportingText != null) {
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
}

@Composable
fun Win11CheckBox(checked: Boolean, enabled: Boolean, win11: Win11Colors) {
    val boxColor = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.45f)
        checked -> win11.accent
        else -> win11.textSecondary.copy(alpha = 0.8f)
    }
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(
                when {
                    checked && enabled -> win11.accent
                    checked -> win11.textSecondary.copy(alpha = 0.4f)
                    else -> Color.Transparent
                }
            )
            .border(1.dp, boxColor, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = if (win11.isDark) Color(0xFF0A2E4A) else Color.White,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun Win11DialogButton(
    label: String,
    win11: Win11Colors,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false
) {
    val fg = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.45f)
        primary -> if (win11.isDark) Color(0xFF0A2E4A) else Color.White
        danger -> Win11DangerRed
        else -> win11.textPrimary
    }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        !enabled -> win11.contentSurfaceAlt
        primary -> win11.accent
        hovered -> win11.hoverFill
        else -> win11.contentSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        color = bg,
        contentColor = fg,
        border = if (primary) null else BorderStroke(1.dp, win11.border),
        interactionSource = interaction,
        modifier = Modifier.height(32.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
