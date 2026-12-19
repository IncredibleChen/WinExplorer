package com.example.winexplorer.ui

import com.example.winexplorer.TabDragDescriptor
import com.example.winexplorer.TabDropSide
import com.example.winexplorer.TabMergeLogic
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ArchiveFormat
import com.example.winexplorer.ArchiveManager
import com.example.winexplorer.FontSettingsManager
import com.example.winexplorer.FolderOptionsState
import com.example.winexplorer.ItemClickMode
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.ExplorerTabUi
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.GroupByColumn
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.OfficeDocType
import com.example.winexplorer.QuickAccessEntry
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.ShizukuConnectionState
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.SortColumn
import com.example.winexplorer.SortOrder
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.WebDavConnectionConfig
import com.example.winexplorer.ViewMode
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.WinExplorerTheme
import java.io.File
import kotlin.math.roundToInt

internal val ColumnFitEasing = CubicBezierEasing(0.10f, 0.90f, 0.20f, 1.0f)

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

    /** 开始跨窗口拖拽：登记标签状态并返回 ClipData 描述；失败返回 null */
    fun prepareTabMergeDrag(tabId: String): TabDragDescriptor?

    /** 目标窗口接受合并落点：按目标标签左/右侧插入并激活，返回是否成功 */
    fun acceptTabMergeDrop(descriptor: TabDragDescriptor, targetTabId: String, side: TabDropSide): Boolean

    /** 拖拽中标签离开原始位置达到分离距离：立即结束拖拽并分离为独立窗口 */
    fun detachTabDuringDrag(token: String)

    /** 来源窗口拖拽会话结束（未被目标接受时按是否出窗 / 离开原始位置距离决定取消或分离为独立窗口） */
    fun onTabMergeDragEnded(token: String, shouldDetach: Boolean)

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

    /** 打开内置文本 / 代码编辑器 */
    fun openTextEditor(item: FileItemParcel)

    /** 打开压缩包浏览对话框（查看目录结构 / 预览 / 按需提取） */
    fun openArchiveBrowser(item: FileItemParcel)

    /** 在当前目录打开内置终端（Shizuku Shell） */
    fun openTerminal()

    /** 打开当前目录的空间分析与重复文件查找 */
    fun openSpaceAnalysis()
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
    suspend fun testWebDavConnection(config: WebDavConnectionConfig): Result<Unit>
    fun saveWebDavConnection(config: WebDavConnectionConfig)
    fun removeWebDavConnection(id: String)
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
internal val LocalSingleClickOpen = compositionLocalOf { false }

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

internal val LocalRequestShare = compositionLocalOf<(String, List<FileItemParcel>) -> Unit> {
    { _, _ -> }
}

internal val LocalRequestCompress = compositionLocalOf<() -> Unit> { {} }

internal val LocalRequestExtract = compositionLocalOf<(FileItemParcel) -> Unit> { {} }

/** 地址栏/搜索框等主窗口文本输入框的焦点变化回调（供 Activity 键盘分发判断是否让出发编辑按键） */
internal val LocalTextInputFocusListener = compositionLocalOf<((Boolean) -> Unit)?> { null }

@Composable
fun WinExplorerScreen(
    state: ExplorerUiState,
    actions: WinExplorerActions,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFontSettingsApplied: () -> Unit = {},
    windowId: String = "",
    tabs: List<ExplorerTabUi> = emptyList(),
    activeTabId: String = "",
    onTextInputFocusChanged: (Boolean) -> Unit = {},
    deleteKeyRequestTick: Int = 0,
    renameKeyRequestTick: Int = 0,
    newFolderKeyRequestTick: Int = 0,
    propertiesKeyRequestTick: Int = 0,
    editPathRequestTick: Int = 0,
    focusSearchRequestTick: Int = 0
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
    var remoteConnectionsOpen by remember { mutableStateOf(false) }
    var shareHelpUrl by remember { mutableStateOf<String?>(null) }
    var remoteEditTarget by remember { mutableStateOf<WebDavConnectionConfig?>(null) }

    LaunchedEffect(state.rightPaneMode) {
        rightPaneCollapsed = false
    }

    val visibleItems = remember(
        state.items,
        state.showHiddenFiles,
        state.searchQuery,
        state.contentMatches,
        state.folderOptions.searchIncludeHidden,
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

    // 来源窗口自跟踪：仅接收本窗口发起的拖拽会话，用于分离判定
    // （1）拖拽中离开原始位置达到阈值（纵向离开标签栏）→ 立即结束拖拽并分离为独立窗口；
    // （2）拖拽结束未被其他窗口接受时：离开过窗口或最终位置距原始位置达到阈值 → 分离，
    //     否则视为在原始位置附近取消，标签保持原样。
    // 原始位置（拖拽标签中心）与最近指针位置为普通可变字段，避免拖拽移动频繁触发重组。
    val dragTracker = remember(windowId) { TabDragTracker() }
    val dragDetachThresholdPx = with(LocalDensity.current) {
        TabMergeLogic.TAB_DETACH_DISTANCE_DP.dp.toPx()
    }
    val hostView = LocalView.current
    val rootActionsLatest = rememberUpdatedState(actions)
    val selfDragTarget = remember(windowId) {
        object : DragAndDropTarget {
            private var selfToken: String? = null
            private var leftSourceWindow = false
            private var detachedDuringDrag = false

            private fun decode(event: DragAndDropEvent): TabDragDescriptor? = event.tabMergeDescriptor()

            override fun onStarted(event: DragAndDropEvent) {
                val descriptor = decode(event)
                selfToken = if (descriptor != null && descriptor.sourceWindowId == windowId) {
                    descriptor.token
                } else {
                    null
                }
                leftSourceWindow = false
                detachedDuringDrag = false
                dragTracker.lastPosition = null
            }

            override fun onEntered(event: DragAndDropEvent) {
                if (selfToken != null) leftSourceWindow = false
            }

            override fun onMoved(event: DragAndDropEvent) {
                val token = selfToken ?: return
                leftSourceWindow = false
                if (detachedDuringDrag) return
                val androidEvent = event.toAndroidDragEvent()
                val current = Offset(androidEvent.x, androidEvent.y)
                dragTracker.lastPosition = current
                val origin = dragTracker.origin ?: return
                if (TabMergeLogic.shouldDetachDuringDrag(origin.y, current.y, dragDetachThresholdPx)) {
                    // 离开原始位置达到分离距离：主动结束系统拖拽并立即分离为独立窗口
                    detachedDuringDrag = true
                    selfToken = null
                    runCatching { hostView.cancelDragAndDrop() }
                    rootActionsLatest.value.detachTabDuringDrag(token)
                }
            }

            override fun onExited(event: DragAndDropEvent) {
                if (selfToken != null) leftSourceWindow = true
            }

            override fun onDrop(event: DragAndDropEvent): Boolean = false

            override fun onEnded(event: DragAndDropEvent) {
                val token = selfToken
                val origin = dragTracker.origin
                val last = dragTracker.lastPosition
                val left = leftSourceWindow
                val detached = detachedDuringDrag
                selfToken = null
                leftSourceWindow = false
                detachedDuringDrag = false
                dragTracker.origin = null
                dragTracker.lastPosition = null
                if (token == null || detached) return
                // 原始位置缺失（未记录到标签坐标）时仅按是否拖出窗口判定，避免以 (0,0) 为基准误判
                val shouldDetach = if (origin == null) {
                    left
                } else {
                    TabMergeLogic.shouldDetachOnRelease(
                        originX = origin.x,
                        originY = origin.y,
                        x = last?.x ?: origin.x,
                        y = last?.y ?: origin.y,
                        thresholdPx = dragDetachThresholdPx,
                        leftSourceWindow = left
                    )
                }
                rootActionsLatest.value.onTabMergeDragEnded(token, shouldDetach)
            }
        }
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
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        val descriptor = event.tabMergeDescriptor()
                        descriptor != null && windowId.isNotBlank() && descriptor.sourceWindowId == windowId
                    },
                    target = selfDragTarget
                )
        ) {
            val isCompact = maxWidth < 720.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // 0. 标签页栏（新建标签页 / 切换 / 关闭 / 拖出为独立窗口）
                if (tabs.isNotEmpty()) {
                    ExplorerTabBar(
                        tabs = tabs,
                        activeTabId = activeTabId,
                        windowId = windowId,
                        onSelectTab = actions::selectTab,
                        onNewTab = actions::newTab,
                        onCloseTab = actions::closeTab,
                        onPopOutTab = actions::popOutTab,
                        onPrepareMergeDrag = actions::prepareTabMergeDrag,
                        onAcceptMergeDrop = actions::acceptTabMergeDrop,
                        onTabDragOrigin = { origin -> dragTracker.origin = origin }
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
                        val targetDir = if (state.isVirtualRoot || state.isRemotePath) {
                            ExplorerUiState.DEFAULT_ROOT_PATH
                        } else {
                            state.currentPath
                        }
                        val itemsToShare = if (state.isRemotePath || state.isVirtualRoot) emptyList() else selectedItems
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
                    onSearchQueryChange = actions::onSearchQueryChange,
                    editPathRequestTick = editPathRequestTick,
                    focusSearchRequestTick = focusSearchRequestTick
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
                                                webDavConnections = state.webDavConnections,
                                                onOpenWebDavConnection = { conn -> actions.navigateTo(conn.rootPath) },
                                                onEditWebDavConnection = { conn ->
                                                    remoteEditTarget = conn
                                                    remoteConnectionsOpen = true
                                                },
                                                onDeleteWebDavConnection = { conn -> actions.removeWebDavConnection(conn.id) },
                                                onOpenRemoteConnections = {
                                                    remoteEditTarget = null
                                                    remoteConnectionsOpen = true
                                                },
                                                onOpenShareHelp = { url -> shareHelpUrl = url },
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
                                                    lastModified = if (state.isRemotePath) 0L else dirFile.lastModified(),
                                                    isHidden = dirName.startsWith(".")
                                                )
                                                activeDialog = ActiveDialog.PROPERTIES
                                            },
                                            onRequestNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                                            onRequestNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                                            onRequestShareCurrentDir = {
                                                if (!state.isRemotePath) {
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

    if (remoteConnectionsOpen) {
        RemoteConnectionsDialog(
            smbConnections = state.smbConnections,
            webDavConnections = state.webDavConnections,
            actions = actions,
            initialEditWebDav = remoteEditTarget,
            onAddSmb = {
                remoteConnectionsOpen = false
                openMapDriveDialog(null, null)
            },
            onEditSmb = { conn ->
                remoteConnectionsOpen = false
                openMapDriveDialog(conn, null)
            },
            onDismiss = {
                remoteConnectionsOpen = false
                remoteEditTarget = null
            }
        )
    }

    val helpUrl = shareHelpUrl
    if (helpUrl != null) {
        WindowsMountHelpDialog(
            url = helpUrl,
            allUrls = state.lanShareStatus.urls,
            username = state.lanShareStatus.username,
            password = state.lanShareStatus.password,
            requirePassword = state.lanShareStatus.requirePassword && state.lanShareStatus.password.isNotEmpty(),
            onCopyText = actions::copyPathToClipboard,
            onDismiss = { shareHelpUrl = null }
        )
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
    override fun prepareTabMergeDrag(tabId: String): TabDragDescriptor? = null
    override fun acceptTabMergeDrop(descriptor: TabDragDescriptor, targetTabId: String, side: TabDropSide): Boolean = false
    override fun detachTabDuringDrag(token: String) {}
    override fun onTabMergeDragEnded(token: String, shouldDetach: Boolean) {}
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
    override fun openTextEditor(item: FileItemParcel) {}
    override fun openArchiveBrowser(item: FileItemParcel) {}
    override fun openTerminal() {}
    override fun openSpaceAnalysis() {}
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
    override suspend fun testWebDavConnection(config: WebDavConnectionConfig): Result<Unit> = Result.success(Unit)
    override fun saveWebDavConnection(config: WebDavConnectionConfig) {}
    override fun removeWebDavConnection(id: String) {}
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

/** 标签拖拽位置跟踪（根坐标）：原始标签中心与最近一次指针位置，供分离窗口的距离判定使用 */
private class TabDragTracker {
    var origin: Offset? = null
    var lastPosition: Offset? = null
}
