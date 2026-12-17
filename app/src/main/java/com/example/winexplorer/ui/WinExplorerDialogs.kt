package com.example.winexplorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.example.winexplorer.ArchiveFormat
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.FontSettingsManager
import com.example.winexplorer.FontSettingsState
import com.example.winexplorer.OfficePreviewParser
import com.example.winexplorer.PdfPreviewRenderer
import com.example.winexplorer.R
import com.example.winexplorer.ResolvedAppOption
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.describeFileType
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    onEjectVolume: (StorageVolumeParcel) -> Unit = {},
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
                    onClick = { onOpenVolume(volume) },
                    onEject = if (!volume.isPrimary && volume.isRemovable) {
                        { onEjectVolume(volume) }
                    } else {
                        null
                    }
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
    onClick: () -> Unit,
    onEject: (() -> Unit)? = null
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
            if (onEject != null) {
                TextButton(
                    onClick = onEject,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "弹出",
                        fontSize = 12.sp,
                        color = win11.accent
                    )
                }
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
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onCollapse != null) {
                    IconButton(onClick = onCollapse, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = "收起窗格",
                            tint = win11.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭窗格",
                        tint = win11.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
                    if (target.createdDate > 0L) {
                        InspectorRow("创建日期", formatTimestamp(target.createdDate))
                    }
                    if (target.author.isNotBlank()) {
                        InspectorRow("作者", target.author)
                    }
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
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Icon(AppIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("打开方式...", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onSelectDefaultApp(target) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(4.dp)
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

private val PREVIEW_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val PREVIEW_VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "webm", "m4v", "3gp")
private val PREVIEW_TEXT_EXTS = setOf(
    "txt", "log", "md", "json", "xml", "yaml", "yml", "ini", "cfg", "conf",
    "kt", "java", "py", "js", "html", "css"
)
private val PREVIEW_LEGACY_OFFICE_EXTS = setOf("doc", "xls", "ppt")

@Composable
private fun LivePreviewBody(
    item: FileItemParcel,
    loadPreviewFile: suspend (FileItemParcel) -> Result<File>,
    onOpenWith: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val ext = item.extension
    val isImage = ext in PREVIEW_IMAGE_EXTS
    val isVideo = ext in PREVIEW_VIDEO_EXTS
    val isText = ext in PREVIEW_TEXT_EXTS
    val isDocx = ext == "docx"
    val isXlsx = ext == "xlsx"
    val isPptx = ext == "pptx"
    val isPdf = ext == "pdf"
    val isLegacyOffice = ext in PREVIEW_LEGACY_OFFICE_EXTS
    val isSupported = isImage || isVideo || isText || isDocx || isXlsx || isPptx || isPdf

    var loading by remember(item.path) { mutableStateOf(false) }
    var previewBitmap by remember(item.path) { mutableStateOf<Bitmap?>(null) }
    var previewText by remember(item.path) { mutableStateOf<String?>(null) }
    var videoFile by remember(item.path) { mutableStateOf<File?>(null) }
    var videoError by remember(item.path) { mutableStateOf<String?>(null) }
    var wordPreview by remember(item.path) { mutableStateOf<OfficePreviewParser.DocPreview?>(null) }
    var pptPreview by remember(item.path) { mutableStateOf<OfficePreviewParser.PptPreview?>(null) }
    var sheetPreview by remember(item.path) { mutableStateOf<OfficePreviewParser.SheetPreview?>(null) }
    var previewError by remember(item.path) { mutableStateOf<String?>(null) }
    var pdfRenderer by remember(item.path) { mutableStateOf<PdfPreviewRenderer?>(null) }
    var pdfPageIndex by remember(item.path) { mutableStateOf(0) }
    var pdfBitmap by remember(item.path) { mutableStateOf<Bitmap?>(null) }
    var pdfRendering by remember(item.path) { mutableStateOf(false) }
    val renderScope = rememberCoroutineScope()

    DisposableEffect(item.path) {
        onDispose {
            try {
                pdfRenderer?.close()
            } catch (_: Exception) {
            }
            pdfRenderer = null
        }
    }

    LaunchedEffect(item.path) {
        try {
            pdfRenderer?.close()
        } catch (_: Exception) {
        }
        pdfRenderer = null
        pdfPageIndex = 0
        pdfBitmap = null
        pdfRendering = false
        previewBitmap = null
        previewText = null
        videoFile = null
        videoError = null
        wordPreview = null
        pptPreview = null
        sheetPreview = null
        previewError = null
        if (item.isDirectory || !isSupported) return@LaunchedEffect

        loading = true
        val res = loadPreviewFile(item)
        res.onSuccess { file ->
            withContext(Dispatchers.IO) {
                try {
                    when {
                        isImage -> {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.absolutePath, opts)
                            val maxDim = maxOf(opts.outWidth, opts.outHeight)
                            val sample = if (maxDim > 1024) maxDim / 1024 else 1
                            val decodeOpts = BitmapFactory.Options().apply {
                                inSampleSize = sample.coerceAtLeast(1)
                            }
                            previewBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                            if (previewBitmap == null) previewError = "图像解码失败"
                        }

                        isVideo -> videoFile = file

                        isText -> {
                            val bytes = file.inputStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                val n = input.read(buf)
                                if (n > 0) buf.copyOf(n) else ByteArray(0)
                            }
                            previewText = String(bytes, Charsets.UTF_8)
                        }

                        isDocx -> wordPreview = OfficePreviewParser.parseDocx(file)
                        isXlsx -> sheetPreview = OfficePreviewParser.parseXlsx(file)
                        isPptx -> pptPreview = OfficePreviewParser.parsePptx(file)

                        isPdf -> {
                            try {
                                val renderer = PdfPreviewRenderer.open(file)
                                pdfRenderer = renderer
                                val first = renderer.renderPage(0, 900)
                                pdfBitmap = first
                                pdfPageIndex = 0
                                if (first == null) previewError = "PDF 页面渲染失败"
                            } catch (e: SecurityException) {
                                previewError = "PDF 已加密或受权限保护，暂不支持预览"
                            } catch (e: Exception) {
                                previewError = "无法解析 PDF：${e.message ?: "文件损坏或格式不支持"}"
                            }
                        }
                    }
                } catch (e: Exception) {
                    previewError = e.message ?: "预览解析失败"
                }
            }
        }.onFailure { err ->
            previewError = err.message ?: "无法加载预览"
        }
        loading = false
    }

    val goToPdfPage: (Int) -> Unit = { target ->
        val renderer = pdfRenderer
        if (renderer != null && !pdfRendering) {
            val clamped = target.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            if (clamped != pdfPageIndex) {
                pdfRendering = true
                renderScope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        runCatching { renderer.renderPage(clamped, 900) }.getOrNull()
                    }
                    if (bmp != null) {
                        pdfBitmap = bmp
                        pdfPageIndex = clamped
                    } else {
                        previewError = "PDF 页面渲染失败"
                    }
                    pdfRendering = false
                }
            }
        }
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
                .clip(RoundedCornerShape(8.dp))
                .background(win11.contentSurface)
                .border(1.dp, win11.border, RoundedCornerShape(8.dp))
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
                previewError != null -> {
                    Text(previewError!!, fontSize = 12.sp, color = Win11DangerRed)
                }
                videoError != null -> {
                    Text(videoError!!, fontSize = 12.sp, color = Win11DangerRed)
                }
                previewBitmap != null -> {
                    ZoomableBitmap(
                        bitmap = previewBitmap!!,
                        contentDescription = item.name,
                        resetKey = item.path,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                videoFile != null -> {
                    VideoPreview(
                        file = videoFile!!,
                        onError = { videoError = "无法播放此视频（编码格式可能不受支持）" },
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
                pdfRenderer != null -> {
                    val renderer = pdfRenderer!!
                    PdfPreviewBody(
                        pageIndex = pdfPageIndex,
                        pageCount = renderer.pageCount,
                        bitmap = pdfBitmap,
                        rendering = pdfRendering,
                        onPrev = { goToPdfPage(pdfPageIndex - 1) },
                        onNext = { goToPdfPage(pdfPageIndex + 1) },
                        win11 = win11
                    )
                }
                wordPreview != null -> WordPreviewBody(wordPreview!!, win11)
                pptPreview != null -> PptPreviewBody(pptPreview!!, win11)
                sheetPreview != null -> XlsxPreviewBody(sheetPreview!!, win11)
                isLegacyOffice -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Win11FileIcon(item = item, modifier = Modifier.size(44.dp))
                        Text(
                            "旧版 Office 格式（.doc/.xls/.ppt）暂不支持内联预览，请使用外部应用打开",
                            fontSize = 12.sp,
                            color = win11.textSecondary
                        )
                    }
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
                shape = RoundedCornerShape(4.dp)
            ) {
                Text("使用外部应用打开...", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun WordPreviewBody(
    preview: OfficePreviewParser.DocPreview,
    win11: Win11Colors
) {
    if (preview.paragraphs.isEmpty()) {
        Text("未找到可预览的文字内容", fontSize = 12.sp, color = win11.textSecondary)
        return
    }
    val paper = if (win11.isDark) Color(0xFF2A2A2A) else Color.White
    val ink = if (win11.isDark) Color(0xFFEDEDED) else Color(0xFF1F1F1F)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 模拟 Word 纸张页面的视觉预览卡片
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = paper,
            border = BorderStroke(1.dp, win11.border),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                preview.paragraphs.forEach { para ->
                    val text = para.text
                    when {
                        text.isBlank() -> Spacer(Modifier.height(4.dp))
                        para.headingLevel == 1 -> Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, color = ink)
                        para.headingLevel == 2 -> Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, color = ink)
                        para.headingLevel >= 3 -> Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, color = ink)
                        para.bold -> Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp, color = ink)
                        else -> Text(text, fontSize = 12.sp, lineHeight = 19.sp, color = ink)
                    }
                }
            }
        }
        if (preview.truncated) {
            Text("—— 内容较长，仅显示前部分 ——", fontSize = 10.sp, color = win11.textSecondary)
        }
    }
}

@Composable
private fun PptPreviewBody(
    preview: OfficePreviewParser.PptPreview,
    win11: Win11Colors
) {
    val slideBg = if (win11.isDark) Color(0xFF2A2A2A) else Color.White
    val ink = if (win11.isDark) Color(0xFFEDEDED) else Color(0xFF1F1F1F)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        preview.slides.forEach { slide ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = slide.title,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textSecondary
                )
                // 每页幻灯片渲染为独立卡片（首个文本块作为标题）
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(4.dp),
                    color = slideBg,
                    border = BorderStroke(1.dp, win11.border),
                    shadowElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (slide.lines.isEmpty()) {
                            Text("（本页无文字内容）", fontSize = 11.sp, color = win11.textSecondary)
                        } else {
                            Text(
                                text = slide.lines.first(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 19.sp,
                                color = ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            slide.lines.drop(1).take(5).forEach { line ->
                                Text(
                                    text = "• $line",
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp,
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (slide.lines.size > 6) {
                                Text("… 本页共 ${slide.lines.size} 行文字", fontSize = 9.sp, color = win11.textSecondary)
                            }
                        }
                    }
                }
            }
        }
        if (preview.truncated) {
            Text("—— 幻灯片较多，仅显示前部分 ——", fontSize = 10.sp, color = win11.textSecondary)
        }
    }
}

@Composable
private fun XlsxPreviewBody(
    preview: OfficePreviewParser.SheetPreview,
    win11: Win11Colors
) {
    if (preview.rows.isEmpty()) {
        Text("工作表为空", fontSize = 12.sp, color = win11.textSecondary)
        return
    }
    val colCount = preview.rows.maxOfOrNull { it.size } ?: 0
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = preview.sheetName,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.accent
        )
        // 真实表格网格：列标 A/B/C + 行号 + 带边框单元格
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row {
                    SheetGridCell(text = "", width = 30.dp, header = true, win11 = win11)
                    for (c in 0 until colCount) {
                        SheetGridCell(text = columnLetter(c), width = 86.dp, header = true, win11 = win11)
                    }
                }
                preview.rows.forEachIndexed { r, row ->
                    Row {
                        SheetGridCell(text = (r + 1).toString(), width = 30.dp, header = true, win11 = win11)
                        for (c in 0 until colCount) {
                            SheetGridCell(
                                text = row.getOrNull(c).orEmpty(),
                                width = 86.dp,
                                header = false,
                                win11 = win11
                            )
                        }
                    }
                }
            }
        }
        if (preview.truncated) {
            Text("—— 工作表较大，仅显示前部分 ——", fontSize = 10.sp, color = win11.textSecondary)
        }
    }
}

@Composable
private fun SheetGridCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    header: Boolean,
    win11: Win11Colors
) {
    val bg = if (header) win11.contentSurfaceAlt else win11.contentSurface
    Box(
        modifier = Modifier
            .width(width)
            .height(26.dp)
            .background(bg)
            .border(0.5.dp, win11.border, RectangleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            color = if (header) win11.textSecondary else win11.textPrimary,
            fontWeight = if (header) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun columnLetter(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
        sb.insert(0, ('A' + (n % 26)))
        n = n / 26 - 1
    }
    return sb.toString()
}

@Composable
private fun VideoPreview(
    file: File,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnError by rememberUpdatedState(onError)
    var videoView by remember(file.absolutePath) { mutableStateOf<VideoView?>(null) }

    DisposableEffect(file.absolutePath) {
        onDispose {
            try {
                videoView?.stopPlayback()
            } catch (_: Exception) {
            }
            videoView = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            VideoView(ctx).apply {
                setMediaController(MediaController(ctx))
                setVideoPath(file.absolutePath)
                setOnPreparedListener { mp ->
                    mp.isLooping = false
                    start()
                }
                setOnErrorListener { _, _, _ ->
                    currentOnError()
                    true
                }
                videoView = this
            }
        }
    )
}

@Composable
private fun PdfPreviewBody(
    pageIndex: Int,
    pageCount: Int,
    bitmap: Bitmap?,
    rendering: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    win11: Win11Colors
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onPrev, enabled = pageIndex > 0 && !rendering) {
                Text("‹ 上一页", fontSize = 11.sp)
            }
            Text(
                text = if (rendering) "渲染中… ${pageIndex + 1} / $pageCount" else "第 ${pageIndex + 1} / $pageCount 页",
                fontSize = 11.sp,
                color = win11.textSecondary
            )
            TextButton(onClick = onNext, enabled = pageIndex < pageCount - 1 && !rendering) {
                Text("下一页 ›", fontSize = 11.sp)
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "PDF 第 ${pageIndex + 1} 页",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("正在渲染 PDF 页面…", fontSize = 11.sp, color = win11.textSecondary)
                }
            }
        }
    }
}

/**
 * 类似电脑图片查看器的图片预览：双指缩放（1x~4x）+ 拖动平移。
 */
@Composable
private fun ZoomableBitmap(
    bitmap: Bitmap,
    contentDescription: String,
    resetKey: Any,
    modifier: Modifier = Modifier
) {
    var scale by remember(resetKey) { mutableStateOf(1f) }
    var offset by remember(resetKey) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(resetKey) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = newScale
                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth()
            )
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
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    var selectedApp by remember(state) {
        mutableStateOf(state.apps.firstOrNull { it.isDefault } ?: state.apps.firstOrNull())
    }
    val extLabel = state.item.extension.ifEmpty { "此类型" }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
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
                            modifier = Modifier.weight(1f)
                        )
                        Win11DialogButton(
                            label = "清除默认",
                            win11 = win11,
                            danger = true,
                            onClick = onClearDefault
                        )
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
                    if (!state.isDefaultPickerMode) {
                        Win11DialogButton(
                            label = "仅一次",
                            win11 = win11,
                            enabled = chosen != null,
                            onClick = {
                                if (chosen != null) {
                                    onLaunchOnce(chosen)
                                    dismissAnimated()
                                }
                            }
                        )
                    }
                    Win11DialogButton(
                        label = if (state.isDefaultPickerMode) "设为 .$extLabel 默认" else "始终",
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
