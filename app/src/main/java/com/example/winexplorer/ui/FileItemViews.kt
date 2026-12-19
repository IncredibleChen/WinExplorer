package com.example.winexplorer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ArchiveFormat
import com.example.winexplorer.TextEditorSupport
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.R
import com.example.winexplorer.SortColumn
import com.example.winexplorer.describeFileType
import com.example.winexplorer.displayName
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import kotlin.math.roundToInt

@Composable
internal fun FileDetailRow(
    item: FileItemParcel,
    columns: List<SortColumn>,
    columnWidths: Map<SortColumn, Dp>,
    isCompactView: Boolean,
    showItemCheckBoxes: Boolean,
    showFileExtensions: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    isCompact: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit
) {
    val win11 = LocalWin11Colors.current
    val verticalPad = when {
        isCompactView -> 3.dp
        isCompact -> 8.dp
        else -> 6.dp
    }

    ItemShellWithContextMenu(
        item = item,
        showItemCheckBoxes = showItemCheckBoxes,
        isSmbPath = isSmbPath,
        pasteCount = pasteCount,
        currentPath = currentPath,
        isSelected = isSelected,
        isCutDimmed = isCutDimmed,
        actions = actions,
        onRequestRename = onRequestRename,
        onRequestDelete = onRequestDelete,
        onRequestProperties = onRequestProperties,
        onShareItem = onShareItem
    ) { openContextMenu ->
        val secondaryTextColor = if (isSelected) win11.textPrimary else win11.textSecondary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = verticalPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showItemCheckBoxes) {
                Win11ItemCheckbox(
                    checked = isSelected,
                    onCheckedChange = { actions.onItemToggleCheck(item) },
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(4.dp))
            }

            columns.forEachIndexed { index, col ->
                val colWidth = columnWidths[col] ?: 0.dp
                when (col) {
                    SortColumn.NAME -> Row(
                        modifier = Modifier.width(colWidth),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
                    ) {
                        Win11FileIcon(
                            item = item,
                            modifier = Modifier.size(if (isCompactView) 18.dp else 20.dp),
                            alpha = if (item.isHidden) 0.7f else 1f
                        )
                        Text(
                            text = item.displayName(showFileExtensions),
                            fontSize = if (isCompact) 12.sp else 13.sp,
                            color = win11.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SortColumn.DATE_MODIFIED -> Text(
                        text = if (isCompact) {
                            formatTimestamp(item.lastModified).substringBefore(' ')
                        } else {
                            formatTimestamp(item.lastModified)
                        },
                        fontSize = if (isCompact) 11.sp else 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(colWidth)
                    )

                    SortColumn.TYPE -> Text(
                        text = describeFileType(item),
                        fontSize = 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(colWidth)
                    )

                    SortColumn.SIZE -> Text(
                        text = if (item.isDirectory) "" else formatFileSize(item.size),
                        fontSize = 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .width(colWidth)
                            .padding(end = 4.dp)
                    )

                    SortColumn.DATE_CREATED -> Text(
                        text = if (item.createdDate > 0L) {
                            if (isCompact) {
                                formatTimestamp(item.createdDate).substringBefore(' ')
                            } else {
                                formatTimestamp(item.createdDate)
                            }
                        } else {
                            "-"
                        },
                        fontSize = if (isCompact) 11.sp else 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(colWidth)
                    )

                    SortColumn.AUTHOR -> Text(
                        text = item.author.ifBlank { "-" },
                        fontSize = 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(colWidth)
                    )
                }
                if (index < columns.lastIndex) {
                    Spacer(Modifier.width(COLUMN_HANDLE_WIDTH))
                }
            }

            Win11IconButton(
                onClick = openContextMenu,
                buttonSize = 28.dp
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "更多操作: ${item.name}",
                    tint = secondaryTextColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun FileCompactListTile(
    item: FileItemParcel,
    showItemCheckBoxes: Boolean,
    showFileExtensions: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit
) {
    val win11 = LocalWin11Colors.current
    ItemShellWithContextMenu(
        item = item,
        showItemCheckBoxes = showItemCheckBoxes,
        isSmbPath = isSmbPath,
        pasteCount = pasteCount,
        currentPath = currentPath,
        isSelected = isSelected,
        isCutDimmed = isCutDimmed,
        actions = actions,
        onRequestRename = onRequestRename,
        onRequestDelete = onRequestDelete,
        onRequestProperties = onRequestProperties,
        onShareItem = onShareItem
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showItemCheckBoxes) {
                Win11ItemCheckbox(
                    checked = isSelected,
                    onCheckedChange = { actions.onItemToggleCheck(item) },
                    modifier = Modifier.size(26.dp)
                )
            }
            Win11FileIcon(
                item = item,
                modifier = Modifier.size(18.dp),
                alpha = if (item.isHidden) 0.7f else 1f
            )
            Text(
                text = item.displayName(showFileExtensions),
                fontSize = 13.sp,
                color = win11.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun FileTileCard(
    item: FileItemParcel,
    showItemCheckBoxes: Boolean,
    showFileExtensions: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit
) {
    val win11 = LocalWin11Colors.current
    ItemShellWithContextMenu(
        item = item,
        showItemCheckBoxes = showItemCheckBoxes,
        isSmbPath = isSmbPath,
        pasteCount = pasteCount,
        currentPath = currentPath,
        isSelected = isSelected,
        isCutDimmed = isCutDimmed,
        actions = actions,
        onRequestRename = onRequestRename,
        onRequestDelete = onRequestDelete,
        onRequestProperties = onRequestProperties,
        onShareItem = onShareItem
    ) { openContextMenu ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showItemCheckBoxes) {
                Win11ItemCheckbox(
                    checked = isSelected,
                    onCheckedChange = { actions.onItemToggleCheck(item) },
                    modifier = Modifier.size(28.dp)
                )
            }
            Win11FileIcon(
                item = item,
                modifier = Modifier.size(36.dp),
                alpha = if (item.isHidden) 0.7f else 1f
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.displayName(showFileExtensions),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = describeFileType(item),
                    fontSize = 11.sp,
                    color = win11.textSecondary,
                    maxLines = 1
                )
                if (!item.isDirectory) {
                    Text(
                        text = formatFileSize(item.size),
                        fontSize = 11.sp,
                        color = win11.textSecondary
                    )
                }
            }
            Win11IconButton(onClick = openContextMenu, buttonSize = 24.dp) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多操作: ${item.name}", modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
internal fun FileContentRow(
    item: FileItemParcel,
    showItemCheckBoxes: Boolean,
    showFileExtensions: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit
) {
    val win11 = LocalWin11Colors.current
    ItemShellWithContextMenu(
        item = item,
        showItemCheckBoxes = showItemCheckBoxes,
        isSmbPath = isSmbPath,
        pasteCount = pasteCount,
        currentPath = currentPath,
        isSelected = isSelected,
        isCutDimmed = isCutDimmed,
        actions = actions,
        onRequestRename = onRequestRename,
        onRequestDelete = onRequestDelete,
        onRequestProperties = onRequestProperties,
        onShareItem = onShareItem
    ) { openContextMenu ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showItemCheckBoxes) {
                Win11ItemCheckbox(
                    checked = isSelected,
                    onCheckedChange = { actions.onItemToggleCheck(item) },
                    modifier = Modifier.size(28.dp)
                )
            }
            Win11FileIcon(
                item = item,
                modifier = Modifier.size(30.dp),
                alpha = if (item.isHidden) 0.7f else 1f
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.displayName(showFileExtensions),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "类型: ${describeFileType(item)}",
                    fontSize = 11.sp,
                    color = win11.textSecondary,
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "修改日期: ${formatTimestamp(item.lastModified)}",
                    fontSize = 11.sp,
                    color = win11.textSecondary
                )
                Text(
                    text = if (item.isDirectory) "文件夹" else "大小: ${formatFileSize(item.size)}",
                    fontSize = 11.sp,
                    color = win11.textSecondary
                )
            }
            Win11IconButton(onClick = openContextMenu, buttonSize = 26.dp) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多操作: ${item.name}", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun FileGridIconCard(
    item: FileItemParcel,
    iconSize: Dp,
    showItemCheckBoxes: Boolean,
    showFileExtensions: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit
) {
    val win11 = LocalWin11Colors.current
    ItemShellWithContextMenu(
        item = item,
        showItemCheckBoxes = showItemCheckBoxes,
        isSmbPath = isSmbPath,
        pasteCount = pasteCount,
        currentPath = currentPath,
        isSelected = isSelected,
        isCutDimmed = isCutDimmed,
        actions = actions,
        onRequestRename = onRequestRename,
        onRequestDelete = onRequestDelete,
        onRequestProperties = onRequestProperties,
        onShareItem = onShareItem
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Win11FileIcon(
                    item = item,
                    modifier = Modifier.size(iconSize),
                    alpha = if (item.isHidden) 0.7f else 1f
                )
                Text(
                    text = item.displayName(showFileExtensions),
                    fontSize = 12.sp,
                    color = win11.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showItemCheckBoxes) {
                Win11ItemCheckbox(
                    checked = isSelected,
                    onCheckedChange = { actions.onItemToggleCheck(item) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                        .size(24.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ItemShellWithContextMenu(
    item: FileItemParcel,
    showItemCheckBoxes: Boolean,
    isSmbPath: Boolean,
    pasteCount: Int,
    currentPath: String,
    isSelected: Boolean,
    isCutDimmed: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onShareItem: (FileItemParcel) -> Unit,
    content: @Composable (openContextMenu: () -> Unit) -> Unit
) {
    val win11 = LocalWin11Colors.current
    val localFocusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    var contextMenuExpanded by remember { mutableStateOf(false) }
    var contextAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    var lastCtrlPressed by remember { mutableStateOf(false) }
    var lastShiftPressed by remember { mutableStateOf(false) }
    val currentIsSelected by rememberUpdatedState(isSelected)
    val currentShowCheckBoxes by rememberUpdatedState(showItemCheckBoxes)
    val currentRequestCompress by rememberUpdatedState(LocalRequestCompress.current)
    val currentRequestExtract by rememberUpdatedState(LocalRequestExtract.current)

    val singleClickOpen = LocalSingleClickOpen.current

    val rowBg = when {
        isSelected -> win11.selectionFill
        hovered -> win11.hoverFill
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(rowBg)
                .then(
                    if (isSelected) {
                        Modifier.border(1.dp, win11.selectionBorder, RoundedCornerShape(4.dp))
                    } else {
                        Modifier
                    }
                )
                .hoverable(interactionSource)
                .onGloballyPositioned { rowCoordinates = it }
                .pointerInput(item.path) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press) {
                                val pressChange = event.changes.firstOrNull()
                                val coords = rowCoordinates
                                if (pressChange != null && coords != null) {
                                    val winPos = coords.localToWindow(pressChange.position)
                                    contextAnchorBounds = IntRect(
                                        winPos.x.roundToInt(),
                                        winPos.y.roundToInt(),
                                        winPos.x.roundToInt(),
                                        winPos.y.roundToInt()
                                    )
                                }
                                lastCtrlPressed = event.keyboardModifiers.isCtrlPressed
                                lastShiftPressed = event.keyboardModifiers.isShiftPressed
                                if (event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    localFocusManager.clearFocus()
                                    if (!currentIsSelected) {
                                        actions.onItemClick(item, ctrlPressed = false, shiftPressed = false)
                                    }
                                    contextMenuExpanded = true
                                }
                            }
                        }
                    }
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        localFocusManager.clearFocus()
                        if (singleClickOpen) {
                            actions.onItemOpen(item)
                        } else {
                            actions.onItemClick(
                                item,
                                lastCtrlPressed || currentShowCheckBoxes,
                                lastShiftPressed
                            )
                        }
                    },
                    onDoubleClick = {
                        localFocusManager.clearFocus()
                        actions.onItemOpen(item)
                    },
                    onLongClick = {
                        localFocusManager.clearFocus()
                        if (!currentIsSelected) {
                            actions.onItemClick(item, ctrlPressed = false, shiftPressed = false)
                        }
                        contextMenuExpanded = true
                    }
                )
                .alpha(if (isCutDimmed) 0.55f else 1f)
        ) {
            content {
                localFocusManager.clearFocus()
                if (!currentIsSelected) {
                    actions.onItemClick(item, ctrlPressed = false, shiftPressed = false)
                }
                contextMenuExpanded = true
            }
        }

        // 桌面级右键 & 长按上下文菜单（含打开、打开方式、默认打开方式选择、剪切/复制/粘贴、复制路径、重命名、删除、属性）
        DropdownMenu(
            expanded = contextMenuExpanded,
            onDismissRequest = { contextMenuExpanded = false },
            anchorBounds = contextAnchorBounds
        ) {
                DropdownMenuItem(
                    text = { Text(if (item.isDirectory) "打开" else "打开（使用默认方式）", fontWeight = FontWeight.Medium) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(resolveWin11FileIconRes(item)),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        contextMenuExpanded = false
                        actions.onItemOpen(item)
                    }
                )
                if (!item.isDirectory) {
                    DropdownMenuItem(
                        text = { Text("打开方式...") },
                        leadingIcon = { Icon(AppIcons.OpenInNew, contentDescription = null) },
                        onClick = {
                            contextMenuExpanded = false
                            actions.onOpenWith(item)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("选择默认打开方式") },
                        leadingIcon = { Icon(AppIcons.AppSettingsAlt, contentDescription = null) },
                        onClick = {
                            contextMenuExpanded = false
                            actions.onSelectDefaultApp(item)
                        }
                    )
                    if (TextEditorSupport.isEditableExtension(item.extension)) {
                        DropdownMenuItem(
                            text = { Text("编辑文本") },
                            leadingIcon = { Icon(AppIcons.Description, contentDescription = null) },
                            onClick = {
                                contextMenuExpanded = false
                                actions.openTextEditor(item)
                            }
                        )
                    }
                    if (ArchiveFormat.fromFileName(item.name) != null) {
                        DropdownMenuItem(
                            text = { Text("浏览压缩包") },
                            leadingIcon = { Icon(AppIcons.Archive, contentDescription = null) },
                            onClick = {
                                contextMenuExpanded = false
                                actions.openArchiveBrowser(item)
                            }
                        )
                    }
                }
                if (!isSmbPath) {
                    DropdownMenuItem(
                        text = { Text("共享...") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = {
                            contextMenuExpanded = false
                            onShareItem(item)
                        }
                    )
                }
                if (!item.isDirectory && ArchiveFormat.fromFileName(item.name) != null) {
                    DropdownMenuItem(
                        text = { Text("解压到...") },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_zip),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            contextMenuExpanded = false
                            currentRequestExtract(item)
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("压缩为 ZIP 压缩包") },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_zip),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        contextMenuExpanded = false
                        currentRequestCompress()
                    }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("剪切 (Ctrl+X)") },
                    leadingIcon = { Icon(AppIcons.ContentCut, contentDescription = null) },
                    onClick = {
                        contextMenuExpanded = false
                        actions.cutSelected()
                    }
                )
                DropdownMenuItem(
                    text = { Text("复制 (Ctrl+C)") },
                    leadingIcon = { Icon(AppIcons.ContentCopy, contentDescription = null) },
                    onClick = {
                        contextMenuExpanded = false
                        actions.copySelected()
                    }
                )
                if (pasteCount > 0) {
                    val pasteLabel = if (item.isDirectory) "粘贴到此文件夹" else "粘贴到当前目录"
                    val pasteTarget = if (item.isDirectory) item.path else currentPath
                    DropdownMenuItem(
                        text = { Text("$pasteLabel ($pasteCount 项)") },
                        leadingIcon = { Icon(AppIcons.ContentPaste, contentDescription = null) },
                        onClick = {
                            contextMenuExpanded = false
                            actions.pasteIntoDirectory(pasteTarget)
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("重命名 (F2)") },
                    leadingIcon = { Icon(AppIcons.DriveFileRenameOutline, contentDescription = null) },
                    onClick = {
                        contextMenuExpanded = false
                        onRequestRename(item)
                    }
                )
                DropdownMenuItem(
                    text = { Text("删除 (Delete)", color = Win11DangerRed) },
                    leadingIcon = { Icon(AppIcons.DeleteOutline, contentDescription = null, tint = Win11DangerRed) },
                    onClick = {
                        contextMenuExpanded = false
                        onRequestDelete(item)
                    }
                )
                DropdownMenuItem(
                    text = { Text("复制路径") },
                    leadingIcon = { Icon(AppIcons.Link, contentDescription = null) },
                    onClick = {
                        contextMenuExpanded = false
                        actions.copyPathToClipboard(item.path)
                    }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("属性") },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                    onClick = {
                        contextMenuExpanded = false
                        onRequestProperties(item)
                    }
                )
            }
    }
}
