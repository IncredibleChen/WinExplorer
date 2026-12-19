package com.example.winexplorer.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.winexplorer.ArchiveFormat
import com.example.winexplorer.DefaultAppPickerLogic
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.OfficeCreatedDialogState
import com.example.winexplorer.OpenWithDialogState
import com.example.winexplorer.ResolvedAppOption
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.describeFileType
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11SuccessGreen

@Composable
fun OpenWithDialog(
    state: OpenWithDialogState,
    onDismiss: () -> Unit,
    onLaunchOnce: (ResolvedAppOption) -> Unit,
    onLaunchAlways: (ResolvedAppOption) -> Unit,
    onClearDefault: () -> Unit,
    onFallbackSystemChooser: () -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    var selectedApp by remember(state) {
        mutableStateOf(state.apps.firstOrNull { it.isDefault } ?: state.apps.firstOrNull())
    }
    // 未设置过默认打开方式时，默认勾选「设为默认打开方式」；从「打开方式…」菜单进入且已有默认时不勾选
    var rememberAsDefault by remember(state) {
        mutableStateOf(DefaultAppPickerLogic.shouldPreselectDefault(state.isDefaultPickerMode, state.currentDefaultLabel))
    }
    val toggleDefaultInteraction = remember { MutableInteractionSource() }
    val extLabel = state.item.extension.ifEmpty { "此类型" }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (state.isDefaultPickerMode) "选择默认打开方式" else "打开方式",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = state.item.name,
                    fontSize = 12.sp,
                    color = win11.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.currentDefaultLabel != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(win11.selectionFill.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "当前默认: ${state.currentDefaultLabel}",
                            fontSize = 12.sp,
                            color = win11.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11DialogButton(
                            label = "清除默认",
                            win11 = win11,
                            danger = true,
                            onClick = onClearDefault
                        )
                    }
                } else if (!state.isDefaultPickerMode) {
                    Text(
                        text = "尚未设置 .$extLabel 文件的默认打开方式",
                        fontSize = 12.sp,
                        color = win11.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.apps.isEmpty()) {
                    Text(
                        text = "未直接枚举到特定应用，可尝试调起系统原生选择器。",
                        fontSize = 13.sp,
                        color = win11.textSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = state.apps,
                            key = { "${it.packageName}/${it.activityName}" },
                            contentType = { "app_option" }
                        ) { app ->
                            val isSelected = selectedApp == app
                            val appBitmap = remember(app.packageName, app.activityName) {
                                app.icon?.toBitmap(72, 72)?.asImageBitmap()
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isSelected) win11.selectionFill else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (isSelected) win11.selectionBorder else Color.Transparent,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { selectedApp = app }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (appBitmap != null) {
                                    Image(
                                        bitmap = appBitmap,
                                        contentDescription = app.label,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Icon(
                                        AppIcons.Android,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = win11.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        fontSize = 11.sp,
                                        color = win11.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.isDefault) {
                                    Text(
                                        text = "默认",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = win11.accent
                                    )
                                }
                            }
                        }
                    }
                }

                // 默认打开方式选择：勾选后本次打开同时写入默认设置，下次打开该类型文件直接使用
                if (state.apps.isNotEmpty() && !state.isDefaultPickerMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(
                                interactionSource = toggleDefaultInteraction,
                                indication = null
                            ) { rememberAsDefault = !rememberAsDefault }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Win11ItemCheckbox(
                            checked = rememberAsDefault,
                            onCheckedChange = { rememberAsDefault = it },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "始终使用所选应用打开 .$extLabel 文件（设为默认打开方式）",
                            fontSize = 12.sp,
                            color = win11.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.apps.isEmpty()) {
                    Win11DialogButton(
                        label = "系统选择器",
                        win11 = win11,
                        primary = true,
                        onClick = {
                            onFallbackSystemChooser()
                            dismissAnimated()
                        }
                    )
                } else {
                    val chosen = selectedApp
                    if (state.isDefaultPickerMode) {
                        Win11DialogButton(
                            label = "设为 .$extLabel 默认",
                            win11 = win11,
                            primary = true,
                            enabled = chosen != null,
                            onClick = {
                                if (chosen != null) {
                                    onLaunchAlways(chosen)
                                    dismissAnimated()
                                }
                            }
                        )
                    } else {
                        Win11DialogButton(
                            label = if (rememberAsDefault) "设为默认并打开" else "仅打开",
                            win11 = win11,
                            primary = true,
                            enabled = chosen != null,
                            onClick = {
                                if (chosen != null) {
                                    if (rememberAsDefault) {
                                        onLaunchAlways(chosen)
                                    } else {
                                        onLaunchOnce(chosen)
                                    }
                                    dismissAnimated()
                                }
                            }
                        )
                    }
                }
            }
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = win11,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
fun CompressArchiveDialog(
    selectedCount: Int,
    initialBaseName: String,
    onDismiss: () -> Unit,
    onConfirm: (archiveName: String, format: ArchiveFormat) -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var name by remember {
        mutableStateOf("${initialBaseName.ifBlank { "压缩文件" }}.${ArchiveFormat.ZIP.extension}")
    }

    fun applyFormat(newFormat: ArchiveFormat) {
        val current = name.trim()
        val knownExts = ArchiveFormat.entries.map { ".${it.extension}" }
        val matched = knownExts.firstOrNull { current.lowercase().endsWith(it) }
        val base = if (matched != null) current.dropLast(matched.length) else current
        name = "${base.ifBlank { "压缩文件" }}.${newFormat.extension}"
        format = newFormat
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text("压缩为压缩包") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "将选中的 $selectedCount 个项目压缩到当前目录。",
                    fontSize = 13.sp,
                    color = win11.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArchiveFormat.createOptions.forEach { option ->
                        Win11ChoiceChip(
                            label = option.label,
                            selected = format == option,
                            win11 = win11,
                            onClick = { applyFormat(option) }
                        )
                    }
                }
                Win11TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "压缩包文件名",
                    win11 = win11,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(min = 260.dp)
                )
                Text(
                    text = "RAR 为专有格式，仅支持解压，不支持创建。",
                    fontSize = 11.sp,
                    color = win11.textSecondary
                )
            }
        },
        confirmButton = {
            Win11DialogButton(
                label = "压缩",
                win11 = win11,
                primary = true,
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        val suffix = ".${format.extension}"
                        val finalName = if (trimmed.lowercase().endsWith(suffix)) trimmed else trimmed + suffix
                        onConfirm(finalName, format)
                        dismissAnimated()
                    }
                }
            )
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = win11,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    message: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        fontSize = 13.sp,
                        color = LocalWin11Colors.current.textSecondary
                    )
                }
                Win11TextField(
                    value = value,
                    onValueChange = { value = it },
                    label = label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(min = 260.dp)
                )
            }
        },
        confirmButton = {
            Win11DialogButton(
                label = confirmText,
                win11 = LocalWin11Colors.current,
                primary = true,
                enabled = value.trim().isNotEmpty(),
                onClick = {
                    val trimmed = value.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed)
                        dismissAnimated()
                    }
                }
            )
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = LocalWin11Colors.current,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    selectedItems: List<FileItemParcel>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val count = selectedItems.size
    val targetDesc = if (count == 1) {
        "“${selectedItems.first().name}”"
    } else {
        "选中的 $count 个项目"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text("确认删除") },
        text = { Text("确定要永久删除 $targetDesc 吗？此操作直接作用于文件系统，无法撤销。") },
        confirmButton = {
            Win11DialogButton(
                label = "删除",
                win11 = LocalWin11Colors.current,
                primary = true,
                danger = true,
                onClick = {
                    onConfirm()
                    dismissAnimated()
                }
            )
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = LocalWin11Colors.current,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
fun EjectVolumeConfirmDialog(
    volume: StorageVolumeParcel,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text("弹出外置存储") },
        text = {
            Text(
                "确定要弹出“${volume.label}”吗？\n\n" +
                    "弹出将通过 Shizuku 特权服务安全卸载该存储卷。请确保没有正在进行的文件写入或传输，弹出成功后即可拔出设备。"
            )
        },
        confirmButton = {
            Win11DialogButton(
                label = "弹出",
                win11 = LocalWin11Colors.current,
                primary = true,
                onClick = {
                    onConfirm()
                    dismissAnimated()
                }
            )
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = LocalWin11Colors.current,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
fun PropertiesDialog(
    item: FileItemParcel,
    onDismiss: () -> Unit,
    onCopyPath: (String) -> Unit,
    folderSummary: String? = null
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val parentLocation = item.path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
    var copiedPath by remember(item.path) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text("属性 - ${item.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PropertyRow("名称", item.name)
                PropertyRow("类型", describeFileType(item))
                PropertyRow(
                    label = "路径",
                    value = item.path,
                    onCopy = {
                        onCopyPath(item.path)
                        copiedPath = true
                    },
                    copied = copiedPath
                )
                if (!item.isDirectory) {
                    PropertyRow(
                        label = "所在目录",
                        value = parentLocation,
                        onCopy = { onCopyPath(parentLocation) }
                    )
                    PropertyRow("大小", "${formatFileSize(item.size)} (${item.size} 字节)")
                } else if (!folderSummary.isNullOrBlank()) {
                    PropertyRow("包含", folderSummary)
                }
                PropertyRow("修改日期", formatTimestamp(item.lastModified))
                if (item.createdDate > 0L) {
                    PropertyRow("创建日期", formatTimestamp(item.createdDate))
                }
                if (item.author.isNotBlank()) {
                    PropertyRow("作者", item.author)
                }
                PropertyRow("隐藏属性", if (item.isHidden) "隐藏" else "常规")
            }
        },
        dismissButton = {
            Win11DialogButton(
                label = if (copiedPath) "已复制地址" else "复制地址",
                win11 = LocalWin11Colors.current,
                leadingIcon = {
                    Icon(
                        imageVector = if (copiedPath) Icons.Default.Check else AppIcons.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    onCopyPath(item.path)
                    copiedPath = true
                }
            )
        },
        confirmButton = {
            Win11DialogButton(
                label = "确定",
                win11 = LocalWin11Colors.current,
                primary = true,
                onClick = dismissAnimated
            )
        }
    )
}

@Composable
internal fun PropertyRow(
    label: String,
    value: String,
    onCopy: (() -> Unit)? = null,
    copied: Boolean = false
) {
    val win11 = LocalWin11Colors.current
    var localCopied by remember(value) { mutableStateOf(false) }
    val isCopied = copied || localCopied

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.textSecondary,
            modifier = Modifier
                .width(68.dp)
                .padding(top = if (onCopy != null) 4.dp else 0.dp)
        )
        if (onCopy != null) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(win11.contentSurfaceAlt)
                    .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SelectionContainer {
                        Text(
                            text = value,
                            fontSize = 12.sp,
                            color = win11.textPrimary
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable {
                            onCopy()
                            localCopied = true
                        }
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Default.Check else AppIcons.ContentCopy,
                        contentDescription = "复制$label",
                        tint = if (isCopied) Win11SuccessGreen else win11.accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isCopied) "已复制" else "复制",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isCopied) Win11SuccessGreen else win11.accent
                    )
                }
            }
        } else {
            Box(modifier = Modifier.weight(1f)) {
                SelectionContainer {
                    Text(
                        text = value,
                        fontSize = 12.sp,
                        color = win11.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun OfficeCreatedPathDialog(
    state: OfficeCreatedDialogState,
    onDismiss: () -> Unit,
    onCopyPath: (String) -> Unit,
    onOpenWithWps: () -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    var copiedFile by remember(state.item.path) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = { Text("已就地创建 ${state.item.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.hint,
                    fontSize = 12.sp,
                    color = win11.textSecondary
                )
                PropertyRow(
                    label = "文件地址",
                    value = state.item.path,
                    onCopy = {
                        onCopyPath(state.item.path)
                        copiedFile = true
                    },
                    copied = copiedFile
                )
                PropertyRow(
                    label = "所在目录",
                    value = state.parentDir,
                    onCopy = { onCopyPath(state.parentDir) }
                )
            }
        },
        dismissButton = {
            Win11DialogButton(
                label = "关闭",
                win11 = win11,
                onClick = dismissAnimated
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Win11DialogButton(
                    label = if (copiedFile) "已复制" else "复制地址",
                    win11 = win11,
                    leadingIcon = {
                        Icon(
                            imageVector = if (copiedFile) Icons.Default.Check else AppIcons.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    onClick = {
                        onCopyPath(state.item.path)
                        copiedFile = true
                    }
                )
                if (state.fallbackUri != null) {
                    Win11DialogButton(
                        label = "打开文档",
                        win11 = win11,
                        primary = true,
                        onClick = {
                            onOpenWithWps()
                            dismissAnimated()
                        }
                    )
                }
            }
        }
    )
}
