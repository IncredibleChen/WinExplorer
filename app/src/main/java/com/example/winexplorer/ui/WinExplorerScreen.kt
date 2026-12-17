package com.example.winexplorer.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ArchiveFormat
import com.example.winexplorer.ArchiveManager
import com.example.winexplorer.FontSettingsManager
import com.example.winexplorer.FolderOptionsState
import com.example.winexplorer.ItemClickMode
import com.example.winexplorer.DetailsColumnStore
import com.example.winexplorer.ClipboardMode
import com.example.winexplorer.ClipboardState
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.ExplorerTabUi
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.GroupByColumn
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.OfficeDocType
import com.example.winexplorer.QuickAccessEntry
import com.example.winexplorer.R
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.ShizukuConnectionState
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.SortColumn
import com.example.winexplorer.SortOrder
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.ViewMode
import com.example.winexplorer.describeFileType
import com.example.winexplorer.displayName
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.groupFileItems
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11DocBlue
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import com.example.winexplorer.ui.theme.Win11WarningAmber
import com.example.winexplorer.ui.theme.WinExplorerTheme
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 列宽适配过渡曲线：Fluent 减速（与浮层/对话框一致） */
private val ColumnFitEasing = CubicBezierEasing(0.10f, 0.90f, 0.20f, 1.0f)

@Stable
interface WinExplorerActions {
    fun navigateTo(path: String)
    fun navigateBack()
    fun navigateForward()
    fun navigateUp()
    fun refresh()
    fun refreshVolumes()
    fun toggleSidebar()
    fun toggleCompactView()
    fun toggleItemCheckBoxes()
    fun toggleFileExtensions()
    fun toggleHiddenFiles()
    fun updateFolderOptions(options: FolderOptionsState)
    fun applyViewToAllFolders()
    fun resetFolderViews()
    fun clearExplorerHistory()
    fun selectTab(tabId: String)
    fun newTab()
    fun closeTab(tabId: String)
    fun popOutTab(tabId: String)
    fun nextTab()
    fun setViewMode(mode: ViewMode)
    fun setRightPaneMode(mode: RightPaneMode)
    fun setSort(column: SortColumn, order: SortOrder)
    fun setGroupBy(groupBy: GroupByColumn)
    fun onSortHeaderClick(column: SortColumn)
    fun onSearchQueryChange(query: String)
    fun onItemClick(item: FileItemParcel, ctrlPressed: Boolean, shiftPressed: Boolean)
    fun onItemToggleCheck(item: FileItemParcel)
    fun onItemOpen(item: FileItemParcel)
    fun onOpenWith(item: FileItemParcel)
    fun onSelectDefaultApp(item: FileItemParcel)
    fun clearSelection()
    fun selectAll()
    fun copySelected()
    fun cutSelected()
    fun pasteIntoDirectory(destDirPath: String)
    fun copyPathToClipboard(path: String)
    fun createDirectory(name: String)
    fun createFile(name: String)
    fun createOfficeDocumentAndOpenWps(type: OfficeDocType)
    fun renameItem(item: FileItemParcel, newName: String)
    fun deleteSelected()
    fun compressSelected(archiveName: String, format: ArchiveFormat)
    fun extractArchive(archive: FileItemParcel, targetFolderName: String)
    fun ejectVolume(volume: StorageVolumeParcel)
    fun requestShizukuPermission()
    fun openShizukuApp()
    fun requestAllFilesAccess()
    fun requestSafAccess(targetPath: String)
    suspend fun loadPreviewFile(item: FileItemParcel): Result<File>
    fun scanNetwork()
    suspend fun testSmbConnection(config: SmbConnectionConfig): Result<Unit>
    fun saveSmbConnection(config: SmbConnectionConfig)
    fun removeSmbConnection(id: String)
    fun startLanShare(config: LanShareStatus)
    fun stopLanShare()
    fun shareViaSystem(items: List<FileItemParcel>)
}

private enum class ActiveDialog {
    NONE,
    NEW_FOLDER,
    NEW_FILE,
    RENAME,
    DELETE_CONFIRM,
    PROPERTIES,
    MAP_NETWORK_DRIVE,
    SHARE_DIALOG,
    COMPRESS_ARCHIVE,
    EJECT_VOLUME,
    EXTRACT_ARCHIVE,
    FONT_SETTINGS,
    FOLDER_OPTIONS
}

/** 「通过单击打开项目」模式（文件夹选项 · 常规） */
private val LocalSingleClickOpen = compositionLocalOf { false }

/** 按「文件夹选项」过滤后的侧栏快速访问条目 */
private fun filteredQuickAccessEntries(options: FolderOptionsState): List<QuickAccessEntry> {
    return ExplorerUiState.defaultQuickAccess.filter { entry ->
        when (entry.iconKey) {
            "this_pc" -> options.showThisPc
            "download", "pictures", "documents" -> options.showCommonFolders
            else -> true
        }
    }
}

private val LocalRequestShare = compositionLocalOf<(String, List<FileItemParcel>) -> Unit> {
    { _, _ -> }
}

private val LocalRequestCompress = compositionLocalOf<() -> Unit> { {} }

private val LocalRequestExtract = compositionLocalOf<(FileItemParcel) -> Unit> { {} }

/** 地址栏/搜索框等主窗口文本输入框的焦点变化回调（供 Activity 键盘分发判断是否让出发编辑按键） */
private val LocalTextInputFocusListener = compositionLocalOf<((Boolean) -> Unit)?> { null }

@Composable
fun WinExplorerScreen(
    state: ExplorerUiState,
    actions: WinExplorerActions,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFontSettingsApplied: () -> Unit = {},
    tabs: List<ExplorerTabUi> = emptyList(),
    activeTabId: String = "",
    onTextInputFocusChanged: (Boolean) -> Unit = {},
    deleteKeyRequestTick: Int = 0,
    renameKeyRequestTick: Int = 0,
    newFolderKeyRequestTick: Int = 0,
    propertiesKeyRequestTick: Int = 0
) {
    val win11 = LocalWin11Colors.current
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val fontSettingsManager = remember(appContext) { FontSettingsManager(appContext) }
    var activeDialog by remember { mutableStateOf(ActiveDialog.NONE) }
    var dialogTargetItem by remember { mutableStateOf<FileItemParcel?>(null) }
    var editingSmbConnection by remember { mutableStateOf<SmbConnectionConfig?>(null) }
    var prefillSmbHost by remember { mutableStateOf<String?>(null) }
    var shareTargetDir by remember { mutableStateOf(ExplorerUiState.DEFAULT_ROOT_PATH) }
    var shareTargetItems by remember { mutableStateOf<List<FileItemParcel>>(emptyList()) }
    var compactDrawerOpen by remember { mutableStateOf(false) }
    var ejectTargetVolume by remember { mutableStateOf<StorageVolumeParcel?>(null) }
    var rightPaneCollapsed by remember { mutableStateOf(false) }

    LaunchedEffect(state.rightPaneMode) {
        rightPaneCollapsed = false
    }

    val visibleItems = remember(
        state.items,
        state.showHiddenFiles,
        state.searchQuery,
        state.sortColumn,
        state.sortOrder
    ) {
        state.visibleItems
    }
    val selectedItems = remember(visibleItems, state.selectedPaths) {
        if (state.selectedPaths.isEmpty()) emptyList()
        else visibleItems.filter { it.path in state.selectedPaths }
    }
    val singleSelected = selectedItems.singleOrNull()

    // 硬件键盘快捷键（Activity.dispatchKeyEvent）触发的弹窗请求
    var handledDeleteTick by remember { mutableStateOf(deleteKeyRequestTick) }
    var handledRenameTick by remember { mutableStateOf(renameKeyRequestTick) }
    var handledNewFolderTick by remember { mutableStateOf(newFolderKeyRequestTick) }
    var handledPropertiesTick by remember { mutableStateOf(propertiesKeyRequestTick) }
    LaunchedEffect(deleteKeyRequestTick) {
        if (deleteKeyRequestTick > handledDeleteTick) {
            handledDeleteTick = deleteKeyRequestTick
            if (activeDialog == ActiveDialog.NONE && selectedItems.isNotEmpty() && !state.isVirtualRoot) {
                activeDialog = ActiveDialog.DELETE_CONFIRM
            }
        }
    }
    LaunchedEffect(renameKeyRequestTick) {
        if (renameKeyRequestTick > handledRenameTick) {
            handledRenameTick = renameKeyRequestTick
            val item = singleSelected
            if (activeDialog == ActiveDialog.NONE && item != null && !state.isVirtualRoot) {
                dialogTargetItem = item
                activeDialog = ActiveDialog.RENAME
            }
        }
    }
    LaunchedEffect(newFolderKeyRequestTick) {
        if (newFolderKeyRequestTick > handledNewFolderTick) {
            handledNewFolderTick = newFolderKeyRequestTick
            if (activeDialog == ActiveDialog.NONE && !state.isVirtualRoot) {
                activeDialog = ActiveDialog.NEW_FOLDER
            }
        }
    }
    LaunchedEffect(propertiesKeyRequestTick) {
        if (propertiesKeyRequestTick > handledPropertiesTick) {
            handledPropertiesTick = propertiesKeyRequestTick
            val item = singleSelected
            if (activeDialog == ActiveDialog.NONE && item != null && !state.isVirtualRoot) {
                dialogTargetItem = item
                activeDialog = ActiveDialog.PROPERTIES
            }
        }
    }

    val localFocusManager = LocalFocusManager.current

    val currentSelectedPaths by rememberUpdatedState(state.selectedPaths)
    val onRequestRenameItem: (FileItemParcel) -> Unit = remember {
        { item ->
            dialogTargetItem = item
            activeDialog = ActiveDialog.RENAME
        }
    }
    val onRequestDeleteItem: (FileItemParcel) -> Unit = remember(actions) {
        { item ->
            if (item.path !in currentSelectedPaths) {
                actions.onItemClick(item, ctrlPressed = false, shiftPressed = false)
            }
            activeDialog = ActiveDialog.DELETE_CONFIRM
        }
    }
    val onRequestPropertiesItem: (FileItemParcel) -> Unit = remember {
        { item ->
            dialogTargetItem = item
            activeDialog = ActiveDialog.PROPERTIES
        }
    }

    val openMapDriveDialog: (SmbConnectionConfig?, String?) -> Unit = { editConn, hostPrefill ->
        editingSmbConnection = editConn
        prefillSmbHost = hostPrefill
        activeDialog = ActiveDialog.MAP_NETWORK_DRIVE
    }

    val openShareDialog: (String, List<FileItemParcel>) -> Unit = { dirPath, items ->
        shareTargetDir = dirPath
        shareTargetItems = items
        activeDialog = ActiveDialog.SHARE_DIALOG
    }

    val openCompressDialog: () -> Unit = { activeDialog = ActiveDialog.COMPRESS_ARCHIVE }
    val openExtractDialog: (FileItemParcel) -> Unit = { item ->
        dialogTargetItem = item
        activeDialog = ActiveDialog.EXTRACT_ARCHIVE
    }

    CompositionLocalProvider(
        LocalRequestShare provides openShareDialog,
        LocalRequestCompress provides openCompressDialog,
        LocalRequestExtract provides openExtractDialog,
        LocalSingleClickOpen provides (state.folderOptions.clickMode == ItemClickMode.SINGLE),
        LocalTextInputFocusListener provides onTextInputFocusChanged
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(win11.windowBackground)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .focusRequester(focusRequester)
        ) {
            val isCompact = maxWidth < 720.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // 0. 标签页栏（新建标签页 / 切换 / 关闭 / 拖出为独立窗口）
                if (tabs.isNotEmpty()) {
                    ExplorerTabBar(
                        tabs = tabs,
                        activeTabId = activeTabId,
                        onSelectTab = actions::selectTab,
                        onNewTab = actions::newTab,
                        onCloseTab = actions::closeTab,
                        onPopOutTab = actions::popOutTab
                    )
                }

                // 1. Shizuku 与存储权限异常提示条（仅在确实存在权限问题时显示，绑定/后台切换全程静默）
                val showAuthBanner = state.shizukuState == ShizukuConnectionState.PERMISSION_REQUIRED ||
                    (state.shizukuState == ShizukuConnectionState.NOT_RUNNING && !state.hasAllFilesAccess)
                if (showAuthBanner) {
                    ShizukuStatusBanner(
                        shizukuState = state.shizukuState,
                        hasAllFilesAccess = state.hasAllFilesAccess,
                        onRequestPermission = actions::requestShizukuPermission,
                        onRequestAllFilesAccess = actions::requestAllFilesAccess,
                        onRefresh = actions::refresh,
                        onOpenShizuku = actions::openShizukuApp
                    )
                }

                // 2. Windows 11 顶部命令工具栏（含共享、排序、查看菜单与显示二级菜单）
                CommandToolbar(
                    state = state,
                    hasSelection = selectedItems.isNotEmpty(),
                    hasSingleSelection = singleSelected != null,
                    canPaste = !state.clipboard.isEmpty && !state.isVirtualRoot,
                    isCompact = isCompact,
                    onToggleSidebar = {
                        if (isCompact) compactDrawerOpen = !compactDrawerOpen
                        else actions.toggleSidebar()
                    },
                    onNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                    onNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                    onCut = actions::cutSelected,
                    onCopy = actions::copySelected,
                    onPaste = { actions.pasteIntoDirectory(state.currentPath) },
                    onRename = {
                        if (singleSelected != null) {
                            dialogTargetItem = singleSelected
                            activeDialog = ActiveDialog.RENAME
                        }
                    },
                    onShare = {
                        val targetDir = if (state.isVirtualRoot || state.isSmbPath) {
                            ExplorerUiState.DEFAULT_ROOT_PATH
                        } else {
                            state.currentPath
                        }
                        val itemsToShare = if (state.isSmbPath || state.isVirtualRoot) emptyList() else selectedItems
                        openShareDialog(targetDir, itemsToShare)
                    },
                    onDelete = {
                        if (selectedItems.isNotEmpty()) {
                            activeDialog = ActiveDialog.DELETE_CONFIRM
                        }
                    },
                    onCompress = {
                        if (selectedItems.isNotEmpty() && !state.isVirtualRoot) {
                            activeDialog = ActiveDialog.COMPRESS_ARCHIVE
                        }
                    },
                    onSelectAll = actions::selectAll,
                    onRefresh = actions::refresh,
                    onShowProperties = {
                        if (singleSelected != null) {
                            dialogTargetItem = singleSelected
                            activeDialog = ActiveDialog.PROPERTIES
                        }
                    },
                    onOpenMapNetworkDrive = { openMapDriveDialog(null, null) },
                    onOpenFontSettings = { activeDialog = ActiveDialog.FONT_SETTINGS },
                    onOpenFolderOptions = { activeDialog = ActiveDialog.FOLDER_OPTIONS },
                    actions = actions
                )

                HorizontalDivider(color = win11.border, thickness = 1.dp)

                // 3. 导航按钮 + 面包屑地址栏 + 搜索框
                AddressNavigationBar(
                    currentPath = state.currentPath,
                    storageVolumes = state.storageVolumes,
                    smbConnections = state.smbConnections,
                    canGoBack = state.backStack.isNotEmpty(),
                    canGoForward = state.forwardStack.isNotEmpty(),
                    canGoUp = state.currentPath != "/" && !state.isVirtualRoot,
                    searchQuery = state.searchQuery,
                    isCompact = isCompact,
                    onBack = actions::navigateBack,
                    onForward = actions::navigateForward,
                    onUp = actions::navigateUp,
                    onRefresh = actions::refresh,
                    onNavigateTo = actions::navigateTo,
                    onSearchQueryChange = actions::onSearchQueryChange
                )

                HorizontalDivider(color = win11.border, thickness = 1.dp)

                // 4. 主体区域：左侧快速访问/存储卷/网络栏 + 中间视图 + 右侧详细信息/预览窗格
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (!isCompact) {
                            AnimatedVisibility(visible = state.isSidebarVisible) {
                                Row(modifier = Modifier.fillMaxHeight()) {
                                    QuickAccessSidebar(
                                        entries = filteredQuickAccessEntries(state.folderOptions),
                                        volumes = state.storageVolumes,
                                        smbConnections = state.smbConnections,
                                        lanShareStatus = state.lanShareStatus,
                                        currentPath = state.currentPath,
                                        recentFolders = state.recentFolders,
                                        showRecentFiles = state.folderOptions.showRecentFiles,
                                        showNetwork = state.folderOptions.showNetwork,
                                        onSelectPath = actions::navigateTo,
                                        modifier = Modifier.width(216.dp)
                                    )
                                    VerticalDivider(color = win11.border, thickness = 1.dp)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                when {
                                    state.isThisPc -> {
                                        var thisPcBlankMenuExpanded by remember { mutableStateOf(false) }
                                        var thisPcBlankMenuAnchor by remember { mutableStateOf(IntOffset.Zero) }

                                        Box(modifier = Modifier.fillMaxSize()) {
                                            ThisPcDrivesPane(
                                                volumes = state.storageVolumes,
                                                smbConnections = state.smbConnections,
                                                onOpenVolume = { vol -> actions.navigateTo(vol.path) },
                                                onRefreshVolumes = actions::refreshVolumes,
                                                onEjectVolume = { vol ->
                                                    ejectTargetVolume = vol
                                                    activeDialog = ActiveDialog.EJECT_VOLUME
                                                },
                                                onOpenSmbConnection = { conn -> actions.navigateTo(conn.rootSmbPath) },
                                                onEditSmbConnection = { conn -> openMapDriveDialog(conn, null) },
                                                onDisconnectSmbConnection = { conn -> actions.removeSmbConnection(conn.id) },
                                                onOpenMapNetworkDrive = { openMapDriveDialog(null, null) },
                                                onBlankContextMenu = { pos ->
                                                    thisPcBlankMenuAnchor = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                                                    thisPcBlankMenuExpanded = true
                                                }
                                            )
                                            BlankAreaContextMenu(
                                                expanded = thisPcBlankMenuExpanded,
                                                anchorOffset = thisPcBlankMenuAnchor,
                                                state = state,
                                                hasItems = false,
                                                actions = actions,
                                                onDismiss = { thisPcBlankMenuExpanded = false },
                                                onRequestNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                                                onRequestNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                                                onRequestCurrentDirProperties = {},
                                                onRequestShareCurrentDir = { openShareDialog(ExplorerUiState.DEFAULT_ROOT_PATH, emptyList()) },
                                                onRequestMapNetworkDrive = { openMapDriveDialog(null, null) }
                                            )
                                        }
                                    }

                                    state.isNetwork -> {
                                        var netBlankMenuExpanded by remember { mutableStateOf(false) }
                                        var netBlankMenuAnchor by remember { mutableStateOf(IntOffset.Zero) }

                                        Box(modifier = Modifier.fillMaxSize()) {
                                            NetworkPane(
                                                smbConnections = state.smbConnections,
                                                discoveredHosts = state.discoveredHosts,
                                                isScanning = state.isScanningNetwork,
                                                lanShareStatus = state.lanShareStatus,
                                                onScanNetwork = actions::scanNetwork,
                                                onOpenMapNetworkDrive = { hostPrefill -> openMapDriveDialog(null, hostPrefill) },
                                                onEditSmbConnection = { conn -> openMapDriveDialog(conn, null) },
                                                onDeleteSmbConnection = { conn -> actions.removeSmbConnection(conn.id) },
                                                onOpenSmbConnection = { conn -> actions.navigateTo(conn.rootSmbPath) },
                                                onOpenLanShareDialog = {
                                                    val targetDir = if (state.lanShareStatus.sharedPath.isNotBlank()) {
                                                        state.lanShareStatus.sharedPath
                                                    } else {
                                                        ExplorerUiState.DEFAULT_ROOT_PATH
                                                    }
                                                    openShareDialog(targetDir, emptyList())
                                                },
                                                onStopLanShare = actions::stopLanShare,
                                                onCopyUrl = actions::copyPathToClipboard,
                                                onBlankContextMenu = { pos ->
                                                    netBlankMenuAnchor = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                                                    netBlankMenuExpanded = true
                                                }
                                            )
                                            BlankAreaContextMenu(
                                                expanded = netBlankMenuExpanded,
                                                anchorOffset = netBlankMenuAnchor,
                                                state = state,
                                                hasItems = false,
                                                actions = actions,
                                                onDismiss = { netBlankMenuExpanded = false },
                                                onRequestNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                                                onRequestNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                                                onRequestCurrentDirProperties = {},
                                                onRequestShareCurrentDir = { openShareDialog(ExplorerUiState.DEFAULT_ROOT_PATH, emptyList()) },
                                                onRequestMapNetworkDrive = { openMapDriveDialog(null, null) }
                                            )
                                        }
                                    }

                                    else -> {
                                        FileViewportPane(
                                            state = state,
                                            visibleItems = visibleItems,
                                            selectedItems = selectedItems,
                                            isCompact = isCompact,
                                            actions = actions,
                                            onRequestRename = onRequestRenameItem,
                                            onRequestDelete = onRequestDeleteItem,
                                            onRequestProperties = onRequestPropertiesItem,
                                            onRequestCurrentDirProperties = {
                                                val dirFile = File(state.currentPath)
                                                val dirName = if (state.currentPath == "/") {
                                                    "根目录 (/)"
                                                } else {
                                                    dirFile.name.ifEmpty { state.currentPath }
                                                }
                                                dialogTargetItem = FileItemParcel(
                                                    name = dirName,
                                                    path = state.currentPath,
                                                    isDirectory = true,
                                                    size = 0L,
                                                    lastModified = if (state.isSmbPath) 0L else dirFile.lastModified(),
                                                    isHidden = dirName.startsWith(".")
                                                )
                                                activeDialog = ActiveDialog.PROPERTIES
                                            },
                                            onRequestNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                                            onRequestNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                                            onRequestShareCurrentDir = {
                                                if (!state.isSmbPath) {
                                                    openShareDialog(state.currentPath, emptyList())
                                                }
                                            },
                                            onRequestMapNetworkDrive = { openMapDriveDialog(null, null) }
                                        )
                                    }
                                }
                            }

                            // 手机窄屏下的底部信息/预览窗格
                            if (isCompact && state.rightPaneMode != RightPaneMode.NONE && !state.isVirtualRoot) {
                                HorizontalDivider(color = win11.border, thickness = 1.dp)
                                RightInspectorPane(
                                    mode = state.rightPaneMode,
                                    selectedItems = selectedItems,
                                    onClose = { actions.setRightPaneMode(RightPaneMode.NONE) },
                                    onOpenWith = actions::onOpenWith,
                                    onSelectDefaultApp = actions::onSelectDefaultApp,
                                    onCopyPath = actions::copyPathToClipboard,
                                    loadPreviewFile = actions::loadPreviewFile,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                )
                            }
                        }

                        // 平板/桌面宽屏下的右侧详细信息/预览窗格（可收起为窄条，点击窄条重新展开）
                        if (!isCompact && state.rightPaneMode != RightPaneMode.NONE && !state.isVirtualRoot) {
                            VerticalDivider(color = win11.border, thickness = 1.dp)
                            if (rightPaneCollapsed) {
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .fillMaxHeight()
                                        .background(win11.contentSurfaceAlt)
                                        .clickable { rightPaneCollapsed = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ChevronRight,
                                            contentDescription = "展开预览窗格",
                                            tint = win11.accent,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(180f)
                                        )
                                        Text(
                                            text = "预览",
                                            fontSize = 11.sp,
                                            color = win11.textSecondary
                                        )
                                    }
                                }
                            } else {
                                RightInspectorPane(
                                    mode = state.rightPaneMode,
                                    selectedItems = selectedItems,
                                    onClose = { actions.setRightPaneMode(RightPaneMode.NONE) },
                                    onCollapse = { rightPaneCollapsed = true },
                                    onOpenWith = actions::onOpenWith,
                                    onSelectDefaultApp = actions::onSelectDefaultApp,
                                    onCopyPath = actions::copyPathToClipboard,
                                    loadPreviewFile = actions::loadPreviewFile,
                                    modifier = Modifier
                                        .width(270.dp)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }

                    // 手机窄屏滑出快速访问抽屉（淡入 + 自左滑入）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isCompact && compactDrawerOpen,
                        enter = fadeIn(tween(140, easing = LinearOutSlowInEasing)) +
                            slideInHorizontally(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                initialOffsetX = { -it }
                            ),
                        exit = fadeOut(tween(100, easing = FastOutLinearInEasing)) +
                            slideOutHorizontally(
                                animationSpec = tween(150, easing = FastOutLinearInEasing),
                                targetOffsetX = { -it }
                            ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f))
                                .clickable { compactDrawerOpen = false }
                        ) {
                            Row(modifier = Modifier.fillMaxHeight()) {
                                QuickAccessSidebar(
                                    entries = filteredQuickAccessEntries(state.folderOptions),
                                    volumes = state.storageVolumes,
                                    smbConnections = state.smbConnections,
                                    lanShareStatus = state.lanShareStatus,
                                    currentPath = state.currentPath,
                                    recentFolders = state.recentFolders,
                                    showRecentFiles = state.folderOptions.showRecentFiles,
                                    showNetwork = state.folderOptions.showNetwork,
                                    onSelectPath = { path ->
                                        compactDrawerOpen = false
                                        actions.navigateTo(path)
                                    },
                                    modifier = Modifier
                                        .width(248.dp)
                                        .clickable(enabled = false) {}
                                )
                                VerticalDivider(color = win11.border, thickness = 1.dp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = win11.border, thickness = 1.dp)

                // 5. 底部状态栏
                ExplorerStatusBar(
                    totalCount = when {
                        state.isThisPc -> state.storageVolumes.size
                        state.isNetwork -> state.smbConnections.size + state.discoveredHosts.size
                        else -> visibleItems.size
                    },
                    selectedItems = selectedItems,
                    isThisPc = state.isThisPc,
                    isNetwork = state.isNetwork,
                    lanShareStatus = state.lanShareStatus,
                    clipboard = state.clipboard,
                    shizukuState = state.shizukuState,
                    serverUid = state.serverUid,
                    isCompact = isCompact
                )
            }
        }
    }

    // 各类文件操作弹窗
    when (activeDialog) {
        ActiveDialog.NEW_FOLDER -> {
            TextInputDialog(
                title = "新建文件夹",
                label = "文件夹名称",
                initialValue = "新建文件夹",
                confirmText = "创建",
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onConfirm = { name ->
                    actions.createDirectory(name)
                }
            )
        }

        ActiveDialog.NEW_FILE -> {
            TextInputDialog(
                title = "新建空白文件",
                label = "文件名（含扩展名）",
                initialValue = "新建文本文档.txt",
                confirmText = "创建",
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onConfirm = { name ->
                    actions.createFile(name)
                }
            )
        }

        ActiveDialog.RENAME -> {
            val item = dialogTargetItem
            if (item != null) {
                TextInputDialog(
                    title = "重命名",
                    label = "新名称",
                    initialValue = item.name,
                    confirmText = "确定",
                    onDismiss = { activeDialog = ActiveDialog.NONE },
                    onConfirm = { newName ->
                        actions.renameItem(item, newName)
                    }
                )
            }
        }

        ActiveDialog.DELETE_CONFIRM -> {
            DeleteConfirmDialog(
                selectedItems = selectedItems,
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onConfirm = {
                    actions.deleteSelected()
                }
            )
        }

        ActiveDialog.PROPERTIES -> {
            val item = dialogTargetItem
            if (item != null) {
                val summary = if (item.isDirectory && item.path == state.currentPath) {
                    val dirs = state.items.count { it.isDirectory }
                    val files = state.items.count { !it.isDirectory }
                    "$dirs 个文件夹，$files 个文件"
                } else {
                    null
                }
                PropertiesDialog(
                    item = item,
                    onDismiss = { activeDialog = ActiveDialog.NONE },
                    onCopyPath = actions::copyPathToClipboard,
                    folderSummary = summary
                )
            }
        }

        ActiveDialog.MAP_NETWORK_DRIVE -> {
            MapNetworkDriveDialog(
                initialConnection = editingSmbConnection,
                prefillHost = prefillSmbHost,
                onDismiss = {
                    activeDialog = ActiveDialog.NONE
                    editingSmbConnection = null
                    prefillSmbHost = null
                },
                onTestConnection = actions::testSmbConnection,
                onSaveConnection = { cfg ->
                    actions.saveSmbConnection(cfg)
                }
            )
        }

        ActiveDialog.SHARE_DIALOG -> {
            FileSharingDialog(
                targetPath = shareTargetDir,
                selectedItems = shareTargetItems,
                lanShareStatus = state.lanShareStatus,
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onStartLanShare = { cfg -> actions.startLanShare(cfg) },
                onStopLanShare = { actions.stopLanShare() },
                onSystemShare = { files ->
                    actions.shareViaSystem(files)
                },
                onCopyText = actions::copyPathToClipboard
            )
        }

        ActiveDialog.COMPRESS_ARCHIVE -> {
            val targets = selectedItems
            if (targets.isNotEmpty()) {
                CompressArchiveDialog(
                    selectedCount = targets.size,
                    initialBaseName = ArchiveManager.defaultArchiveBaseName(targets, state.currentPath),
                    onDismiss = { activeDialog = ActiveDialog.NONE },
                    onConfirm = { name, format ->
                        actions.compressSelected(name, format)
                    }
                )
            }
        }

        ActiveDialog.EXTRACT_ARCHIVE -> {
            val item = dialogTargetItem
            if (item != null && ArchiveFormat.fromFileName(item.name) != null) {
                val defaultFolder = item.name.substringBeforeLast('.', item.name).ifBlank { "解压文件" }
                TextInputDialog(
                    title = "解压压缩包",
                    label = "目标文件夹名称",
                    initialValue = defaultFolder,
                    confirmText = "解压",
                    message = "将“${item.name}”解压到当前目录下的该文件夹中。",
                    onDismiss = {
                        activeDialog = ActiveDialog.NONE
                        dialogTargetItem = null
                    },
                    onConfirm = { name ->
                        actions.extractArchive(item, name)
                    }
                )
            }
        }

        ActiveDialog.EJECT_VOLUME -> {
            val vol = ejectTargetVolume
            if (vol != null) {
                EjectVolumeConfirmDialog(
                    volume = vol,
                    onDismiss = {
                        activeDialog = ActiveDialog.NONE
                        ejectTargetVolume = null
                    },
                    onConfirm = {
                        actions.ejectVolume(vol)
                    }
                )
            }
        }

        ActiveDialog.FONT_SETTINGS -> {
            FontSettingsDialog(
                manager = fontSettingsManager,
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onApplied = onFontSettingsApplied
            )
        }

        ActiveDialog.FOLDER_OPTIONS -> {
            FolderOptionsDialog(
                options = state.folderOptions,
                onDismiss = { activeDialog = ActiveDialog.NONE },
                onApply = { options -> actions.updateFolderOptions(options) },
                onApplyViewToFolders = { actions.applyViewToAllFolders() },
                onResetFolders = { actions.resetFolderViews() },
                onClearHistory = { actions.clearExplorerHistory() }
            )
        }

        ActiveDialog.NONE -> Unit
    }
}

@Composable
private fun ShizukuStatusBanner(
    shizukuState: ShizukuConnectionState,
    hasAllFilesAccess: Boolean,
    onRequestPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val (bg, accent, message, primaryLabel, primaryAction) = when (shizukuState) {
        ShizukuConnectionState.NOT_RUNNING -> {
            if (hasAllFilesAccess) return
            BannerSpec(
                bg = Win11WarningAmber.copy(alpha = 0.12f),
                accent = Win11WarningAmber,
                message = "未授予「所有文件访问权限」且 Shizuku 服务未运行，部分目录无法浏览。",
                primaryLabel = "打开 Shizuku",
                primaryAction = onOpenShizuku
            )
        }

        ShizukuConnectionState.PERMISSION_REQUIRED -> BannerSpec(
            bg = Win11DocBlue.copy(alpha = 0.12f),
            accent = Win11DocBlue,
            message = "需要 Shizuku 授权以读写 /Android/data、/Android/obb 及外置存储卷。",
            primaryLabel = "立即授权",
            primaryAction = onRequestPermission
        )

        ShizukuConnectionState.BINDING,
        ShizukuConnectionState.CONNECTED -> return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = AppIcons.Shield,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = LocalWin11Colors.current.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (shizukuState == ShizukuConnectionState.NOT_RUNNING) {
            OutlinedButton(
                onClick = onRequestAllFilesAccess,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text("授予所有文件访问权限", fontSize = 12.sp, maxLines = 1)
            }
        }
        TextButton(
            onClick = onRefresh,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text("检测", fontSize = 12.sp)
        }
        Button(
            onClick = primaryAction,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(4.dp)
        ) {
            Text(primaryLabel, fontSize = 12.sp, maxLines = 1)
        }
    }
}

private data class BannerSpec(
    val bg: Color,
    val accent: Color,
    val message: String,
    val primaryLabel: String,
    val primaryAction: () -> Unit
)

@Composable
private fun CommandToolbar(
    state: ExplorerUiState,
    hasSelection: Boolean,
    hasSingleSelection: Boolean,
    canPaste: Boolean,
    isCompact: Boolean,
    onToggleSidebar: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onCompress: () -> Unit,
    onSelectAll: () -> Unit,
    onRefresh: () -> Unit,
    onShowProperties: () -> Unit,
    onOpenMapNetworkDrive: () -> Unit,
    onOpenFontSettings: () -> Unit,
    onOpenFolderOptions: () -> Unit,
    actions: WinExplorerActions
) {
    val win11 = LocalWin11Colors.current
    var newMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var groupBySubMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var showSubMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.toolbarBackground)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ToolbarIconButton(
            icon = Icons.Default.Menu,
            label = if (isCompact) "导航" else null,
            tooltip = "切换导航窗格",
            enabled = true,
            onClick = onToggleSidebar
        )

        ToolbarDivider()

        Box {
            ToolbarIconButton(
                icon = Icons.Default.Add,
                label = "新建",
                tooltip = "新建文件夹或文件",
                enabled = !state.isVirtualRoot,
                tint = if (!state.isVirtualRoot) win11.accent else null,
                trailingChevron = true,
                onClick = { newMenuExpanded = true }
            )
            DropdownMenu(
                expanded = newMenuExpanded,
                onDismissRequest = { newMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("新建文件夹") },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_folder),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        onNewFolder()
                    }
                )
                DropdownMenuItem(
                    text = { Text("新建空白文件") },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_text),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        onNewFile()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                DropdownMenuItem(
                    text = { Text(OfficeDocType.WORD.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_word),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.WORD)
                    }
                )
                DropdownMenuItem(
                    text = { Text(OfficeDocType.PPT.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_ppt),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.PPT)
                    }
                )
                DropdownMenuItem(
                    text = { Text(OfficeDocType.EXCEL.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_excel),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.EXCEL)
                    }
                )
            }
        }

        ToolbarDivider()

        ToolbarIconButton(
            icon = AppIcons.ContentCut,
            label = null,
            tooltip = "剪切 (Ctrl+X)",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCut
        )
        ToolbarIconButton(
            icon = AppIcons.ContentCopy,
            label = null,
            tooltip = "复制 (Ctrl+C)",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCopy
        )
        ToolbarIconButton(
            icon = AppIcons.ContentPaste,
            label = null,
            tooltip = "粘贴 (Ctrl+V)",
            enabled = canPaste,
            onClick = onPaste
        )
        ToolbarIconButton(
            icon = AppIcons.DriveFileRenameOutline,
            label = null,
            tooltip = "重命名 (F2)",
            enabled = hasSingleSelection && !state.isVirtualRoot,
            onClick = onRename
        )
        ToolbarIconButton(
            icon = Icons.Default.Share,
            label = if (state.lanShareStatus.isRunning && !isCompact) "共享中" else null,
            tooltip = "文件共享（局域网 / Windows 挂载 / 系统分享）",
            enabled = true,
            tint = if (state.lanShareStatus.isRunning) Win11SuccessGreen else null,
            onClick = onShare
        )
        ToolbarIconButton(
            icon = AppIcons.DeleteOutline,
            label = null,
            tooltip = "删除 (Delete)",
            enabled = hasSelection && !state.isVirtualRoot,
            tint = if (hasSelection && !state.isVirtualRoot) Win11DangerRed else null,
            onClick = onDelete
        )
        ToolbarIconButton(
            icon = AppIcons.Archive,
            label = null,
            tooltip = "压缩为 ZIP",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCompress
        )

        ToolbarDivider()

        // 排序菜单（Windows 11 风格，含分组依据子菜单）
        Box {
            ToolbarIconButton(
                icon = AppIcons.Sort,
                label = "排序",
                tooltip = "排序与分组方式",
                enabled = !state.isVirtualRoot,
                trailingChevron = true,
                onClick = {
                    groupBySubMenuExpanded = false
                    sortMenuExpanded = true
                }
            )
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = {
                    groupBySubMenuExpanded = false
                    sortMenuExpanded = false
                }
            ) {
                SortColumn.entries.forEach { col ->
                    val selected = state.sortColumn == col
                    DropdownMenuItem(
                        text = { Text(col.label) },
                        leadingIcon = { ActiveDotIcon(selected) },
                        onClick = {
                            sortMenuExpanded = false
                            actions.setSort(col, state.sortOrder)
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("递增") },
                    leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.ASCENDING) },
                    onClick = {
                        sortMenuExpanded = false
                        actions.setSort(state.sortColumn, SortOrder.ASCENDING)
                    }
                )
                DropdownMenuItem(
                    text = { Text("递减") },
                    leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.DESCENDING) },
                    onClick = {
                        sortMenuExpanded = false
                        actions.setSort(state.sortColumn, SortOrder.DESCENDING)
                    }
                )
                HorizontalDivider()
                Box {
                    DropdownMenuItem(
                        text = { Text("分组依据") },
                        trailingIcon = {
                            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = { groupBySubMenuExpanded = !groupBySubMenuExpanded }
                    )
                    DropdownMenu(
                        expanded = groupBySubMenuExpanded,
                        onDismissRequest = { groupBySubMenuExpanded = false },
                        submenu = true
                    ) {
                        GroupByColumn.entries.forEach { col ->
                            DropdownMenuItem(
                                text = { Text(col.label) },
                                leadingIcon = { ActiveDotIcon(state.groupBy == col) },
                                onClick = {
                                    actions.setGroupBy(col)
                                    groupBySubMenuExpanded = false
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // 查看菜单（1:1 复刻 Windows 11 查看 + 窗格 + 显示二级菜单）
        Box {
            ToolbarIconButton(
                icon = AppIcons.ViewList,
                label = "查看",
                tooltip = "查看方式与显示选项",
                enabled = true,
                trailingChevron = true,
                onClick = {
                    showSubMenuExpanded = false
                    viewMenuExpanded = true
                }
            )
            DropdownMenu(
                expanded = viewMenuExpanded,
                onDismissRequest = {
                    showSubMenuExpanded = false
                    viewMenuExpanded = false
                }
            ) {
                ViewMode.entries.forEach { mode ->
                    val isCurrent = state.viewMode == mode
                    DropdownMenuItem(
                        text = { Text(mode.label, fontSize = 13.sp) },
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(isCurrent)
                                Icon(
                                    imageVector = viewModeIcon(mode),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            actions.setViewMode(mode)
                            viewMenuExpanded = false
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                DropdownMenuItem(
                    text = { Text("详细信息窗格", fontSize = 13.sp) },
                    leadingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActiveDotIcon(state.rightPaneMode == RightPaneMode.DETAILS)
                            Icon(AppIcons.ViewSidebar, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        val next = if (state.rightPaneMode == RightPaneMode.DETAILS) RightPaneMode.NONE else RightPaneMode.DETAILS
                        actions.setRightPaneMode(next)
                        viewMenuExpanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("预览窗格", fontSize = 13.sp) },
                    leadingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActiveDotIcon(state.rightPaneMode == RightPaneMode.PREVIEW)
                            Icon(AppIcons.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        val next = if (state.rightPaneMode == RightPaneMode.PREVIEW) RightPaneMode.NONE else RightPaneMode.PREVIEW
                        actions.setRightPaneMode(next)
                        viewMenuExpanded = false
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                // “显示 >” 项 + 级联子菜单
                Box {
                    DropdownMenuItem(
                        text = { Text("显示", fontSize = 13.sp) },
                        trailingIcon = {
                            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = { showSubMenuExpanded = !showSubMenuExpanded }
                    )
                    DropdownMenu(
                        expanded = showSubMenuExpanded,
                        onDismissRequest = { showSubMenuExpanded = false },
                        submenu = true
                    ) {
                        ShowSubMenuItem(
                            label = "导航窗格",
                            checked = state.isSidebarVisible,
                            icon = AppIcons.ViewSidebar,
                            onClick = {
                                actions.toggleSidebar()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "紧凑视图",
                            checked = state.isCompactView,
                            icon = AppIcons.ViewCompact,
                            onClick = {
                                actions.toggleCompactView()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "项目复选框",
                            checked = state.showItemCheckBoxes,
                            icon = AppIcons.CheckBox,
                            onClick = {
                                actions.toggleItemCheckBoxes()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "文件扩展名",
                            checked = state.showFileExtensions,
                            icon = AppIcons.Description,
                            onClick = {
                                actions.toggleFileExtensions()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "隐藏的项目",
                            checked = state.showHiddenFiles,
                            icon = AppIcons.Visibility,
                            onClick = {
                                actions.toggleHiddenFiles()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // “...” 更多菜单（Windows 风格向下滑出浮层）
        var moreAnchorBounds by remember { mutableStateOf<androidx.compose.ui.unit.IntRect?>(null) }
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                moreAnchorBounds = androidx.compose.ui.unit.IntRect(
                    left = rect.left.roundToInt(),
                    top = rect.top.roundToInt(),
                    right = rect.right.roundToInt(),
                    bottom = rect.bottom.roundToInt()
                )
            }
        ) {
            ToolbarIconButton(
                icon = AppIcons.MoreHoriz,
                label = null,
                tooltip = "更多操作",
                enabled = true,
                onClick = { moreMenuExpanded = true }
            )
            Win11FlyoutMenu(
                expanded = moreMenuExpanded,
                onDismissRequest = { moreMenuExpanded = false },
                anchorBounds = moreAnchorBounds
            ) {
                Win11FlyoutMenuItem(
                    text = "映射网络驱动器...",
                    leadingIcon = {
                        Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenMapNetworkDrive()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "打开“网络”视图",
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_network),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        moreMenuExpanded = false
                        actions.navigateTo(ExplorerUiState.NETWORK_PATH)
                    }
                )
                Win11FlyoutDivider()
                Win11FlyoutMenuItem(
                    text = "全选 (Ctrl+A)",
                    enabled = !state.isVirtualRoot,
                    leadingIcon = {
                        Icon(AppIcons.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onSelectAll()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "刷新 (F5)",
                    leadingIcon = {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onRefresh()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "属性",
                    enabled = hasSingleSelection && !state.isVirtualRoot,
                    leadingIcon = {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onShowProperties()
                    }
                )
                Win11FlyoutDivider()
                Win11FlyoutMenuItem(
                    text = "字体设置...",
                    leadingIcon = {
                        Icon(AppIcons.TextFormat, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenFontSettings()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "文件夹选项...",
                    leadingIcon = {
                        Icon(AppIcons.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenFolderOptions()
                    }
                )
            }
        }
    }
}

@Composable
private fun ActiveDotIcon(active: Boolean) {
    Box(
        modifier = Modifier.size(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(LocalWin11Colors.current.textPrimary)
            )
        }
    }
}

@Composable
private fun ShowSubMenuItem(
    label: String,
    checked: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 13.sp) },
        leadingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
        onClick = onClick
    )
}

private fun viewModeIcon(mode: ViewMode): ImageVector = when (mode) {
    ViewMode.EXTRA_LARGE_ICONS, ViewMode.LARGE_ICONS -> AppIcons.GridView
    ViewMode.MEDIUM_ICONS -> AppIcons.ViewModule
    ViewMode.SMALL_ICONS -> AppIcons.Apps
    ViewMode.LIST -> Icons.AutoMirrored.Filled.List
    ViewMode.DETAILS -> AppIcons.TableRows
    ViewMode.TILES -> AppIcons.ViewAgenda
    ViewMode.CONTENT -> AppIcons.ViewList
}

@Composable
private fun ToolbarDivider() {
    VerticalDivider(
        modifier = Modifier
            .height(20.dp)
            .padding(horizontal = 2.dp),
        color = LocalWin11Colors.current.border
    )
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    label: String?,
    tooltip: String,
    enabled: Boolean,
    tint: Color? = null,
    trailingChevron: Boolean = false,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bgColor = if (hovered && enabled) win11.hoverFill else Color.Transparent
    val contentColor = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.4f)
        tint != null -> tint
        else -> win11.textPrimary
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .hoverable(interactionSource)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tooltip,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        if (!label.isNullOrEmpty()) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = contentColor,
                maxLines = 1
            )
        }
        if (trailingChevron) {
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun AddressNavigationBar(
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
    onSearchQueryChange: (String) -> Unit
) {
    val win11 = LocalWin11Colors.current
    val textFocusListener = LocalTextInputFocusListener.current
    var isEditingPath by remember { mutableStateOf(false) }
    var pathDraft by remember(currentPath) { mutableStateOf(currentPath) }
    var searchExpanded by remember { mutableStateOf(false) }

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
                                .onFocusChanged { textFocusListener?.invoke(it.isFocused) }
                                .onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                                        isEditingPath = false
                                        textFocusListener?.invoke(false)
                                        true
                                    } else false
                                }
                        )
                        IconButton(
                            onClick = { isEditingPath = false },
                            modifier = Modifier.size(24.dp)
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
                        onSwitchToEdit = {
                            pathDraft = if (currentPath == ExplorerUiState.THIS_PC_PATH || currentPath == ExplorerUiState.NETWORK_PATH) {
                                "/storage/emulated/0"
                            } else {
                                currentPath
                            }
                            isEditingPath = true
                        }
                    )
                }
            }

            if (!isCompact) {
                SearchInputBox(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    modifier = Modifier.width(190.dp)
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
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NavActionIcon(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(36.dp)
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
private fun BreadcrumbAddressContent(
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

        IconButton(
            onClick = onSwitchToEdit,
            modifier = Modifier.size(26.dp)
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

private fun buildBreadcrumbs(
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
private fun SearchInputBox(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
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

@Composable
private fun QuickAccessSidebar(
    entries: List<QuickAccessEntry>,
    volumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig>,
    lanShareStatus: LanShareStatus,
    currentPath: String,
    onSelectPath: (String) -> Unit,
    modifier: Modifier = Modifier,
    recentFolders: List<String> = emptyList(),
    showRecentFiles: Boolean = true,
    showNetwork: Boolean = true
) {
    val win11 = LocalWin11Colors.current
    val externalVolumes = volumes.filter { !it.isPrimary }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(win11.sidebarBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "快速访问",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )

        entries.forEach { entry ->
            val selected = currentPath.trimEnd('/') == entry.path.trimEnd('/') ||
                (entry.path == "/" && currentPath == "/")
            val iconRes = when (entry.iconKey) {
                "this_pc" -> R.drawable.win11_ic_this_pc
                "home" -> R.drawable.win11_ic_drive_primary
                "android_data", "android_obb" -> R.drawable.win11_ic_folder_android
                "download" -> R.drawable.win11_ic_folder_downloads
                "pictures" -> R.drawable.win11_ic_folder_pictures
                "documents" -> R.drawable.win11_ic_folder_documents
                else -> R.drawable.win11_ic_drive_root
            }
            SidebarNavItem(
                label = entry.label,
                iconRes = iconRes,
                selected = selected,
                onClick = { onSelectPath(entry.path) }
            )
        }

        if (externalVolumes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "外置设备 (${externalVolumes.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            externalVolumes.forEach { vol ->
                val selected = currentPath.trimEnd('/') == vol.path.trimEnd('/')
                val lower = vol.label.lowercase().replace(" ", "")
                val iconRes = if ("usb" in lower || "u盘" in lower || "otg" in lower) {
                    R.drawable.win11_ic_drive_usb
                } else {
                    R.drawable.win11_ic_drive_removable
                }
                SidebarNavItem(
                    label = vol.label,
                    iconRes = iconRes,
                    selected = selected,
                    onClick = { onSelectPath(vol.path) }
                )
            }
        }

        if (showRecentFiles && recentFolders.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "最近访问",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            recentFolders.take(6).forEach { path ->
                val selected = currentPath.trimEnd('/') == path.trimEnd('/')
                val label = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
                SidebarNavItem(
                    label = label,
                    iconRes = R.drawable.win11_ic_folder_documents,
                    selected = selected,
                    onClick = { onSelectPath(path) }
                )
            }
        }

        // Windows 11 风格“网络”分支（网络首页 + 已映射 SMB 驱动器 + 本机共享状态）
        if (showNetwork) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "网络与共享",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            SidebarNavItem(
                label = if (lanShareStatus.isRunning) "网络 (共享中)" else "网络",
                iconRes = R.drawable.win11_ic_network,
                selected = currentPath == ExplorerUiState.NETWORK_PATH,
                onClick = { onSelectPath(ExplorerUiState.NETWORK_PATH) }
            )
            smbConnections.forEach { conn ->
                val selected = currentPath.startsWith("${ExplorerUiState.SMB_PREFIX}${conn.id}/")
                SidebarNavItem(
                    label = "${conn.displayName} (${conn.driveLetter})",
                    iconRes = R.drawable.win11_ic_network_drive,
                    selected = selected,
                    onClick = { onSelectPath(conn.rootSmbPath) }
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> win11.selectionFill
        hovered -> win11.hoverFill
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .hoverable(interactionSource)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(win11.accent)
            )
        }
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = win11.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FileViewportPane(
    state: ExplorerUiState,
    visibleItems: List<FileItemParcel>,
    selectedItems: List<FileItemParcel>,
    isCompact: Boolean,
    actions: WinExplorerActions,
    onRequestRename: (FileItemParcel) -> Unit,
    onRequestDelete: (FileItemParcel) -> Unit,
    onRequestProperties: (FileItemParcel) -> Unit,
    onRequestCurrentDirProperties: () -> Unit,
    onRequestNewFolder: () -> Unit,
    onRequestNewFile: () -> Unit,
    onRequestShareCurrentDir: () -> Unit,
    onRequestMapNetworkDrive: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val localFocusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    var blankContextMenuExpanded by remember { mutableStateOf(false) }
    var blankMenuAnchor by remember { mutableStateOf(IntOffset.Zero) }

    val openBlankMenuAt: (Offset) -> Unit = { pos ->
        blankMenuAnchor = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
        blankContextMenuExpanded = true
    }

    val currentRequestShare by rememberUpdatedState(LocalRequestShare.current)
    val currentSelectedItems by rememberUpdatedState(selectedItems)
    val currentPathState by rememberUpdatedState(state.currentPath)
    val onShareItem: (FileItemParcel) -> Unit = remember {
        { item ->
            val selected = currentSelectedItems
            val targets = if (selected.any { it.path == item.path }) {
                selected
            } else {
                listOf(item)
            }
            currentRequestShare(currentPathState, targets)
        }
    }

    val density = LocalDensity.current
    val appContext = LocalContext.current.applicationContext
    val columnStore = remember(appContext) { DetailsColumnStore(appContext) }
    var visibleColumnSet by remember { mutableStateOf(columnStore.loadVisibleColumns()) }
    var savedFractions by remember { mutableStateOf(columnStore.loadFractions()) }
    var showColumnChooser by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(win11.contentSurface)
    ) {
        val effectiveColumns = remember(visibleColumnSet, isCompact) {
            val base = SortColumn.entries.filter { it in visibleColumnSet }
            val filtered = if (isCompact) base.filter { it != SortColumn.TYPE } else base
            when {
                filtered.isEmpty() -> listOf(SortColumn.NAME)
                SortColumn.NAME in filtered -> filtered
                else -> listOf(SortColumn.NAME) + filtered
            }
        }
        val handleCount = (effectiveColumns.size - 1).coerceAtLeast(0)
        val extraBeforeColumns = (if (state.showItemCheckBoxes) 34.dp else 0.dp) + 28.dp + COLUMN_HANDLE_WIDTH * handleCount
        val columnsTotalDp = (maxWidth - 16.dp - extraBeforeColumns).coerceAtLeast(120.dp)
        val columnsTotalPx = with(density) { columnsTotalDp.toPx() }
        val minWidthsPx = COLUMN_MIN_WIDTHS.mapValues { with(density) { it.value.toPx() } }
        val visibleFractions = remember(savedFractions, effectiveColumns) {
            normalizedVisibleFractions(savedFractions, effectiveColumns)
        }

        // 布局用列宽比例：拖拽时直接吸附跟随手指；适配列宽、列显隐切换时做平滑过渡
        val layoutFractions = remember {
            val stored = columnStore.loadFractions()
            mutableStateMapOf<SortColumn, Float>().apply {
                SortColumn.entries.forEach { col ->
                    put(col, stored[col] ?: DetailsColumnStore.DEFAULT_FRACTIONS.getValue(col))
                }
            }
        }
        val columnAnimScope = rememberCoroutineScope()
        var columnAnimJob by remember { mutableStateOf<Job?>(null) }
        var layoutFractionsInitialized by remember { mutableStateOf(false) }

        fun snapColumnFractions(target: Map<SortColumn, Float>) {
            columnAnimJob?.cancel()
            columnAnimJob = null
            SortColumn.entries.forEach { col ->
                layoutFractions[col] = if (col in effectiveColumns) target[col] ?: 0f else 0f
            }
        }

        fun animateColumnFractions(target: Map<SortColumn, Float>) {
            columnAnimJob?.cancel()
            val starts = SortColumn.entries.associateWith { col ->
                layoutFractions[col] ?: DetailsColumnStore.DEFAULT_FRACTIONS.getValue(col)
            }
            val goals = SortColumn.entries.associateWith { col ->
                if (col in effectiveColumns) target[col] ?: 0f else 0f
            }
            columnAnimJob = columnAnimScope.launch {
                coroutineScope {
                    SortColumn.entries.forEach { col ->
                        val start = starts.getValue(col)
                        val goal = goals.getValue(col)
                        if (kotlin.math.abs(goal - start) < 0.0005f) {
                            layoutFractions[col] = goal
                        } else {
                            launch {
                                animate(
                                    initialValue = start,
                                    targetValue = goal,
                                    animationSpec = tween(durationMillis = 240, easing = ColumnFitEasing)
                                ) { value, _ ->
                                    layoutFractions[col] = value
                                }
                            }
                        }
                    }
                }
            }
        }

        LaunchedEffect(effectiveColumns) {
            val target = normalizedVisibleFractions(savedFractions, effectiveColumns)
            if (!layoutFractionsInitialized) {
                layoutFractionsInitialized = true
                snapColumnFractions(target)
            } else {
                animateColumnFractions(target)
            }
        }

        val animatedFractions = effectiveColumns.associateWith { col ->
            layoutFractions[col] ?: (visibleFractions[col] ?: 0f)
        }
        val animatedFractionSum = animatedFractions.values.sum().takeIf { it > 0f } ?: 1f
        val columnWidthsDp: Map<SortColumn, androidx.compose.ui.unit.Dp> =
            animatedFractions.mapValues { (_, f) ->
                with(density) { ((f / animatedFractionSum) * columnsTotalPx).toDp() }
            }

        fun applyResize(left: SortColumn, right: SortColumn, deltaPx: Float) {
            val frac = normalizedVisibleFractions(savedFractions, effectiveColumns)
            val leftW = columnsTotalPx * frac.getValue(left)
            val rightW = columnsTotalPx * frac.getValue(right)
            val minL = minWidthsPx.getValue(left)
            val minR = minWidthsPx.getValue(right)
            val delta = deltaPx.coerceIn(minL - leftW, rightW - minR)
            if (kotlin.math.abs(delta) < 0.01f) return
            val updated = frac.toMutableMap()
            updated[left] = (leftW + delta) / columnsTotalPx
            updated[right] = (rightW - delta) / columnsTotalPx
            val merged = savedFractions.toMutableMap()
            merged.putAll(updated)
            savedFractions = merged
            snapColumnFractions(updated)
        }

        fun commitFractions() {
            columnStore.saveFractions(savedFractions)
        }

        fun fitColumn(col: SortColumn) {
            if (col !in effectiveColumns) return
            val fitted = computeFittedColumnPx(col, visibleItems, state.showFileExtensions, isCompact, density)
            val currentPx = normalizedVisibleFractions(savedFractions, effectiveColumns)
                .mapValues { (_, f) -> f * columnsTotalPx }
            val others = effectiveColumns.filter { it != col }
            val sumMinOthers = others.sumOf { (minWidthsPx[it] ?: 0f).toDouble() }.toFloat()
            val maxTarget = (columnsTotalPx - sumMinOthers).coerceAtLeast(minWidthsPx.getValue(col))
            val target = fitted.coerceIn(minWidthsPx.getValue(col), maxTarget)
            val remaining = (columnsTotalPx - target).coerceAtLeast(0f)
            val newWidths = mutableMapOf<SortColumn, Float>()
            newWidths[col] = target
            others.forEach { c -> newWidths[c] = (minWidthsPx[c] ?: 0f).coerceAtMost(remaining) }
            val usedByOthers = others.sumOf { (newWidths[it] ?: 0f).toDouble() }.toFloat()
            val leftover = (remaining - usedByOthers).coerceAtLeast(0f)
            val currentOtherSum = others.sumOf { (currentPx[it] ?: 0f).toDouble() }.toFloat()
            if (leftover > 0f && others.isNotEmpty()) {
                if (currentOtherSum > 0f) {
                    others.forEach { c ->
                        newWidths[c] = newWidths.getValue(c) + leftover * (currentPx[c] ?: 0f) / currentOtherSum
                    }
                } else {
                    others.forEach { c -> newWidths[c] = newWidths.getValue(c) + leftover / others.size }
                }
            }
            val sum = newWidths.values.sum().takeIf { it > 0f } ?: 1f
            val normalized = newWidths.mapValues { (_, v) -> v / sum }
            val merged = savedFractions.toMutableMap()
            merged.putAll(normalized)
            savedFractions = merged
            columnStore.saveFractions(merged)
            animateColumnFractions(normalized)
        }

        fun fitAllColumns() {
            val desired = effectiveColumns.associateWith { col ->
                computeFittedColumnPx(col, visibleItems, state.showFileExtensions, isCompact, density)
            }
            val result = distributeFractions(desired, minWidthsPx, columnsTotalPx)
            if (result.isEmpty()) return
            val merged = savedFractions.toMutableMap()
            merged.putAll(result)
            savedFractions = merged
            columnStore.saveFractions(merged)
            animateColumnFractions(result)
        }

        fun toggleColumn(col: SortColumn) {
            if (col == SortColumn.NAME) return
            val next = if (col in visibleColumnSet) visibleColumnSet - col else visibleColumnSet + col
            visibleColumnSet = next
            columnStore.saveVisibleColumns(next)
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        if (state.viewMode == ViewMode.DETAILS) {
            DetailsHeaderRow(
                sortColumn = state.sortColumn,
                sortOrder = state.sortOrder,
                showCheckBoxSpacer = state.showItemCheckBoxes,
                columns = effectiveColumns,
                columnWidths = columnWidthsDp,
                visibleColumns = visibleColumnSet + SortColumn.NAME,
                onSortClick = actions::onSortHeaderClick,
                onResize = { left, right, delta -> applyResize(left, right, delta) },
                onResizeEnd = { commitFractions() },
                onFitColumn = { col -> fitColumn(col) },
                onFitAll = { fitAllColumns() },
                onToggleColumn = { col -> toggleColumn(col) },
                onShowColumnChooser = { showColumnChooser = true }
            )
            HorizontalDivider(color = win11.border, thickness = 1.dp)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .blankAreaPointerHandling(
                    key = state.currentPath,
                    onBlankTap = {
                        localFocusManager.clearFocus()
                        actions.clearSelection()
                    },
                    onBlankContextMenu = openBlankMenuAt
                )
        ) {
            when {
                state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = win11.accent
                            )
                            Text("正在读取目录...", fontSize = 13.sp, color = win11.textSecondary)
                        }
                    }
                }

                state.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Shield,
                                contentDescription = null,
                                tint = Win11WarningAmber,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = state.errorMessage,
                                color = win11.textPrimary,
                                fontSize = 14.sp
                            )
                            val normErrPath = state.currentPath.trimEnd('/')
                            val isExternalErrPath = !state.isSmbPath && (
                                normErrPath.startsWith("/mnt/media_rw/") ||
                                    normErrPath.startsWith("/mnt/pass_through/") ||
                                    normErrPath.startsWith("/mnt/user/0/") ||
                                    (normErrPath.startsWith("/storage/") &&
                                        !normErrPath.startsWith("/storage/emulated") &&
                                        normErrPath != "/storage/self") ||
                                    state.storageVolumes.any { !it.isPrimary && (normErrPath == it.path.trimEnd('/') || normErrPath.startsWith("${it.path.trimEnd('/')}/")) }
                                )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = actions::refresh) { Text("重试") }
                                if (isExternalErrPath) {
                                    Button(onClick = { actions.requestSafAccess(state.currentPath) }) {
                                        Text("授权访问外置设备 (SAF)")
                                    }
                                }
                                if (!state.hasAllFilesAccess && !state.isSmbPath) {
                                    OutlinedButton(onClick = actions::requestAllFilesAccess) {
                                        Text("授予所有文件访问权限")
                                    }
                                }
                                when (state.shizukuState) {
                                    ShizukuConnectionState.PERMISSION_REQUIRED -> {
                                        OutlinedButton(onClick = actions::requestShizukuPermission) {
                                            Text("授权 Shizuku")
                                        }
                                    }
                                    ShizukuConnectionState.NOT_RUNNING -> {
                                        OutlinedButton(onClick = actions::openShizukuApp) {
                                            Text("打开 Shizuku")
                                        }
                                    }
                                    ShizukuConnectionState.BINDING,
                                    ShizukuConnectionState.CONNECTED -> Unit
                                }
                            }
                        }
                    }
                }

                visibleItems.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.searchQuery.isNotBlank()) "未找到匹配的文件" else "此文件夹为空（右键或长按空白处可新建/粘贴）",
                            color = win11.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                else -> {
                    val cutPaths = remember(state.clipboard) {
                        if (state.clipboard.mode == ClipboardMode.CUT) {
                            state.clipboard.items.mapTo(HashSet(state.clipboard.items.size)) { it.path }
                        } else {
                            emptySet()
                        }
                    }
                    val groups = remember(visibleItems, state.groupBy) {
                        groupFileItems(visibleItems, state.groupBy)
                    }
                    val isCompactView = state.isCompactView
                    val showItemCheckBoxes = state.showItemCheckBoxes
                    val showFileExtensions = state.showFileExtensions
                    val isSmbPath = state.isSmbPath
                    val pasteCount = state.clipboard.items.size
                    val currentPath = state.currentPath

                    when (state.viewMode) {
                        ViewMode.DETAILS, ViewMode.CONTENT -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = {
                                            if (state.viewMode == ViewMode.DETAILS) "detail_row" else "content_row"
                                        }
                                    ) { item ->
                                        if (state.viewMode == ViewMode.DETAILS) {
                                            FileDetailRow(
                                                item = item,
                                                columns = effectiveColumns,
                                                columnWidths = columnWidthsDp,
                                                isCompactView = isCompactView,
                                                showItemCheckBoxes = showItemCheckBoxes,
                                                showFileExtensions = showFileExtensions,
                                                isSmbPath = isSmbPath,
                                                pasteCount = pasteCount,
                                                currentPath = currentPath,
                                                isSelected = item.path in state.selectedPaths,
                                                isCutDimmed = item.path in cutPaths,
                                                isCompact = isCompact,
                                                actions = actions,
                                                onRequestRename = onRequestRename,
                                                onRequestDelete = onRequestDelete,
                                                onRequestProperties = onRequestProperties,
                                                onShareItem = onShareItem
                                            )
                                        } else {
                                            FileContentRow(
                                                item = item,
                                                showItemCheckBoxes = showItemCheckBoxes,
                                                showFileExtensions = showFileExtensions,
                                                isSmbPath = isSmbPath,
                                                pasteCount = pasteCount,
                                                currentPath = currentPath,
                                                isSelected = item.path in state.selectedPaths,
                                                isCutDimmed = item.path in cutPaths,
                                                actions = actions,
                                                onRequestRename = onRequestRename,
                                                onRequestDelete = onRequestDelete,
                                                onRequestProperties = onRequestProperties,
                                                onShareItem = onShareItem
                                            )
                                        }
                                    }
                                }
                                item(key = "__blank_tail__", contentType = "blank_tail") {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.LIST -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 190.dp),
                                contentPadding = PaddingValues(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "compact_list_tile" }
                                    ) { item ->
                                        FileCompactListTile(
                                            item = item,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.TILES -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 225.dp),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "tile_card" }
                                    ) { item ->
                                        FileTileCard(
                                            item = item,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }

                        ViewMode.SMALL_ICONS, ViewMode.MEDIUM_ICONS, ViewMode.LARGE_ICONS, ViewMode.EXTRA_LARGE_ICONS -> {
                            val (cellMinWidth, iconSize) = when (state.viewMode) {
                                ViewMode.SMALL_ICONS -> 88.dp to 28.dp
                                ViewMode.MEDIUM_ICONS -> 110.dp to 44.dp
                                ViewMode.LARGE_ICONS -> 136.dp to 64.dp
                                ViewMode.EXTRA_LARGE_ICONS -> 168.dp to 88.dp
                                else -> 110.dp to 44.dp
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = cellMinWidth),
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                groups.forEach { (groupTitle, groupItems) ->
                                    if (state.groupBy != GroupByColumn.NONE) {
                                        item(
                                            key = "__group_header_$groupTitle",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "group_header"
                                        ) {
                                            GroupHeaderRow(title = groupTitle, count = groupItems.size)
                                        }
                                    }
                                    items(
                                        items = groupItems,
                                        key = { it.path },
                                        contentType = { "grid_icon_card" }
                                    ) { item ->
                                        FileGridIconCard(
                                            item = item,
                                            iconSize = iconSize,
                                            showItemCheckBoxes = showItemCheckBoxes,
                                            showFileExtensions = showFileExtensions,
                                            isSmbPath = isSmbPath,
                                            pasteCount = pasteCount,
                                            currentPath = currentPath,
                                            isSelected = item.path in state.selectedPaths,
                                            isCutDimmed = item.path in cutPaths,
                                            actions = actions,
                                            onRequestRename = onRequestRename,
                                            onRequestDelete = onRequestDelete,
                                            onRequestProperties = onRequestProperties,
                                            onShareItem = onShareItem
                                        )
                                    }
                                }
                                item(
                                    key = "__blank_tail__",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "blank_tail"
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BlankAreaContextMenu(
                expanded = blankContextMenuExpanded,
                anchorOffset = blankMenuAnchor,
                state = state,
                hasItems = visibleItems.isNotEmpty(),
                actions = actions,
                onDismiss = { blankContextMenuExpanded = false },
                onRequestNewFolder = onRequestNewFolder,
                onRequestNewFile = onRequestNewFile,
                onRequestCurrentDirProperties = onRequestCurrentDirProperties,
                onRequestShareCurrentDir = onRequestShareCurrentDir,
                onRequestMapNetworkDrive = onRequestMapNetworkDrive
            )
        }
    }

        if (showColumnChooser) {
            ChooseColumnsDialog(
                initialVisible = visibleColumnSet,
                onDismiss = { showColumnChooser = false },
                onConfirm = { next ->
                    visibleColumnSet = next
                    columnStore.saveVisibleColumns(next)
                }
            )
        }
    }
}

internal fun Modifier.blankAreaPointerHandling(
    key: Any?,
    onBlankTap: () -> Unit,
    onBlankContextMenu: (Offset) -> Unit
): Modifier = this.pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
        if (currentEvent.buttons.isSecondaryPressed) {
            down.consume()
            onBlankContextMenu(down.position)
            waitForUpOrCancellation(PointerEventPass.Main)
            return@awaitEachGesture
        }
        val deadline = System.currentTimeMillis() + viewConfiguration.longPressTimeoutMillis
        while (true) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val event = withTimeoutOrNull(remaining) {
                awaitPointerEvent(PointerEventPass.Main)
            }
            if (event == null) {
                val active = currentEvent.changes.firstOrNull { it.id == down.id }
                if (active != null && active.pressed && !active.isConsumed) {
                    active.consume()
                    onBlankContextMenu(active.position)
                }
                break
            }
            if (event.buttons.isSecondaryPressed) {
                val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (active != null && !active.isConsumed) {
                    event.changes.forEach { it.consume() }
                    onBlankContextMenu(active.position)
                    waitForUpOrCancellation(PointerEventPass.Main)
                }
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || change.isConsumed) {
                break
            }
            if (!change.pressed) {
                change.consume()
                onBlankTap()
                break
            }
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                break
            }
        }
    }
}

@Composable
private fun GroupHeaderRow(
    title: String,
    count: Int
) {
    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$title ($count)",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.accent
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = win11.border,
            thickness = 1.dp
        )
    }
}

@Composable
private fun BlankAreaContextMenu(
    expanded: Boolean,
    anchorOffset: IntOffset,
    state: ExplorerUiState,
    hasItems: Boolean,
    actions: WinExplorerActions,
    onDismiss: () -> Unit,
    onRequestNewFolder: () -> Unit,
    onRequestNewFile: () -> Unit,
    onRequestCurrentDirProperties: () -> Unit,
    onRequestShareCurrentDir: () -> Unit,
    onRequestMapNetworkDrive: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    var viewSubMenuExpanded by remember { mutableStateOf(false) }
    var showSubMenuExpanded by remember { mutableStateOf(false) }
    var sortSubMenuExpanded by remember { mutableStateOf(false) }
    var groupSubMenuExpanded by remember { mutableStateOf(false) }
    var newSubMenuExpanded by remember { mutableStateOf(false) }

    val closeAll = {
        showSubMenuExpanded = false
        viewSubMenuExpanded = false
        sortSubMenuExpanded = false
        groupSubMenuExpanded = false
        newSubMenuExpanded = false
        onDismiss()
    }

    Box(
        modifier = Modifier
            .offset { anchorOffset }
            .size(1.dp)
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = closeAll,
            offset = DpOffset.Zero
        ) {
            // 1. 查看 >
            Box {
                DropdownMenuItem(
                    text = { Text("查看", fontSize = 13.sp) },
                    leadingIcon = { Icon(AppIcons.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        sortSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = false
                        viewSubMenuExpanded = !viewSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = viewSubMenuExpanded,
                    onDismissRequest = {
                        showSubMenuExpanded = false
                        viewSubMenuExpanded = false
                    },
                    submenu = true
                ) {
                    ViewMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, fontSize = 13.sp) },
                            leadingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ActiveDotIcon(state.viewMode == mode)
                                    Icon(viewModeIcon(mode), contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = {
                                actions.setViewMode(mode)
                                closeAll()
                            }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("详细信息窗格", fontSize = 13.sp) },
                        enabled = !state.isThisPc,
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(state.rightPaneMode == RightPaneMode.DETAILS)
                                Icon(AppIcons.ViewSidebar, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            val next = if (state.rightPaneMode == RightPaneMode.DETAILS) RightPaneMode.NONE else RightPaneMode.DETAILS
                            actions.setRightPaneMode(next)
                            closeAll()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("预览窗格", fontSize = 13.sp) },
                        enabled = !state.isThisPc,
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(state.rightPaneMode == RightPaneMode.PREVIEW)
                                Icon(AppIcons.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            val next = if (state.rightPaneMode == RightPaneMode.PREVIEW) RightPaneMode.NONE else RightPaneMode.PREVIEW
                            actions.setRightPaneMode(next)
                            closeAll()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Box {
                        DropdownMenuItem(
                            text = { Text("显示", fontSize = 13.sp) },
                            trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { showSubMenuExpanded = !showSubMenuExpanded }
                        )
                        DropdownMenu(
                            expanded = showSubMenuExpanded,
                            onDismissRequest = { showSubMenuExpanded = false },
                            submenu = true
                        ) {
                            ShowSubMenuItem(
                                label = "导航窗格",
                                checked = state.isSidebarVisible,
                                icon = AppIcons.ViewSidebar,
                                onClick = {
                                    actions.toggleSidebar()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "紧凑视图",
                                checked = state.isCompactView,
                                icon = AppIcons.ViewCompact,
                                onClick = {
                                    actions.toggleCompactView()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "项目复选框",
                                checked = state.showItemCheckBoxes,
                                icon = AppIcons.CheckBox,
                                onClick = {
                                    actions.toggleItemCheckBoxes()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "文件扩展名",
                                checked = state.showFileExtensions,
                                icon = AppIcons.Description,
                                onClick = {
                                    actions.toggleFileExtensions()
                                    closeAll()
                                }
                            )
                            ShowSubMenuItem(
                                label = "隐藏的项目",
                                checked = state.showHiddenFiles,
                                icon = AppIcons.Visibility,
                                onClick = {
                                    actions.toggleHiddenFiles()
                                    closeAll()
                                }
                            )
                        }
                    }
                }
            }

            // 2. 排序方式 >
            Box {
                DropdownMenuItem(
                    text = { Text("排序方式", fontSize = 13.sp) },
                    enabled = !state.isThisPc,
                    leadingIcon = { Icon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = false
                        sortSubMenuExpanded = !sortSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = sortSubMenuExpanded,
                    onDismissRequest = { sortSubMenuExpanded = false },
                    submenu = true
                ) {
                    SortColumn.entries.forEach { col ->
                        DropdownMenuItem(
                            text = { Text(col.label, fontSize = 13.sp) },
                            leadingIcon = { ActiveDotIcon(state.sortColumn == col) },
                            onClick = {
                                actions.setSort(col, state.sortOrder)
                                closeAll()
                            }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("递增", fontSize = 13.sp) },
                        leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.ASCENDING) },
                        onClick = {
                            actions.setSort(state.sortColumn, SortOrder.ASCENDING)
                            closeAll()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("递减", fontSize = 13.sp) },
                        leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.DESCENDING) },
                        onClick = {
                            actions.setSort(state.sortColumn, SortOrder.DESCENDING)
                            closeAll()
                        }
                    )
                }
            }

            // 3. 分组依据 >
            Box {
                DropdownMenuItem(
                    text = { Text("分组依据", fontSize = 13.sp) },
                    enabled = !state.isThisPc,
                    leadingIcon = { Icon(AppIcons.ViewList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        sortSubMenuExpanded = false
                        newSubMenuExpanded = false
                        groupSubMenuExpanded = !groupSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = groupSubMenuExpanded,
                    onDismissRequest = { groupSubMenuExpanded = false },
                    submenu = true
                ) {
                    GroupByColumn.entries.forEach { col ->
                        DropdownMenuItem(
                            text = { Text(col.label, fontSize = 13.sp) },
                            leadingIcon = { ActiveDotIcon(state.groupBy == col) },
                            onClick = {
                                actions.setGroupBy(col)
                                closeAll()
                            }
                        )
                    }
                }
            }

            // 4. 刷新
            DropdownMenuItem(
                text = { Text("刷新", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = { Text("F5", fontSize = 11.sp, color = win11.textSecondary) },
                onClick = {
                    closeAll()
                    actions.refresh()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            // 5. 粘贴（剪贴板为空时置灰保留，符合 Windows 11 右键菜单视觉习惯）
            val canPaste = !state.clipboard.isEmpty && !state.isVirtualRoot
            val pasteText = if (!state.clipboard.isEmpty) "粘贴 (${state.clipboard.items.size} 项)" else "粘贴"
            DropdownMenuItem(
                text = { Text(pasteText, fontSize = 13.sp) },
                enabled = canPaste,
                leadingIcon = { Icon(AppIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = { Text("Ctrl+V", fontSize = 11.sp, color = win11.textSecondary) },
                onClick = {
                    closeAll()
                    actions.pasteIntoDirectory(state.currentPath)
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            // 6. 新建 >
            Box {
                DropdownMenuItem(
                    text = { Text("新建", fontSize = 13.sp) },
                    enabled = !state.isVirtualRoot,
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        viewSubMenuExpanded = false
                        sortSubMenuExpanded = false
                        groupSubMenuExpanded = false
                        newSubMenuExpanded = !newSubMenuExpanded
                    }
                )
                DropdownMenu(
                    expanded = newSubMenuExpanded,
                    onDismissRequest = { newSubMenuExpanded = false },
                    submenu = true
                ) {
                    DropdownMenuItem(
                        text = { Text("文件夹", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_folder),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            onRequestNewFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("文本文档", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_text),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            onRequestNewFile()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.WORD.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_word),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.WORD)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.PPT.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_ppt),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.PPT)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(OfficeDocType.EXCEL.menuTitle, fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_file_excel),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.createOfficeDocumentAndOpenWps(OfficeDocType.EXCEL)
                        }
                    )
                }
            }

            if (!state.isVirtualRoot) {
                DropdownMenuItem(
                    text = { Text("全选", fontSize = 13.sp) },
                    enabled = hasItems,
                    leadingIcon = { Icon(AppIcons.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Text("Ctrl+A", fontSize = 11.sp, color = win11.textSecondary) },
                    onClick = {
                        closeAll()
                        actions.selectAll()
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            when {
                state.isThisPc -> {
                    DropdownMenuItem(
                        text = { Text("扫描存储设备", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_this_pc),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.refreshVolumes()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("映射网络驱动器...", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestMapNetworkDrive()
                        }
                    )
                }

                state.isNetwork -> {
                    DropdownMenuItem(
                        text = { Text("扫描局域网设备", fontSize = 13.sp) },
                        leadingIcon = {
                            Image(
                                painter = painterResource(R.drawable.win11_ic_network),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            closeAll()
                            actions.scanNetwork()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("映射网络驱动器...", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestMapNetworkDrive()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("开启本机文件共享...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestShareCurrentDir()
                        }
                    )
                }

                else -> {
                    if (!state.isSmbPath) {
                        DropdownMenuItem(
                            text = { Text("共享此文件夹...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                closeAll()
                                onRequestShareCurrentDir()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("复制当前路径", fontSize = 13.sp) },
                        leadingIcon = { Icon(AppIcons.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            actions.copyPathToClipboard(state.currentPath)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("属性", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            closeAll()
                            onRequestCurrentDirProperties()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsHeaderRow(
    sortColumn: SortColumn,
    sortOrder: SortOrder,
    showCheckBoxSpacer: Boolean,
    columns: List<SortColumn>,
    columnWidths: Map<SortColumn, Dp>,
    visibleColumns: Set<SortColumn>,
    onSortClick: (SortColumn) -> Unit,
    onResize: (SortColumn, SortColumn, Float) -> Unit,
    onResizeEnd: () -> Unit,
    onFitColumn: (SortColumn) -> Unit,
    onFitAll: () -> Unit,
    onToggleColumn: (SortColumn) -> Unit,
    onShowColumnChooser: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    var menuColumn by remember { mutableStateOf(SortColumn.NAME) }
    var menuAnchor by remember { mutableStateOf<IntRect?>(null) }
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val checkboxPx = with(density) { (if (showCheckBoxSpacer) 34.dp else 0.dp).toPx() }
    val handlePx = with(density) { COLUMN_HANDLE_WIDTH.toPx() }
    val widthsPx = columnWidths.mapValues { with(density) { it.value.toPx() } }
    val currentColumns by rememberUpdatedState(columns)
    val currentWidthsPx by rememberUpdatedState(widthsPx)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(win11.contentSurface)
            .padding(horizontal = 8.dp)
            .onGloballyPositioned { rowCoordinates = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            val change = event.changes.firstOrNull() ?: continue
                            val pos = change.position
                            change.consume()
                            var cursor = checkboxPx
                            var target = SortColumn.NAME
                            currentColumns.forEach { col ->
                                val w = currentWidthsPx[col] ?: 0f
                                if (pos.x >= cursor && pos.x <= cursor + w) target = col
                                cursor += w + handlePx
                            }
                            val coords = rowCoordinates
                            if (coords != null) {
                                val winPos = coords.localToWindow(pos)
                                menuColumn = target
                                menuAnchor = IntRect(
                                    winPos.x.roundToInt(),
                                    winPos.y.roundToInt(),
                                    winPos.x.roundToInt(),
                                    winPos.y.roundToInt()
                                )
                                menuOpen = true
                            }
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showCheckBoxSpacer) {
            Spacer(Modifier.width(34.dp))
        }
        columns.forEachIndexed { index, col ->
            SortableHeaderCell(
                column = col,
                activeColumn = sortColumn,
                sortOrder = sortOrder,
                alignEnd = col == SortColumn.SIZE,
                width = columnWidths[col] ?: 0.dp,
                onClick = { onSortClick(col) },
                onRequestMenu = { anchor ->
                    menuColumn = col
                    menuAnchor = anchor
                    menuOpen = true
                }
            )
            if (index < columns.lastIndex) {
                val nextCol = columns[index + 1]
                ColumnResizeHandle(
                    win11 = win11,
                    onDrag = { delta -> onResize(col, nextCol, delta) },
                    onDragEnd = onResizeEnd,
                    onDoubleTap = { onFitColumn(col) }
                )
            }
        }
        Spacer(Modifier.width(28.dp))
    }

    DetailsHeaderMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        anchorBounds = menuAnchor,
        targetColumn = menuColumn,
        visibleColumns = visibleColumns,
        onFitColumn = { col ->
            menuOpen = false
            onFitColumn(col)
        },
        onFitAll = {
            menuOpen = false
            onFitAll()
        },
        onToggleColumn = { col -> onToggleColumn(col) },
        onOtherColumns = {
            menuOpen = false
            onShowColumnChooser()
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SortableHeaderCell(
    column: SortColumn,
    activeColumn: SortColumn,
    sortOrder: SortOrder,
    onClick: () -> Unit,
    onRequestMenu: (IntRect?) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    alignEnd: Boolean = false
) {
    val win11 = LocalWin11Colors.current
    val isActive = column == activeColumn
    var cellCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .fillMaxHeight()
            .onGloballyPositioned { cellCoordinates = it }
            .clip(RoundedCornerShape(4.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    val rect = cellCoordinates?.boundsInWindow()?.let { r ->
                        IntRect(
                            r.left.roundToInt(),
                            r.top.roundToInt(),
                            r.right.roundToInt(),
                            r.bottom.roundToInt()
                        )
                    }
                    onRequestMenu(rect)
                }
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = column.label,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isActive) win11.accent else win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        if (isActive) {
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = if (sortOrder == SortOrder.ASCENDING) AppIcons.ArrowUpward else AppIcons.ArrowDownward,
                contentDescription = null,
                tint = win11.accent,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun FileDetailRow(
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

            IconButton(
                onClick = openContextMenu,
                modifier = Modifier.size(28.dp)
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
private fun FileCompactListTile(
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
private fun FileTileCard(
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
            IconButton(onClick = openContextMenu, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多操作: ${item.name}", modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun FileContentRow(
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
            IconButton(onClick = openContextMenu, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多操作: ${item.name}", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun FileGridIconCard(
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
private fun ItemShellWithContextMenu(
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

@Composable
private fun ExplorerStatusBar(
    totalCount: Int,
    selectedItems: List<FileItemParcel>,
    isThisPc: Boolean,
    isNetwork: Boolean,
    lanShareStatus: LanShareStatus,
    clipboard: ClipboardState,
    shizukuState: ShizukuConnectionState,
    serverUid: Int,
    isCompact: Boolean
) {
    val win11 = LocalWin11Colors.current
    val unitLabel = when {
        isThisPc -> "个驱动器"
        isNetwork -> "个网络项目"
        else -> "个项目"
    }
    val selectedFilesSize = selectedItems.filter { !it.isDirectory }.sumOf { it.size }
    val selectedText = when {
        isThisPc || isNetwork || selectedItems.isEmpty() -> ""
        selectedItems.any { !it.isDirectory } ->
            "  |  已选择 ${selectedItems.size} 个项目 (${formatFileSize(selectedFilesSize)})"
        else -> "  |  已选择 ${selectedItems.size} 个文件夹"
    }
    val clipboardText = if (!clipboard.isEmpty && !isCompact) {
        val op = if (clipboard.mode == ClipboardMode.CUT) "剪切" else "复制"
        "  |  剪贴板: 已$op ${clipboard.items.size} 项"
    } else {
        ""
    }

    val shizukuBadge: Pair<Color, String>? = when (shizukuState) {
        ShizukuConnectionState.CONNECTED -> {
            val uidLabel = when (serverUid) {
                0 -> "Root UID 0"
                2000 -> "Shell UID 2000"
                else -> "UID $serverUid"
            }
            Win11SuccessGreen to "Shizuku 已连接 ($uidLabel)"
        }
        ShizukuConnectionState.PERMISSION_REQUIRED -> Win11DocBlue to "Shizuku 待授权"
        ShizukuConnectionState.BINDING -> null
        ShizukuConnectionState.NOT_RUNNING -> Win11WarningAmber to "Shizuku 未运行"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.toolbarBackground)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$totalCount $unitLabel$selectedText$clipboardText",
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (lanShareStatus.isRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Win11SuccessGreen)
                    )
                    Text(
                        text = if (isCompact) "共享 :${lanShareStatus.port}" else "共享中 :${lanShareStatus.port}",
                        fontSize = 11.sp,
                        color = Win11SuccessGreen,
                        maxLines = 1
                    )
                }
            }
            if (shizukuBadge != null) {
                val (badgeColor, badgeText) = shizukuBadge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeText,
                        fontSize = 11.sp,
                        color = win11.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private val previewSampleItems = listOf(
    FileItemParcel("com.tencent.mm", "/storage/emulated/0/Android/data/com.tencent.mm", true, 0L, 1765000000000L),
    FileItemParcel("com.miHoYo.Yuanshen", "/storage/emulated/0/Android/data/com.miHoYo.Yuanshen", true, 0L, 1764900000000L),
    FileItemParcel(".nomedia", "/storage/emulated/0/Android/data/.nomedia", false, 0L, 1764800000000L, isHidden = true),
    FileItemParcel("Shizuku-v13.5.5.apk", "/storage/emulated/0/Android/data/Shizuku-v13.5.5.apk", false, 4_250_000L, 1764700000000L),
    FileItemParcel("crash_dump.log", "/storage/emulated/0/Android/data/crash_dump.log", false, 28_430L, 1764600000000L),
    FileItemParcel("backup_assets.zip", "/storage/emulated/0/Android/data/backup_assets.zip", false, 152_400_000L, 1764500000000L)
)

private val previewSampleVolumes = listOf(
    StorageVolumeParcel("primary", "内部存储", "/storage/emulated/0", 256L * 1024 * 1024 * 1024, 118L * 1024 * 1024 * 1024, true, false),
    StorageVolumeParcel("3A91-0F4C", "External TF卡", "/storage/3A91-0F4C", 64L * 1024 * 1024 * 1024, 32L * 1024 * 1024 * 1024, false, true),
    StorageVolumeParcel("USB-OTG", "USB 驱动器", "/storage/B411-9022", 128L * 1024 * 1024 * 1024, 94L * 1024 * 1024 * 1024, false, true)
)

private val noOpActions = object : WinExplorerActions {
    override fun navigateTo(path: String) {}
    override fun navigateBack() {}
    override fun navigateForward() {}
    override fun navigateUp() {}
    override fun refresh() {}
    override fun refreshVolumes() {}
    override fun toggleSidebar() {}
    override fun toggleCompactView() {}
    override fun toggleItemCheckBoxes() {}
    override fun toggleFileExtensions() {}
    override fun toggleHiddenFiles() {}
    override fun updateFolderOptions(options: FolderOptionsState) {}
    override fun applyViewToAllFolders() {}
    override fun resetFolderViews() {}
    override fun clearExplorerHistory() {}
    override fun selectTab(tabId: String) {}
    override fun newTab() {}
    override fun closeTab(tabId: String) {}
    override fun popOutTab(tabId: String) {}
    override fun nextTab() {}
    override fun setViewMode(mode: ViewMode) {}
    override fun setRightPaneMode(mode: RightPaneMode) {}
    override fun setSort(column: SortColumn, order: SortOrder) {}
    override fun setGroupBy(groupBy: GroupByColumn) {}
    override fun onSortHeaderClick(column: SortColumn) {}
    override fun onSearchQueryChange(query: String) {}
    override fun onItemClick(item: FileItemParcel, ctrlPressed: Boolean, shiftPressed: Boolean) {}
    override fun onItemToggleCheck(item: FileItemParcel) {}
    override fun onItemOpen(item: FileItemParcel) {}
    override fun onOpenWith(item: FileItemParcel) {}
    override fun onSelectDefaultApp(item: FileItemParcel) {}
    override fun clearSelection() {}
    override fun selectAll() {}
    override fun copySelected() {}
    override fun cutSelected() {}
    override fun pasteIntoDirectory(destDirPath: String) {}
    override fun copyPathToClipboard(path: String) {}
    override fun createDirectory(name: String) {}
    override fun createFile(name: String) {}
    override fun createOfficeDocumentAndOpenWps(type: OfficeDocType) {}
    override fun renameItem(item: FileItemParcel, newName: String) {}
    override fun deleteSelected() {}
    override fun compressSelected(archiveName: String, format: ArchiveFormat) {}
    override fun extractArchive(archive: FileItemParcel, targetFolderName: String) {}
    override fun ejectVolume(volume: StorageVolumeParcel) {}
    override fun requestShizukuPermission() {}
    override fun openShizukuApp() {}
    override fun requestAllFilesAccess() {}
    override fun requestSafAccess(targetPath: String) {}
    override suspend fun loadPreviewFile(item: FileItemParcel): Result<File> =
        Result.failure(UnsupportedOperationException())
    override fun scanNetwork() {}
    override suspend fun testSmbConnection(config: SmbConnectionConfig): Result<Unit> =
        Result.success(Unit)
    override fun saveSmbConnection(config: SmbConnectionConfig) {}
    override fun removeSmbConnection(id: String) {}
    override fun startLanShare(config: LanShareStatus) {}
    override fun stopLanShare() {}
    override fun shareViaSystem(items: List<FileItemParcel>) {}
}

@Preview(name = "Tablet Details + Inspector", device = Devices.TABLET, showSystemUi = true)
@Composable
private fun WinExplorerTabletLightPreview() {
    WinExplorerTheme(darkTheme = false) {
        WinExplorerScreen(
            state = ExplorerUiState(
                currentPath = "/storage/emulated/0/Android/data",
                items = previewSampleItems,
                storageVolumes = previewSampleVolumes,
                selectedPaths = setOf("/storage/emulated/0/Android/data/Shizuku-v13.5.5.apk"),
                shizukuState = ShizukuConnectionState.CONNECTED,
                serverUid = 2000,
                showHiddenFiles = true,
                rightPaneMode = RightPaneMode.DETAILS
            ),
            actions = noOpActions
        )
    }
}

@Preview(name = "Phone This PC Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun WinExplorerPhoneDarkPreview() {
    WinExplorerTheme(darkTheme = true) {
        WinExplorerScreen(
            state = ExplorerUiState(
                currentPath = ExplorerUiState.THIS_PC_PATH,
                storageVolumes = previewSampleVolumes,
                shizukuState = ShizukuConnectionState.CONNECTED,
                serverUid = 2000
            ),
            actions = noOpActions
        )
    }
}
