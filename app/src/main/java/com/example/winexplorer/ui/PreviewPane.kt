package com.example.winexplorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.winexplorer.ContentSearch
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.OfficePreviewParser
import com.example.winexplorer.PdfPreviewRenderer
import com.example.winexplorer.R
import com.example.winexplorer.RightPaneMode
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

internal val PREVIEW_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
internal val PREVIEW_VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "webm", "m4v", "3gp")
internal val PREVIEW_TEXT_EXTS = setOf(
    "txt", "log", "md", "json", "xml", "yaml", "yml", "ini", "cfg", "conf",
    "kt", "java", "py", "js", "html", "css"
)
internal val PREVIEW_LEGACY_OFFICE_EXTS = setOf("doc", "xls", "ppt")

@Composable
internal fun LivePreviewBody(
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
                                inPreferredConfig = Bitmap.Config.RGB_565
                            }
                            previewBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                            if (previewBitmap == null) previewError = "图像解码失败"
                        }

                        isVideo -> videoFile = file

                        isText -> {
                            val text = ContentSearch.readPreviewText(file)
                            previewText = if (file.length() > 64 * 1024) {
                                "$text\n…（内容过长，仅预览前 64 KB）"
                            } else {
                                text
                            }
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
internal fun WordPreviewBody(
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
internal fun PptPreviewBody(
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
internal fun XlsxPreviewBody(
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
internal fun SheetGridCell(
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

internal fun columnLetter(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
        sb.insert(0, ('A' + (n % 26)))
        n = n / 26 - 1
    }
    return sb.toString()
}

@Composable
internal fun VideoPreview(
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
internal fun PdfPreviewBody(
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
internal fun ZoomableBitmap(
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
internal fun InspectorRow(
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
