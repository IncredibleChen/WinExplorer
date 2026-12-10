package com.example.winexplorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.R
import com.example.winexplorer.ResolvedAppOption
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.describeFileType
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class OpenWithDialogState(
    val item: FileItemParcel,
    val apps: List<ResolvedAppOption>,
    val isDefaultPickerMode: Boolean,
    val currentDefaultLabel: String?
)

data class OfficeCreatedDialogState(
    val item: FileItemParcel,
    val parentDir: String,
    val mimeType: String,
    val fallbackUri: Uri?,
    val hint: String
)

@Composable
fun ThisPcDrivesPane(
    volumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig> = emptyList(),
    onOpenVolume: (StorageVolumeParcel) -> Unit,
    onRefreshVolumes: () -> Unit,
    onOpenSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onEditSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onDisconnectSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onOpenMapNetworkDrive: () -> Unit = {},
    modifier: Modifier = Modifier,
    onBlankContextMenu: (Offset) -> Unit = {}
) {
    val win11 = LocalWin11Colors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(win11.contentSurface)
            .blankAreaPointerHandling(
                key = "this_pc",
                onBlankTap = {},
                onBlankContextMenu = onBlankContextMenu
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "设备和驱动器 (${volumes.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenMapNetworkDrive) {
                    Icon(
                        imageVector = AppIcons.AddLink,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("映射网络驱动器", fontSize = 12.sp)
                }
                TextButton(onClick = onRefreshVolumes) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("扫描设备", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 236.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                items = volumes,
                key = { it.path },
                contentType = { "drive_tile" }
            ) { volume ->
                DriveTileCard(
                    volume = volume,
                    onClick = { onOpenVolume(volume) }
                )
            }
            if (smbConnections.isNotEmpty()) {
                item(
                    key = "__network_locations_header__",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "section_header"
                ) {
                    Text(
                        text = "网络位置 (${smbConnections.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = win11.textPrimary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(
                    items = smbConnections,
                    key = { "this_pc_smb_${it.id}" },
                    contentType = { "smb_drive_tile" }
                ) { conn ->
                    SmbDriveTileCard(
                        connection = conn,
                        onOpen = { onOpenSmbConnection(conn) },
                        onEdit = { onEditSmbConnection(conn) },
                        onDisconnect = { onDisconnectSmbConnection(conn) }
                    )
                }
            }
            item(
                key = "__this_pc_blank_tail__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "blank_tail"
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
            }
        }
    }
}

@Composable
private fun DriveTileCard(
    volume: StorageVolumeParcel,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val lowerLabel = volume.label.lowercase().replace(" ", "")
    val iconRes = when {
        volume.isPrimary -> R.drawable.win11_ic_drive_primary
        "usb" in lowerLabel || "u盘" in lowerLabel || "otg" in lowerLabel -> R.drawable.win11_ic_drive_usb
        volume.isRemovable -> R.drawable.win11_ic_drive_removable
        else -> R.drawable.win11_ic_drive_root
    }
    val barColor = if (volume.usedFraction > 0.9f) Win11DangerRed else Color(0xFF26A0DA)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = win11.contentSurfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, win11.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = volume.label,
                modifier = Modifier.size(40.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = volume.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Windows 11 风格蓝色容量进度条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (win11.isDark) Color(0xFF3C3C3C) else Color(0xFFE0E0E0))
                        .border(0.5.dp, win11.border, RoundedCornerShape(2.dp))
                ) {
                    if (volume.totalBytes > 0L) {
                        val barFraction = if (volume.usedBytes <= 0L) {
                            0f
                        } else {
                            volume.usedFraction.coerceIn(0.01f, 1f)
                        }
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barFraction)
                                    .background(barColor)
                            )
                        }
                    }
                }
                Text(
                    text = if (volume.totalBytes > 0L) {
                        "${formatFileSize(volume.availableBytes)} 可用，共 ${formatFileSize(volume.totalBytes)}"
                    } else {
                        volume.path
                    },
                    fontSize = 11.sp,
                    color = win11.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RightInspectorPane(
    mode: RightPaneMode,
    selectedItems: List<FileItemParcel>,
    onClose: () -> Unit,
    onOpenWith: (FileItemParcel) -> Unit,
    onSelectDefaultApp: (FileItemParcel) -> Unit,
    onCopyPath: (String) -> Unit,
    loadPreviewFile: suspend (FileItemParcel) -> Result<File>,
    modifier: Modifier = Modifier
) {
    val win11 = LocalWin11Colors.current
    val target = selectedItems.singleOrNull()

    Column(
        modifier = modifier
            .background(win11.contentSurfaceAlt)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (mode == RightPaneMode.PREVIEW) "预览窗格" else "详细信息窗格",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textPrimary
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "关闭窗格",
                    tint = win11.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        HorizontalDivider(
            color = win11.border,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        when {
            selectedItems.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("选择一个项目以查看详情", fontSize = 12.sp, color = win11.textSecondary)
                }
            }

            selectedItems.size > 1 -> {
                val totalSize = selectedItems.filter { !it.isDirectory }.sumOf { it.size }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "已选择 ${selectedItems.size} 个项目",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = win11.textPrimary
                    )
                    Text(
                        text = "总文件大小：${formatFileSize(totalSize)}",
                        fontSize = 12.sp,
                        color = win11.textSecondary
                    )
                }
            }

            target != null && mode == RightPaneMode.DETAILS -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Win11FileIcon(
                            item = target,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                    Text(
                        text = target.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = win11.textPrimary
                    )
                    HorizontalDivider(color = win11.border)
                    InspectorRow("类型", describeFileType(target))
                    if (!target.isDirectory) {
                        InspectorRow("大小", "${formatFileSize(target.size)} (${target.size} 字节)")
                    }
                    InspectorRow("修改日期", formatTimestamp(target.lastModified))
                    InspectorRow("隐藏", if (target.isHidden) "是" else "否")
                    InspectorRow(
                        label = "路径",
                        value = target.path,
                        onCopy = { onCopyPath(target.path) }
                    )

                    if (!target.isDirectory) {
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onOpenWith(target) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(AppIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("打开方式...", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onSelectDefaultApp(target) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(AppIcons.AppSettingsAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("默认打开方式", fontSize = 12.sp)
                        }
                    }
                }
            }

            target != null && mode == RightPaneMode.PREVIEW -> {
                LivePreviewBody(
                    item = target,
                    loadPreviewFile = loadPreviewFile,
                    onOpenWith = { onOpenWith(target) }
                )
            }
        }
    }
}

@Composable
private fun LivePreviewBody(
    item: FileItemParcel,
    loadPreviewFile: suspend (FileItemParcel) -> Result<File>,
    onOpenWith: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val isImage = item.extension in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    val isText = item.extension in setOf("txt", "log", "md", "json", "xml", "yaml", "yml", "ini", "cfg", "conf", "kt", "java", "py", "js", "html", "css")

    var loading by remember(item.path) { mutableStateOf(false) }
    var previewBitmap by remember(item.path) { mutableStateOf<Bitmap?>(null) }
    var previewText by remember(item.path) { mutableStateOf<String?>(null) }
    var previewError by remember(item.path) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.path) {
        previewBitmap = null
        previewText = null
        previewError = null
        if (item.isDirectory || (!isImage && !isText)) return@LaunchedEffect

        loading = true
        val res = loadPreviewFile(item)
        res.onSuccess { file ->
            withContext(Dispatchers.IO) {
                if (isImage) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val maxDim = maxOf(opts.outWidth, opts.outHeight)
                    val sample = if (maxDim > 1024) maxDim / 1024 else 1
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                    previewBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                    if (previewBitmap == null) previewError = "图像解码失败"
                } else {
                    val bytes = file.inputStream().use { input ->
                        val buf = ByteArray(16 * 1024)
                        val n = input.read(buf)
                        if (n > 0) buf.copyOf(n) else ByteArray(0)
                    }
                    previewText = String(bytes, Charsets.UTF_8)
                }
            }
        }.onFailure { err ->
            previewError = err.message ?: "无法加载预览"
        }
        loading = false
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = item.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(win11.contentSurface)
                .border(1.dp, win11.border, RoundedCornerShape(6.dp))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                item.isDirectory -> {
                    Text("文件夹不支持内容预览", fontSize = 12.sp, color = win11.textSecondary)
                }
                loading -> {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                previewBitmap != null -> {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                previewText != null -> {
                    Text(
                        text = previewText!!,
                        fontSize = 11.sp,
                        color = win11.textPrimary,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    )
                }
                previewError != null -> {
                    Text(previewError!!, fontSize = 12.sp, color = Win11DangerRed)
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Win11FileIcon(item = item, modifier = Modifier.size(44.dp))
                        Text("此文件类型暂无内联预览", fontSize = 12.sp, color = win11.textSecondary)
                    }
                }
            }
        }

        if (!item.isDirectory) {
            Button(
                onClick = onOpenWith,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text("使用外部应用打开...", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun InspectorRow(
    label: String,
    value: String,
    onCopy: (() -> Unit)? = null
) {
    val win11 = LocalWin11Colors.current
    var copied by remember(value) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 11.sp, color = win11.textSecondary)
            if (onCopy != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable {
                            onCopy()
                            copied = true
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else AppIcons.ContentCopy,
                        contentDescription = "复制$label",
                        tint = if (copied) Win11SuccessGreen else win11.accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (copied) "已复制" else "复制",
                        fontSize = 11.sp,
                        color = if (copied) Win11SuccessGreen else win11.accent
                    )
                }
            }
        }
        SelectionContainer {
            Text(value, fontSize = 12.sp, color = win11.textPrimary)
        }
    }
}

@Composable
fun OpenWithDialog(
    state: OpenWithDialogState,
    onDismiss: () -> Unit,
    onLaunchOnce: (ResolvedAppOption) -> Unit,
    onLaunchAlways: (ResolvedAppOption) -> Unit,
    onClearDefault: () -> Unit,
    onFallbackSystemChooser: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    var selectedApp by remember(state) {
        mutableStateOf(state.apps.firstOrNull { it.isDefault } ?: state.apps.firstOrNull())
    }
    val extLabel = state.item.extension.ifEmpty { "此类型" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (state.isDefaultPickerMode) "选择默认打开方式" else "你要如何打开这个文件？",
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
                            .clip(RoundedCornerShape(6.dp))
                            .background(win11.selectionFill.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "当前默认: ${state.currentDefaultLabel}",
                            fontSize = 12.sp,
                            color = win11.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearDefault,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("清除默认", fontSize = 11.sp, color = Win11DangerRed)
                        }
                    }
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
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) win11.selectionFill else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (isSelected) win11.selectionBorder else Color.Transparent,
                                        RoundedCornerShape(6.dp)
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
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.apps.isEmpty()) {
                    Button(onClick = onFallbackSystemChooser) {
                        Text("系统选择器")
                    }
                } else {
                    val chosen = selectedApp
                    if (!state.isDefaultPickerMode) {
                        OutlinedButton(
                            onClick = { if (chosen != null) onLaunchOnce(chosen) },
                            enabled = chosen != null
                        ) {
                            Text("仅一次")
                        }
                    }
                    Button(
                        onClick = { if (chosen != null) onLaunchAlways(chosen) },
                        enabled = chosen != null
                    ) {
                        Text(if (state.isDefaultPickerMode) "设为 .$extLabel 默认" else "始终")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 260.dp)
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = value.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed)
                    }
                },
                enabled = value.trim().isNotEmpty()
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    selectedItems: List<FileItemParcel>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val count = selectedItems.size
    val targetDesc = if (count == 1) {
        "“${selectedItems.first().name}”"
    } else {
        "选中的 $count 个项目"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认删除") },
        text = { Text("确定要永久删除 $targetDesc 吗？此操作直接作用于文件系统，无法撤销。") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Win11DangerRed)
            ) {
                Text("删除", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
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
    val parentLocation = item.path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
    var copiedPath by remember(item.path) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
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
                PropertyRow("隐藏属性", if (item.isHidden) "隐藏" else "常规")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    onCopyPath(item.path)
                    copiedPath = true
                }
            ) {
                Icon(
                    imageVector = if (copiedPath) Icons.Default.Check else AppIcons.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (copiedPath) "已复制地址" else "复制地址")
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("确定")
            }
        }
    )
}

@Composable
private fun PropertyRow(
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
                    .clip(RoundedCornerShape(6.dp))
                    .background(win11.contentSurfaceAlt)
                    .border(1.dp, win11.border, RoundedCornerShape(6.dp))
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
    val win11 = LocalWin11Colors.current
    var copiedFile by remember(state.item.path) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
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
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onCopyPath(state.item.path)
                        copiedFile = true
                    }
                ) {
                    Icon(
                        imageVector = if (copiedFile) Icons.Default.Check else AppIcons.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (copiedFile) "已复制" else "复制地址")
                }
                if (state.fallbackUri != null) {
                    Button(onClick = onOpenWithWps) {
                        Text("打开文档")
                    }
                }
            }
        }
    )
}

internal fun resolveWin11FileIconRes(item: FileItemParcel): Int {
    if (item.isDirectory) {
        val lowerName = item.name.lowercase()
        val lowerPath = item.path.lowercase()
        return when {
            lowerPath.endsWith("/android/data") || lowerPath.endsWith("/android/obb") || lowerName == "android" ->
                R.drawable.win11_ic_folder_android
            lowerName == "download" || lowerName == "downloads" ->
                R.drawable.win11_ic_folder_downloads
            lowerName == "documents" ->
                R.drawable.win11_ic_folder_documents
            lowerName == "pictures" || lowerName == "dcim" ->
                R.drawable.win11_ic_folder_pictures
            else -> R.drawable.win11_ic_folder
        }
    }
    return when (item.extension) {
        "apk" -> R.drawable.win11_ic_file_apk
        "doc", "docx", "docm", "dot", "dotx", "rtf" -> R.drawable.win11_ic_file_word
        "xls", "xlsx", "xlsm", "xlt", "xltx", "csv" -> R.drawable.win11_ic_file_excel
        "ppt", "pptx", "pptm", "pps", "ppsx", "potx" -> R.drawable.win11_ic_file_ppt
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> R.drawable.win11_ic_file_image
        "mp4", "mkv", "mov", "avi", "webm" -> R.drawable.win11_ic_file_video
        "mp3", "flac", "wav", "ogg", "m4a", "aac" -> R.drawable.win11_ic_file_audio
        "zip", "rar", "7z", "tar", "gz", "xz" -> R.drawable.win11_ic_file_zip
        "pdf" -> R.drawable.win11_ic_file_pdf
        "txt", "log", "md", "json", "xml", "yaml", "yml", "ini", "cfg", "conf", "kt", "java", "py", "js", "html", "css" ->
            R.drawable.win11_ic_file_text
        else -> R.drawable.win11_ic_file_generic
    }
}

@Composable
internal fun Win11FileIcon(
    item: FileItemParcel,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    Image(
        painter = painterResource(resolveWin11FileIconRes(item)),
        contentDescription = null,
        modifier = modifier.alpha(alpha)
    )
}
