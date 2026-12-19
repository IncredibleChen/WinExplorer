package com.example.winexplorer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.displayName
import com.example.winexplorer.ui.theme.LocalWin11Colors

@Composable
internal fun AddressNavigationBar(
    currentPath: String,
    storageVolumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig>,
    canGoBack: Boolean,
    canGoForward: Boolean,
    canGoUp: Boolean,
    searchQuery: String,
    isCompact: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onNavigateTo: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    editPathRequestTick: Int = 0,
    focusSearchRequestTick: Int = 0
) {
    val win11 = LocalWin11Colors.current
    val textFocusListener = LocalTextInputFocusListener.current
    var isEditingPath by remember { mutableStateOf(false) }
    var pathDraft by remember(currentPath) { mutableStateOf(currentPath) }
    var searchExpanded by remember { mutableStateOf(false) }
    val pathFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    var pendingSearchFocus by remember { mutableStateOf(false) }
    var handledEditPathTick by remember { mutableStateOf(editPathRequestTick) }
    var handledSearchFocusTick by remember { mutableStateOf(focusSearchRequestTick) }

    fun beginPathEdit() {
        pathDraft = if (currentPath == ExplorerUiState.THIS_PC_PATH || currentPath == ExplorerUiState.NETWORK_PATH) {
            "/storage/emulated/0"
        } else {
            currentPath
        }
        isEditingPath = true
    }

    // Ctrl+L：进入地址栏编辑并聚焦
    LaunchedEffect(editPathRequestTick) {
        if (editPathRequestTick > handledEditPathTick) {
            handledEditPathTick = editPathRequestTick
            beginPathEdit()
        }
    }
    LaunchedEffect(isEditingPath) {
        if (isEditingPath) {
            runCatching { pathFocusRequester.requestFocus() }
        }
    }
    // Ctrl+F：展开并聚焦搜索框
    LaunchedEffect(focusSearchRequestTick) {
        if (focusSearchRequestTick > handledSearchFocusTick) {
            handledSearchFocusTick = focusSearchRequestTick
            searchExpanded = true
            pendingSearchFocus = true
        }
    }
    LaunchedEffect(pendingSearchFocus, isCompact, searchExpanded) {
        if (pendingSearchFocus && (!isCompact || searchExpanded)) {
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
            pendingSearchFocus = false
        }
    }

    // 编辑框离开组合（提交/取消/切换布局）时复位焦点标记，避免快捷键一直被让出
    DisposableEffect(isEditingPath) {
        onDispose { if (isEditingPath) textFocusListener?.invoke(false) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.contentSurface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NavActionIcon(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = "后退",
                enabled = canGoBack,
                onClick = onBack
            )
            NavActionIcon(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                description = "前进",
                enabled = canGoForward,
                onClick = onForward
            )
            NavActionIcon(
                icon = AppIcons.ArrowUpward,
                description = "上一级 (Backspace)",
                enabled = canGoUp,
                onClick = onUp
            )
            NavActionIcon(
                icon = Icons.Default.Refresh,
                description = "刷新 (F5)",
                enabled = true,
                onClick = onRefresh
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp),
                shape = RoundedCornerShape(4.dp),
                color = win11.contentSurfaceAlt,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isEditingPath) win11.accent else win11.border
                )
            ) {
                if (isEditingPath) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = pathDraft,
                            onValueChange = { pathDraft = it },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(
                                color = win11.textPrimary,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(win11.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    isEditingPath = false
                                    if (pathDraft.isNotBlank()) {
                                        onNavigateTo(pathDraft.trim())
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(pathFocusRequester)
                                .onFocusChanged { textFocusListener?.invoke(it.isFocused) }
                                .onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                                        isEditingPath = false
                                        textFocusListener?.invoke(false)
                                        true
                                    } else false
                                }
                        )
                        Win11IconButton(
                            onClick = { isEditingPath = false },
                            buttonSize = 24.dp
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "取消",
                                tint = win11.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    BreadcrumbAddressContent(
                        currentPath = currentPath,
                        storageVolumes = storageVolumes,
                        smbConnections = smbConnections,
                        onSelectPath = onNavigateTo,
                        onSwitchToEdit = { beginPathEdit() }
                    )
                }
            }

            if (!isCompact) {
                SearchInputBox(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    modifier = Modifier.width(190.dp),
                    focusRequester = searchFocusRequester
                )
            } else {
                NavActionIcon(
                    icon = Icons.Default.Search,
                    description = "筛选当前目录",
                    enabled = true,
                    onClick = { searchExpanded = !searchExpanded }
                )
            }
        }

        if (isCompact && (searchExpanded || searchQuery.isNotEmpty())) {
            SearchInputBox(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                focusRequester = searchFocusRequester
            )
        }
    }
}

@Composable
internal fun NavActionIcon(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Win11IconButton(
        onClick = onClick,
        enabled = enabled,
        buttonSize = 36.dp
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) win11.textPrimary else win11.textSecondary.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun BreadcrumbAddressContent(
    currentPath: String,
    storageVolumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig>,
    onSelectPath: (String) -> Unit,
    onSwitchToEdit: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val segments = remember(currentPath, storageVolumes, smbConnections) {
        buildBreadcrumbs(currentPath, storageVolumes, smbConnections)
    }
    val scrollState = rememberScrollState()

    val normPath = currentPath.trimEnd('/')
    val matchedExtVol = storageVolumes.firstOrNull { !it.isPrimary && (normPath == it.path.trimEnd('/') || normPath.startsWith("${it.path.trimEnd('/')}/")) }
    val addressIconRes = when {
        currentPath == ExplorerUiState.THIS_PC_PATH -> R.drawable.win11_ic_this_pc
        currentPath == ExplorerUiState.NETWORK_PATH -> R.drawable.win11_ic_network
        currentPath.startsWith(ExplorerUiState.SMB_PREFIX) -> R.drawable.win11_ic_network_drive
        currentPath.startsWith(ExplorerUiState.WEBDAV_PREFIX) -> R.drawable.win11_ic_network_drive
        matchedExtVol != null -> {
            val lower = matchedExtVol.label.lowercase().replace(" ", "")
            if ("usb" in lower || "u盘" in lower || "otg" in lower) R.drawable.win11_ic_drive_usb
            else R.drawable.win11_ic_drive_removable
        }
        else -> R.drawable.win11_ic_drive_primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(addressIconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(4.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            segments.forEachIndexed { index, (label, path) ->
                if (index > 0) {
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = win11.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = if (index == segments.lastIndex) win11.textPrimary else win11.textSecondary,
                    fontWeight = if (index == segments.lastIndex) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onSelectPath(path) }
                        .padding(horizontal = 5.dp, vertical = 4.dp)
                )
            }
        }

        Win11IconButton(
            onClick = onSwitchToEdit,
            buttonSize = 26.dp
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "编辑路径",
                tint = win11.textSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

internal fun buildBreadcrumbs(
    path: String,
    storageVolumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig>
): List<Pair<String, String>> {
    if (path == ExplorerUiState.THIS_PC_PATH) return listOf("此电脑" to ExplorerUiState.THIS_PC_PATH)
    if (path == ExplorerUiState.NETWORK_PATH) return listOf("网络" to ExplorerUiState.NETWORK_PATH)
    if (path.startsWith(ExplorerUiState.SMB_PREFIX)) {
        val trimmed = path.removePrefix(ExplorerUiState.SMB_PREFIX).trim('/')
        val parts = trimmed.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return listOf("网络" to ExplorerUiState.NETWORK_PATH)
        val connId = parts[0]
        val conn = smbConnections.firstOrNull { it.id == connId }
        val shareName = if (parts.size >= 2) parts[1] else (conn?.shareName ?: "")
        val rootPath = "${ExplorerUiState.SMB_PREFIX}$connId/$shareName"
        val rootLabel = if (conn != null) "${conn.displayName} (${conn.driveLetter})" else "\\\\$connId\\$shareName"
        val result = mutableListOf(
            "网络" to ExplorerUiState.NETWORK_PATH,
            rootLabel to rootPath
        )
        var acc = rootPath
        parts.drop(2).forEach { seg ->
            acc = "$acc/$seg"
            result.add(seg to acc)
        }
        return result
    }
    if (path.startsWith(ExplorerUiState.WEBDAV_PREFIX)) {
        val parts = path.removePrefix(ExplorerUiState.WEBDAV_PREFIX).trim('/')
            .split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return listOf("网络" to ExplorerUiState.NETWORK_PATH)
        val connId = parts[0]
        val rootPath = "${ExplorerUiState.WEBDAV_PREFIX}$connId"
        val result = mutableListOf(
            "网络" to ExplorerUiState.NETWORK_PATH,
            "WebDAV" to rootPath
        )
        var acc = rootPath
        parts.drop(1).forEach { seg ->
            acc = "$acc/$seg"
            result.add(seg to acc)
        }
        return result
    }
    if (path == "/" || path.isBlank()) return listOf("根目录 (/)" to "/")
    val normalized = path.trimEnd('/')
    if (normalized == "/storage/emulated/0") {
        return listOf("此电脑" to ExplorerUiState.THIS_PC_PATH, "内部存储" to "/storage/emulated/0")
    }
    if (normalized.startsWith("/storage/emulated/0/")) {
        val result = mutableListOf(
            "此电脑" to ExplorerUiState.THIS_PC_PATH,
            "内部存储" to "/storage/emulated/0"
        )
        val relative = normalized.removePrefix("/storage/emulated/0/")
        var acc = "/storage/emulated/0"
        relative.split('/').filter { it.isNotEmpty() }.forEach { part ->
            acc = "$acc/$part"
            result.add(part to acc)
        }
        return result
    }
    val matchedVolume = storageVolumes
        .filter { !it.isPrimary && it.path.isNotBlank() }
        .sortedByDescending { it.path.length }
        .firstOrNull { vol ->
            val volRoot = vol.path.trimEnd('/')
            normalized == volRoot || normalized.startsWith("$volRoot/")
        }
    if (matchedVolume != null) {
        val volRoot = matchedVolume.path.trimEnd('/')
        val result = mutableListOf(
            "此电脑" to ExplorerUiState.THIS_PC_PATH,
            matchedVolume.label to volRoot
        )
        val relative = normalized.removePrefix(volRoot).trim('/')
        if (relative.isNotEmpty()) {
            var acc = volRoot
            relative.split('/').filter { it.isNotEmpty() }.forEach { part ->
                acc = "$acc/$part"
                result.add(part to acc)
            }
        }
        return result
    }
    val result = mutableListOf("此电脑" to ExplorerUiState.THIS_PC_PATH, "/" to "/")
    var acc = ""
    normalized.split('/').filter { it.isNotEmpty() }.forEach { part ->
        acc = "$acc/$part"
        result.add(part to acc)
    }
    return result
}

@Composable
internal fun SearchInputBox(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val win11 = LocalWin11Colors.current
    val textFocusListener = LocalTextInputFocusListener.current
    val localFocusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose { textFocusListener?.invoke(false) }
    }
    Surface(
        modifier = modifier.heightIn(min = 38.dp),
        shape = RoundedCornerShape(4.dp),
        color = win11.contentSurfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, win11.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = win11.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "筛选当前目录...",
                        fontSize = 12.sp,
                        color = win11.textSecondary,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        color = win11.textPrimary,
                        fontSize = 12.sp
                    ),
                    cursorBrush = SolidColor(win11.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged { textFocusListener?.invoke(it.isFocused) }
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                                if (query.isNotEmpty()) onQueryChange("") else localFocusManager.clearFocus()
                                true
                            } else false
                        }
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "清空筛选",
                    tint = win11.textSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onQueryChange("") }
                )
            }
        }
    }
}
