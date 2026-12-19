package com.example.winexplorer

import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.winexplorer.network.LanDiscoveryManager
import com.example.winexplorer.network.LanShareCoordinator
import com.example.winexplorer.network.SmbClientManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 标签页：每页持有独立的导航 / 目录 / 选择状态，全局显示设置由 ViewModel 合并。
 * [originKey] 跨窗口标识同一标签页（拖出为独立窗口 / 合并回其他窗口时用于恢复与去重）。
 */
data class ExplorerTab(
    val id: String,
    val state: ExplorerUiState,
    val originKey: String = UUID.randomUUID().toString()
)

/** 硬件快捷键触发的界面请求计数（Compose 侧监听变化后打开对应弹窗 / 聚焦输入框） */
data class ExplorerKeyRequests(
    val deleteTick: Int = 0,
    val renameTick: Int = 0,
    val newFolderTick: Int = 0,
    val propertiesTick: Int = 0,
    val editPathTick: Int = 0,
    val focusSearchTick: Int = 0,
    val focusWindowTick: Int = 0
)

/** 标签页标题：与 Windows 资源管理器一致，取当前文件夹名或特殊位置名称。 */
internal fun tabTitleForPath(path: String): String = when {
    path == ExplorerUiState.THIS_PC_PATH -> "此电脑"
    path == ExplorerUiState.NETWORK_PATH -> "网络"
    path.startsWith(ExplorerUiState.SMB_PREFIX) ->
        path.trimEnd('/').substringAfterLast('/').ifBlank { "网络位置" }
    path == "/" -> "根目录"
    path == ExplorerUiState.DEFAULT_ROOT_PATH -> "内部存储"
    else -> path.trimEnd('/').substringAfterLast('/').ifBlank { path }
}

/**
 * 资源管理器状态与状态迁移中心（StateFlow 单一数据源）：
 * - 持有 ExplorerUiState、标签页列表、活动标签、按键请求计数
 * - 负责导航栈、选择、排序/视图偏好、文件夹选项持久化、标签页管理、目录加载、内容搜索、存储卷扫描
 * - 依赖 Activity 的能力（新窗口、Toast、SAF 授权选择器、外部应用拉起等）通过回调注入
 */
class ExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WinExplorerApp
    val shizukuManager: ShizukuServiceManager = app.shizukuManager
    val smbManager: SmbClientManager = app.smbManager
    val folderOptionsManager = FolderOptionsManager(application)
    val defaultAppManager = DefaultAppManager(application)
    val fontSettingsManager = FontSettingsManager(application)

    private val _uiState = MutableStateFlow(ExplorerUiState(currentPath = ExplorerUiState.THIS_PC_PATH))
    val uiState: StateFlow<ExplorerUiState> = _uiState.asStateFlow()

    /** 非 Compose 场景（Activity / Actions / 接收器）同步读取当前状态 */
    val currentState: ExplorerUiState get() = _uiState.value

    private val _tabs = MutableStateFlow<List<ExplorerTab>>(emptyList())
    val tabs: StateFlow<List<ExplorerTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()
    private var tabIdCounter = 1

    /** 每个窗口（Activity 实例）唯一标识：跨窗口拖拽时用于拒绝拖回自身与校验来源 */
    val windowId: String = UUID.randomUUID().toString()

    /** 当前窗口作为拖动来源时正在进行的标签页拖拽（用于落点未接受时回退为弹出独立窗口） */
    private var activeMergeDragToken: String? = null
    private var activeMergeDragOriginKey: String? = null
    private var activeMergeDragTabId: String? = null

    private val _keyRequests = MutableStateFlow(ExplorerKeyRequests())
    val keyRequests: StateFlow<ExplorerKeyRequests> = _keyRequests.asStateFlow()

    private val _openWithState = MutableStateFlow<OpenWithDialogState?>(null)
    val openWithState: StateFlow<OpenWithDialogState?> = _openWithState.asStateFlow()

    private val _officeCreatedDialogState = MutableStateFlow<OfficeCreatedDialogState?>(null)
    val officeCreatedDialogState: StateFlow<OfficeCreatedDialogState?> = _officeCreatedDialogState.asStateFlow()

    /** 以下临时状态由 ViewModel 持有，保证 Activity 因配置变化重建时不丢失 */
    var pendingPreviewUri: android.net.Uri? = null
    var pendingRefreshAfterExternalEdit: Boolean = false
    var activeWpsEditTargetPath: String? = null
    var pendingSafVolumeId: String? = null

    /** 宿主回调：Toast、新窗口、SAF 授权选择器、Activity 是否处于可拉起系统界面的 RESUMED 状态 */
    var onToast: ((String) -> Unit)? = null
    /** 打开新窗口（path, popOutToken）；返回是否成功启动，失败时原窗口不关闭 */
    var onOpenNewWindow: ((String, String?) -> Boolean)? = null
    var onSafAccessRequested: ((targetPath: String, volumeId: String?) -> Unit)? = null
    /** 当前窗口应整体关闭（最后一个标签拖出或合并完成后由 Activity 结束任务） */
    var onFinishWindow: (() -> Unit)? = null
    var canLaunchSafPicker: () -> Boolean = { false }

    private var contentSearchJob: Job? = null
    private var directoryLoadJob: Job? = null
    private var officeAuthorJob: Job? = null
    private var networkScanJob: Job? = null
    private var volumeRescanJob: Job? = null
    private var knownExternalVolumeIds: Set<String>? = null
    private val safPromptedVolumeIds = mutableSetOf<String>()

    private companion object {
        val OFFICE_AUTHOR_EXTENSIONS = setOf("docx", "docm", "xlsx", "xlsm", "pptx", "pptm")
    }

    init {
        // 监听跨窗口合并结果：仅处理本窗口发起的拖拽 token，合并成功后移除来源标签或关闭窗口
        viewModelScope.launch {
            TabTransferRegistry.outcomes.collect { outcomes ->
                handleMergeOutcomes(outcomes)
            }
        }
    }

    private fun handleMergeOutcomes(outcomes: Map<String, TabTransferRegistry.MergeOutcome>) {
        val token = activeMergeDragToken ?: return
        val outcome = outcomes[token] ?: return
        if (outcome.sourceWindowId != windowId) return
        activeMergeDragToken = null
        TabTransferRegistry.consumeOutcome(token)
        if (!outcome.accepted) {
            activeMergeDragOriginKey = null
            activeMergeDragTabId = null
            return
        }
        val originKey = activeMergeDragOriginKey ?: outcome.originKey
        val draggedTabId = activeMergeDragTabId
        activeMergeDragOriginKey = null
        activeMergeDragTabId = null
        val index = _tabs.value.indexOfFirst {
            (draggedTabId != null && it.id == draggedTabId) || it.originKey == originKey
        }
        if (index < 0) return
        if (_tabs.value.size <= 1) {
            // 唯一标签已合并进目标窗口：关闭来源窗口
            onFinishWindow?.invoke()
        } else {
            closeTab(_tabs.value[index].id)
        }
    }

    // ---------------------------------------------------------------------
    // 状态读写
    // ---------------------------------------------------------------------

    /** 写入主状态并同步回当前活动标签页的快照 */
    fun setState(state: ExplorerUiState) {
        _uiState.value = state
        val id = _activeTabId.value
        if (id.isNotEmpty()) {
            val tabs = _tabs.value
            val idx = tabs.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val updated = tabs.toMutableList()
                updated[idx] = updated[idx].copy(state = state)
                _tabs.value = updated
            }
        }
    }

    fun updateState(transform: (ExplorerUiState) -> ExplorerUiState) {
        setState(transform(_uiState.value))
    }

    /** 使用 Activity 解析出的启动路径与持久化的文件夹/视图选项初始化第一个标签页（仅首次创建时执行） */
    fun initialize(
        startPath: String,
        folderOptions: FolderOptionsState,
        viewDefaults: FolderViewDefaults?,
        popOutToken: String? = null
    ) {
        // Activity 因配置变化（深色模式/字体缩放等）重建时 ViewModel 仍存活，保留已有标签页与状态
        if (_tabs.value.isNotEmpty()) return
        if (popOutToken != null) {
            // 由标签拖出创建的独立窗口：恢复完整标签状态（导航栈 / 选择 / 搜索 / 视图设置等）
            val record = TabTransferRegistry.claimPopped(popOutToken)
            if (record != null) {
                // 拖出瞬间若原标签正在加载，新窗口不继承加载态（随后由 onInitialLoad 重新加载）
                val restored = record.state.copy(isLoading = false)
                _activeTabId.value = "tab-1"
                tabIdCounter = 1
                _tabs.value = listOf(ExplorerTab("tab-1", restored, record.originKey))
                _uiState.value = restored
                return
            }
        }
        val initial = ExplorerUiState(currentPath = startPath).copy(
            folderOptions = folderOptions,
            isCompactView = folderOptions.compactView,
            showItemCheckBoxes = folderOptions.showItemCheckBoxes,
            showFileExtensions = !folderOptions.hideFileExtensions,
            showHiddenFiles = folderOptions.showHiddenFiles,
            recentFolders = folderOptionsManager.recentFolders(),
            viewMode = viewDefaults?.viewMode ?: ViewMode.DETAILS,
            sortColumn = viewDefaults?.sortColumn ?: SortColumn.NAME,
            sortOrder = viewDefaults?.sortOrder ?: SortOrder.ASCENDING,
            groupBy = viewDefaults?.groupBy ?: GroupByColumn.NONE,
            smbConnections = smbManager.getConnections(),
            lanShareStatus = LanShareCoordinator.status.value,
            hasAllFilesAccess = checkHasAllFilesAccess()
        )
        _activeTabId.value = "tab-1"
        tabIdCounter = 1
        _tabs.value = listOf(ExplorerTab("tab-1", initial))
        _uiState.value = initial
    }

    fun setOpenWithState(state: OpenWithDialogState?) {
        _openWithState.value = state
    }

    fun setOfficeCreatedDialogState(state: OfficeCreatedDialogState?) {
        _officeCreatedDialogState.value = state
    }

    /** Activity 销毁时解除宿主回调，避免 ViewModel 持有已销毁的 Activity 或向其启动系统界面 */
    fun clearHostCallbacks() {
        onToast = null
        onOpenNewWindow = null
        onSafAccessRequested = null
        onFinishWindow = null
        canLaunchSafPicker = { false }
    }

    // ---------------------------------------------------------------------
    // 权限与启动
    // ---------------------------------------------------------------------

    fun checkHasAllFilesAccess(): Boolean {
        val context = getApplication<Application>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun syncStoragePermissionState(reloadIfGranted: Boolean) {
        val granted = checkHasAllFilesAccess()
        if (granted != currentState.hasAllFilesAccess) {
            updateState { it.copy(hasAllFilesAccess = granted) }
            if (reloadIfGranted && granted) {
                loadVolumes()
                val state = currentState
                if (!state.isVirtualRoot && !state.isSmbPath) {
                    loadDirectory(state.currentPath)
                }
            }
        }
    }

    fun onShizukuConnectionChanged(connectionState: ShizukuConnectionState, serverUid: Int) {
        val previousState = currentState.shizukuState
        updateState { it.copy(shizukuState = connectionState, serverUid = serverUid) }
        if (connectionState == ShizukuConnectionState.CONNECTED &&
            previousState != ShizukuConnectionState.CONNECTED
        ) {
            viewModelScope.launch {
                if (!checkHasAllFilesAccess()) {
                    shizukuManager.tryAutoGrantStoragePermissions()
                    syncStoragePermissionState(reloadIfGranted = false)
                }
                loadVolumes(autoAuthorizeNew = true)
                val state = currentState
                if (!state.isVirtualRoot && !state.isSmbPath) {
                    loadDirectory(state.currentPath, allowAutoSafPrompt = false)
                }
            }
        }
    }

    fun onLanShareStatusChanged(status: LanShareStatus) {
        updateState { it.copy(lanShareStatus = status) }
        val shareErr = status.errorMessage
        if (!shareErr.isNullOrBlank()) onToast?.invoke(shareErr)
    }

    fun onInitialLoad() {
        loadVolumes()
        val state = currentState
        if (!state.isVirtualRoot) {
            loadDirectory(state.currentPath, allowAutoSafPrompt = false)
        }
    }

    // ---------------------------------------------------------------------
    // 导航
    // ---------------------------------------------------------------------

    fun navigateTo(path: String) {
        val normalized = ExplorerStateLogic.normalizeNavigationPath(path)
        if (normalized == currentState.currentPath) {
            refreshPathContent(normalized, forceScanNetwork = false)
            return
        }
        updateState { state ->
            state.copy(
                backStack = state.backStack + state.currentPath,
                forwardStack = emptyList(),
                currentPath = normalized,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                isLoading = false,
                errorMessage = null
            )
        }
        contentSearchJob?.cancel()
        directoryLoadJob?.cancel()
        recordVisitedFolder(normalized)
        refreshPathContent(normalized, forceScanNetwork = currentState.discoveredHosts.isEmpty())
    }

    fun navigateBack() {
        val state = currentState
        if (state.backStack.isEmpty()) return
        val target = state.backStack.last()
        updateState { s ->
            s.copy(
                backStack = s.backStack.dropLast(1),
                forwardStack = s.forwardStack + s.currentPath,
                currentPath = target,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                isLoading = false,
                errorMessage = null
            )
        }
        contentSearchJob?.cancel()
        directoryLoadJob?.cancel()
        recordVisitedFolder(target)
        refreshPathContent(target, forceScanNetwork = false)
    }

    fun navigateForward() {
        val state = currentState
        if (state.forwardStack.isEmpty()) return
        val target = state.forwardStack.last()
        updateState { s ->
            s.copy(
                backStack = s.backStack + s.currentPath,
                forwardStack = s.forwardStack.dropLast(1),
                currentPath = target,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                isLoading = false,
                errorMessage = null
            )
        }
        contentSearchJob?.cancel()
        directoryLoadJob?.cancel()
        recordVisitedFolder(target)
        refreshPathContent(target, forceScanNetwork = false)
    }

    fun navigateUp() {
        val state = currentState
        val current = state.currentPath
        if (current == ExplorerUiState.THIS_PC_PATH || current == ExplorerUiState.NETWORK_PATH) return
        if (current == "/") {
            navigateTo(ExplorerUiState.THIS_PC_PATH)
            return
        }
        if (current.startsWith(ExplorerUiState.SMB_PREFIX)) {
            val isSmbRoot = state.smbConnections.any {
                it.rootSmbPath.trimEnd('/') == current.trimEnd('/')
            }
            if (isSmbRoot) {
                navigateTo(ExplorerUiState.NETWORK_PATH)
                return
            }
            val relSegments = current.removePrefix(ExplorerUiState.SMB_PREFIX).trim('/').split('/')
            if (relSegments.size <= 2) {
                navigateTo(ExplorerUiState.NETWORK_PATH)
            } else {
                navigateTo(current.substringBeforeLast('/'))
            }
            return
        }
        val isVolumeRoot = state.storageVolumes.any { it.path.trimEnd('/') == current.trimEnd('/') }
        if (isVolumeRoot) {
            navigateTo(ExplorerUiState.THIS_PC_PATH)
            return
        }
        val parent = File(current).parent ?: "/"
        navigateTo(parent)
    }

    fun refresh() {
        shizukuManager.refreshState()
        syncStoragePermissionState(reloadIfGranted = false)
        loadVolumes()
        when {
            currentState.isNetwork -> scanNetwork()
            !currentState.isThisPc -> loadDirectory(currentState.currentPath)
        }
    }

    fun refreshVolumes() {
        shizukuManager.refreshState()
        loadVolumes()
        onToast?.invoke("正在重新扫描存储设备...")
    }

    fun recordVisitedFolder(path: String) {
        if (path.startsWith("winexplorer://") || path.startsWith(ExplorerUiState.SMB_PREFIX)) return
        folderOptionsManager.saveLastPath(path)
        folderOptionsManager.addRecentFolder(path)
        val recents = folderOptionsManager.recentFolders()
        if (currentState.recentFolders != recents) {
            updateState { it.copy(recentFolders = recents) }
        }
    }

    fun refreshPathContent(path: String, forceScanNetwork: Boolean) {
        when (path) {
            ExplorerUiState.THIS_PC_PATH -> loadVolumes()
            ExplorerUiState.NETWORK_PATH -> {
                updateState {
                    it.copy(
                        items = emptyList(),
                        isLoading = false,
                        errorMessage = null,
                        smbConnections = smbManager.getConnections()
                    )
                }
                if (forceScanNetwork) scanNetwork()
            }
            else -> loadDirectory(path)
        }
    }

    // ---------------------------------------------------------------------
    // 标签页
    // ---------------------------------------------------------------------

    private fun ExplorerUiState.withGlobalSettings(global: ExplorerUiState): ExplorerUiState = copy(
        folderOptions = global.folderOptions,
        isCompactView = global.isCompactView,
        showItemCheckBoxes = global.showItemCheckBoxes,
        showFileExtensions = global.showFileExtensions,
        showHiddenFiles = global.showHiddenFiles,
        viewMode = global.viewMode,
        sortColumn = global.sortColumn,
        sortOrder = global.sortOrder,
        groupBy = global.groupBy,
        isSidebarVisible = global.isSidebarVisible,
        clipboard = global.clipboard,
        rightPaneMode = global.rightPaneMode,
        recentFolders = global.recentFolders,
        storageVolumes = global.storageVolumes,
        smbConnections = global.smbConnections,
        lanShareStatus = global.lanShareStatus,
        shizukuState = global.shizukuState,
        serverUid = global.serverUid,
        hasAllFilesAccess = global.hasAllFilesAccess
    )

    /** 切换标签页：恢复该标签页的路径/目录内容/选中/前进后退栈，同时叠加全局显示设置。 */
    fun selectTab(tabId: String) {
        if (tabId == _activeTabId.value) return
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        contentSearchJob?.cancel()
        // 取消上一个标签尚未完成的目录加载，避免其延迟结果/加载态影响切换后的标签
        directoryLoadJob?.cancel()
        // 目标标签若在之前的加载途中被切走（isLoading 保留为 true），切回后重新加载
        val (tabState, pendingReload) = ExplorerStateLogic.resumeTabLoading(tab.state)
        val merged = tabState.withGlobalSettings(currentState)
        _activeTabId.value = tabId
        setState(merged)
        if (pendingReload) {
            loadDirectory(merged.currentPath, allowAutoSafPrompt = false)
        }
    }

    /** 新建标签页：默认打开「此电脑」，继承当前显示设置与权限状态。 */
    fun newTab() {
        val global = currentState
        val fresh = ExplorerUiState(currentPath = ExplorerUiState.THIS_PC_PATH).withGlobalSettings(global)
        contentSearchJob?.cancel()
        // 旧标签的加载被离开时中断：其 isLoading 保留，切回该标签时由 resumeTabLoading 触发重新加载
        directoryLoadJob?.cancel()
        val id = "tab-${++tabIdCounter}"
        val tab = ExplorerTab(id, fresh)
        _tabs.value = _tabs.value + tab
        _activeTabId.value = id
        _uiState.value = fresh
        loadVolumes()
    }

    /** 关闭标签页（至少保留一个标签页）；关闭激活标签时切换到相邻标签。 */
    fun closeTab(tabId: String) {
        val tabs = _tabs.value
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val remaining = tabs.toMutableList().also { it.removeAt(idx) }
        _tabs.value = remaining
        if (tabId == _activeTabId.value) {
            contentSearchJob?.cancel()
            directoryLoadJob?.cancel()
            val next = remaining.getOrElse(idx) { remaining.last() }
            _activeTabId.value = next.id
            val (nextState, pendingReload) = ExplorerStateLogic.resumeTabLoading(next.state)
            setState(nextState)
            if (pendingReload) {
                loadDirectory(nextState.currentPath, allowAutoSafPrompt = false)
            }
        }
    }

    /**
     * 将标签页弹出为独立窗口（新任务窗口）：
     * 完整状态与 originKey 暂存在 TabTransferRegistry，新窗口按 token 领取恢复；
     * 多标签时原窗口移除该标签并保持激活相邻标签；若它是唯一标签则迁移并关闭原窗口。
     */
    fun popOutTab(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val openNewWindow = onOpenNewWindow ?: return
        val merged = tab.state.withGlobalSettings(currentState)
        val path = merged.currentPath
        val token = "pop-${UUID.randomUUID()}"
        TabTransferRegistry.registerPopped(
            TabTransferRegistry.PoppedRecord(
                token = token,
                originKey = tab.originKey,
                state = merged
            )
        )
        val opened = openNewWindow(path, token)
        if (!opened) {
            TabTransferRegistry.removePopped(token)
            return
        }
        onToast?.invoke("已在新窗口中打开：${tabTitleForPath(path)}")
        if (_tabs.value.size <= 1) {
            onFinishWindow?.invoke()
        } else {
            closeTab(tabId)
        }
    }

    // ---------------------------------------------------------------------
    // 跨窗口标签拖拽合并（Windows 11 标签页拖拽语义）
    // ---------------------------------------------------------------------

    /**
     * 任意窗口拖动标签页时调用：登记最新状态并返回拖拽描述。
     * ClipData 只携带 token 与来源窗口 id；目标窗口在落点处通过注册表取出状态。
     */
    fun beginTabMergeDrag(tabId: String): TabDragDescriptor? {
        activeMergeDragToken?.let { stale -> TabTransferRegistry.removeDragPayload(stale) }
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return null
        val merged = tab.state.withGlobalSettings(currentState)
        val token = "drag-${UUID.randomUUID()}"
        TabTransferRegistry.registerDragPayload(
            TabTransferRegistry.DragPayload(
                token = token,
                tabId = tab.id,
                originKey = tab.originKey,
                sourceWindowId = windowId,
                state = merged
            )
        )
        activeMergeDragToken = token
        activeMergeDragOriginKey = tab.originKey
        activeMergeDragTabId = tab.id
        return TabDragDescriptor(token = token, sourceWindowId = windowId, title = tabTitleForPath(merged.currentPath))
    }

    /**
     * 目标窗口接受合并落点：
     * - 拒绝来自自身的拖拽与缺失/不匹配的负载；
     * - 按落点目标标签左/右侧计算插入位置（含同源副本去重，见 TabMergeLogic.buildMergedOrder）；
     * - 恢复来源标签状态（保留导航栈/选择/搜索，叠加目标窗口全局显示设置），切换并聚焦该标签；
     * - 通知来源窗口移除已合并标签（单标签窗口随之关闭）。
     */
    fun acceptTabMergeDrop(
        descriptor: TabDragDescriptor,
        targetTabId: String?,
        side: TabDropSide?
    ): Boolean {
        if (!TabMergeLogic.isAcceptableSource(descriptor.sourceWindowId, windowId)) return false
        val payload = TabTransferRegistry.takeDragPayload(descriptor.token) ?: return false
        if (payload.sourceWindowId != descriptor.sourceWindowId) return false

        val tabs = _tabs.value
        val duplicate = tabs.firstOrNull { it.originKey == payload.originKey }
        val incomingId = duplicate?.id ?: "tab-${++tabIdCounter}"
        val orderedIds = TabMergeLogic.buildMergedOrder(
            existingIds = tabs.map { it.id },
            duplicateId = duplicate?.id,
            incomingId = incomingId,
            targetTabId = targetTabId,
            side = side
        )
        val byId = tabs.associateBy { it.id }
        // 清除来源标签可能残留的加载态，随后由 loadDirectory 重新进入加载
        val restoredState = payload.state.withGlobalSettings(currentState).copy(isLoading = false)
        val incomingTab = ExplorerTab(id = incomingId, state = restoredState, originKey = payload.originKey)
        val mergedTabs = orderedIds.map { id ->
            if (id == incomingId) incomingTab else byId.getValue(id)
        }
        contentSearchJob?.cancel()
        _tabs.value = mergedTabs
        _activeTabId.value = incomingId
        _uiState.value = restoredState
        _keyRequests.update { it.copy(focusWindowTick = it.focusWindowTick + 1) }
        if (!restoredState.isVirtualRoot) {
            loadDirectory(restoredState.currentPath, allowAutoSafPrompt = false)
        } else {
            loadVolumes()
        }
        TabTransferRegistry.reportMergeOutcome(
            token = payload.token,
            accepted = true,
            sourceWindowId = payload.sourceWindowId,
            targetWindowId = windowId,
            originKey = payload.originKey
        )
        onToast?.invoke("已合并标签页：${tabTitleForPath(restoredState.currentPath)}")
        return true
    }

    /**
     * 拖拽过程中即分离：标签离开原始位置达到分离距离（来源窗口根视图检测，见 TabMergeLogic）时调用，
     * 立即清理当前拖拽负载并弹出独立窗口（无需等待松手；系统拖拽会话由来源窗口主动取消）。
     */
    fun detachTabDuringDrag(token: String) {
        if (activeMergeDragToken != token) return
        val draggedTabId = activeMergeDragTabId
        clearActiveMergeDrag()
        TabTransferRegistry.removeDragPayload(token)
        if (draggedTabId != null && _tabs.value.any { it.id == draggedTabId }) {
            popOutTab(draggedTabId)
        }
    }

    /**
     * 来源窗口的拖拽会话结束（系统 ACTION_DRAG_ENDED）：
     * - 已被其他窗口接受 → 由 handleMergeOutcomes 处理；
     * - 未被接受且满足分离条件（拖出过来源窗口，或最终位置距原始位置达到分离距离）
     *   → 分离为独立窗口（等价 Windows 拖出标签新建窗口）；
     * - 未满足分离条件（在原始位置附近松手/取消）→ 清除拖拽状态，标签保持原样。
     *
     * 延迟 220ms 再判定，确保目标窗口先完成 onDrop 并写回合并结果。
     */
    fun onTabMergeDragEnded(token: String, shouldDetach: Boolean) {
        if (activeMergeDragToken != token) return
        viewModelScope.launch {
            delay(220)
            if (activeMergeDragToken != token) return@launch
            val draggedTabId = activeMergeDragTabId
            clearActiveMergeDrag()
            TabTransferRegistry.removeDragPayload(token)
            if (shouldDetach &&
                draggedTabId != null &&
                _tabs.value.any { it.id == draggedTabId }
            ) {
                popOutTab(draggedTabId)
            }
        }
    }

    /** 清除当前拖拽会话的本地跟踪状态（不触碰注册表） */
    private fun clearActiveMergeDrag() {
        activeMergeDragToken = null
        activeMergeDragOriginKey = null
        activeMergeDragTabId = null
    }

    /** 切换到下一个标签页（Ctrl+Tab 循环）。 */
    fun nextTab() {
        val tabs = _tabs.value
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == _activeTabId.value }
        val next = tabs[(idx + 1) % tabs.size]
        selectTab(next.id)
    }

    // ---------------------------------------------------------------------
    // 视图 / 排序 / 文件夹选项
    // ---------------------------------------------------------------------

    fun toggleSidebar() {
        updateState { it.copy(isSidebarVisible = !it.isSidebarVisible) }
    }

    fun toggleCompactView() {
        val next = !currentState.isCompactView
        val options = currentState.folderOptions.copy(compactView = next)
        folderOptionsManager.save(options)
        updateState { it.copy(isCompactView = next, folderOptions = options) }
    }

    fun toggleItemCheckBoxes() {
        val next = !currentState.showItemCheckBoxes
        val options = currentState.folderOptions.copy(showItemCheckBoxes = next)
        folderOptionsManager.save(options)
        updateState { it.copy(showItemCheckBoxes = next, folderOptions = options) }
    }

    fun toggleFileExtensions() {
        val next = !currentState.showFileExtensions
        val options = currentState.folderOptions.copy(hideFileExtensions = !next)
        folderOptionsManager.save(options)
        updateState { it.copy(showFileExtensions = next, folderOptions = options) }
    }

    fun toggleHiddenFiles() {
        val next = !currentState.showHiddenFiles
        val options = currentState.folderOptions.copy(showHiddenFiles = next)
        folderOptionsManager.save(options)
        updateState { it.copy(showHiddenFiles = next, folderOptions = options) }
    }

    fun updateFolderOptions(options: FolderOptionsState) {
        folderOptionsManager.save(options)
        updateState {
            it.copy(
                folderOptions = options,
                isCompactView = options.compactView,
                showItemCheckBoxes = options.showItemCheckBoxes,
                showFileExtensions = !options.hideFileExtensions,
                showHiddenFiles = options.showHiddenFiles
            )
        }
        if (options.searchContent) {
            scheduleContentSearch(currentState.searchQuery)
        } else if (currentState.contentMatches.isNotEmpty()) {
            updateState { it.copy(contentMatches = emptySet()) }
        }
    }

    fun applyViewToAllFolders() {
        val state = currentState
        folderOptionsManager.saveViewDefaults(
            FolderViewDefaults(
                viewMode = state.viewMode,
                sortColumn = state.sortColumn,
                sortOrder = state.sortOrder,
                groupBy = state.groupBy
            )
        )
    }

    fun resetFolderViews() {
        folderOptionsManager.clearViewDefaults()
        val options = currentState.folderOptions.copy(
            compactView = false,
            showItemCheckBoxes = false,
            hideFileExtensions = false,
            showHiddenFiles = false
        )
        folderOptionsManager.save(options)
        updateState {
            it.copy(
                folderOptions = options,
                viewMode = ViewMode.DETAILS,
                sortColumn = SortColumn.NAME,
                sortOrder = SortOrder.ASCENDING,
                groupBy = GroupByColumn.NONE,
                isCompactView = false,
                showItemCheckBoxes = false,
                showFileExtensions = true,
                showHiddenFiles = false
            )
        }
    }

    fun clearExplorerHistory() {
        folderOptionsManager.clearHistory()
        updateState { it.copy(recentFolders = emptyList()) }
    }

    fun setViewMode(mode: ViewMode) {
        updateState { it.copy(viewMode = mode) }
    }

    fun setRightPaneMode(mode: RightPaneMode) {
        updateState { it.copy(rightPaneMode = mode) }
    }

    fun setSort(column: SortColumn, order: SortOrder) {
        updateState { it.copy(sortColumn = column, sortOrder = order) }
    }

    fun setGroupBy(groupBy: GroupByColumn) {
        updateState { it.copy(groupBy = groupBy) }
    }

    fun onSortHeaderClick(column: SortColumn) {
        val state = currentState
        val (newColumn, newOrder) = ExplorerStateLogic.nextSortState(
            state.sortColumn,
            state.sortOrder,
            column
        )
        updateState { it.copy(sortColumn = newColumn, sortOrder = newOrder) }
    }

    // ---------------------------------------------------------------------
    // 搜索
    // ---------------------------------------------------------------------

    fun onSearchQueryChange(query: String) {
        updateState {
            it.copy(
                searchQuery = query,
                contentMatches = if (query.isBlank()) emptySet() else it.contentMatches
            )
        }
        scheduleContentSearch(query)
    }

    fun cancelContentSearch() {
        contentSearchJob?.cancel()
    }

    /**
     * 「始终搜索文件名和内容」：
     * - 文本/代码/配置类文件（流式解码，支持 UTF-8 / UTF-16 / GBK），本地 ≤32 MB
     * - Office Open XML 文档（docx / xlsx / pptx）提取正文 XML 检索
     * - 本地受限目录经 Shizuku / SAF 读取流；SMB 路径下载 ≤4 MB 候选文件到临时缓存后检索
     */
    fun scheduleContentSearch(rawQuery: String) {
        contentSearchJob?.cancel()
        val query = rawQuery.trim()
        if (query.isEmpty() || !currentState.folderOptions.searchContent) {
            if (currentState.contentMatches.isNotEmpty()) {
                updateState { it.copy(contentMatches = emptySet()) }
            }
            return
        }
        val snapshot = currentState.items
        val localCandidates = snapshot.filter { item ->
            !item.isDirectory &&
                !item.path.startsWith(ExplorerUiState.SMB_PREFIX) &&
                ContentSearch.isSearchableExtension(item.extension) &&
                item.size in 1L..ContentSearch.MAX_LOCAL_BYTES
        }
        val smbCandidates = snapshot.filter { item ->
            !item.isDirectory &&
                item.path.startsWith(ExplorerUiState.SMB_PREFIX) &&
                ContentSearch.isSearchableExtension(item.extension) &&
                item.size in 1L..ContentSearch.MAX_SMB_BYTES
        }
        val cacheDir = getApplication<Application>().cacheDir
        contentSearchJob = viewModelScope.launch {
            delay(250)
            val matches = withContext(Dispatchers.IO) {
                val result = HashSet<String>()
                val activeCheck: () -> Boolean = { isActive }
                for (item in localCandidates) {
                    if (!isActive) break
                    val hit = runCatching {
                        val direct = File(item.path).takeIf {
                            it.isFile && it.canRead() && it.length() <= ContentSearch.MAX_LOCAL_BYTES
                        }
                        if (direct != null) {
                            ContentSearch.searchFile(
                                direct,
                                item.extension,
                                query,
                                ContentSearch.MAX_LOCAL_BYTES,
                                activeCheck
                            )
                        } else {
                            val stream = shizukuManager.openReadStreamSync(item.path).getOrNull()
                                ?: return@runCatching false
                            stream.use {
                                ContentSearch.searchStream(
                                    it,
                                    item.extension,
                                    query,
                                    ContentSearch.MAX_LOCAL_BYTES,
                                    activeCheck
                                )
                            }
                        }
                    }.getOrDefault(false)
                    if (hit) result.add(item.path)
                }
                if (smbCandidates.isNotEmpty()) {
                    val tempDir = File(cacheDir, "content_search").apply { mkdirs() }
                    for (item in smbCandidates) {
                        if (!isActive) break
                        val tempFile = File(tempDir, "search_${System.nanoTime()}_${item.name.hashCode()}")
                        try {
                            val downloaded = smbManager.downloadToLocalFile(item.path, tempFile).getOrNull()
                            if (downloaded != null &&
                                ContentSearch.searchFile(
                                    downloaded,
                                    item.extension,
                                    query,
                                    ContentSearch.MAX_SMB_BYTES,
                                    activeCheck
                                )
                            ) {
                                result.add(item.path)
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { if (tempFile.exists()) tempFile.delete() }
                        }
                    }
                }
                result
            }
            if (!isActive) return@launch
            if (currentState.searchQuery.trim() == query) {
                updateState { it.copy(contentMatches = matches) }
            }
        }
    }

    // ---------------------------------------------------------------------
    // 选择与剪贴板
    // ---------------------------------------------------------------------

    fun onItemClick(item: FileItemParcel, ctrlPressed: Boolean, shiftPressed: Boolean) {
        val state = currentState
        val result = ExplorerStateLogic.selectionAfterItemClick(
            visiblePaths = state.visibleItems.map { it.path },
            clickedPath = item.path,
            currentSelection = state.selectedPaths,
            lastAnchorPath = state.lastSelectedAnchorPath,
            ctrlPressed = ctrlPressed,
            shiftPressed = shiftPressed
        )
        updateState { s ->
            s.copy(
                selectedPaths = result.selectedPaths,
                lastSelectedAnchorPath = result.anchorPath ?: s.lastSelectedAnchorPath
            )
        }
    }

    fun onItemToggleCheck(item: FileItemParcel) {
        updateState { state ->
            val next = ExplorerStateLogic.toggleItemInSelection(state.selectedPaths, item.path)
            state.copy(selectedPaths = next, lastSelectedAnchorPath = item.path)
        }
    }

    fun clearSelection() {
        if (currentState.selectedPaths.isNotEmpty()) {
            updateState { it.copy(selectedPaths = emptySet(), lastSelectedAnchorPath = null) }
        }
    }

    fun selectAll() {
        if (currentState.isVirtualRoot) return
        val allPaths = currentState.visibleItems.map { it.path }.toSet()
        updateState { it.copy(selectedPaths = allPaths) }
    }

    fun copySelected() {
        val items = currentState.selectedItems
        if (items.isEmpty()) return
        updateState { it.copy(clipboard = ClipboardState(items = items, mode = ClipboardMode.COPY)) }
        onToast?.invoke("已复制 ${items.size} 个项目")
    }

    fun cutSelected() {
        val items = currentState.selectedItems
        if (items.isEmpty()) return
        updateState { it.copy(clipboard = ClipboardState(items = items, mode = ClipboardMode.CUT)) }
        onToast?.invoke("已剪切 ${items.size} 个项目")
    }

    // ---------------------------------------------------------------------
    // 目录加载 / 存储卷
    // ---------------------------------------------------------------------

    fun loadVolumes(autoAuthorizeNew: Boolean = false) {
        viewModelScope.launch {
            performLoadVolumes(autoAuthorizeNew = autoAuthorizeNew)
        }
    }

    private suspend fun performLoadVolumes(autoAuthorizeNew: Boolean): Boolean {
        val volumes = shizukuManager.discoverStorageVolumes()
        updateState {
            it.copy(
                storageVolumes = volumes,
                smbConnections = smbManager.getConnections()
            )
        }
        val currentExtIds = volumes.filter { !it.isPrimary }.map { it.id.lowercase() }.toSet()
        safPromptedVolumeIds.retainAll(currentExtIds)

        val previousIds = knownExternalVolumeIds
        // 累积记录已发现过的外置卷 id：Shizuku 服务重连/卷扫描结果偶发缺少某卷时，
        // 不把它误判为「新插入设备」而反复触发自动授权或弹出 SAF 选择器。
        knownExternalVolumeIds = (previousIds ?: emptySet()) + currentExtIds
        if (previousIds == null) {
            return false
        }

        val newlyMounted = volumes.filter { !it.isPrimary && it.id.lowercase() !in previousIds }
        if (newlyMounted.isEmpty()) {
            return false
        }

        if (autoAuthorizeNew) {
            val targetVol = newlyMounted.first()
            var accessible = shizukuManager.canAccessVolume(targetVol)
            if (!accessible && !checkHasAllFilesAccess() &&
                currentState.shizukuState == ShizukuConnectionState.CONNECTED
            ) {
                shizukuManager.tryAutoGrantStoragePermissions()
                syncStoragePermissionState(reloadIfGranted = false)
                val refreshed = shizukuManager.discoverStorageVolumes()
                updateState { it.copy(storageVolumes = refreshed) }
                val refreshedVol = refreshed.firstOrNull { it.id.equals(targetVol.id, ignoreCase = true) } ?: targetVol
                accessible = shizukuManager.canAccessVolume(refreshedVol)
            }
            if (!accessible &&
                targetVol.id.lowercase() !in safPromptedVolumeIds &&
                canLaunchSafPicker()
            ) {
                launchSafAccessPicker(targetVol.path)
            } else if (accessible && !currentState.isVirtualRoot && !currentState.isSmbPath && currentState.errorMessage != null) {
                loadDirectory(currentState.currentPath, allowAutoSafPrompt = false)
            }
        }
        return true
    }

    fun scheduleVolumeRescan(expectNewVolume: Boolean) {
        volumeRescanJob?.cancel()
        volumeRescanJob = viewModelScope.launch {
            val delaysMs = if (expectNewVolume) longArrayOf(0L, 900L, 2200L, 4000L) else longArrayOf(0L, 500L)
            for (d in delaysMs) {
                if (d > 0L) delay(d)
                val foundNew = performLoadVolumes(autoAuthorizeNew = expectNewVolume)
                if (expectNewVolume && foundNew) {
                    break
                }
            }
        }
    }

    private fun launchSafAccessPicker(targetPath: String) {
        val normTarget = targetPath.trimEnd('/')
        val state = currentState
        val vol = state.storageVolumes.firstOrNull {
            !it.isPrimary && (normTarget == it.path.trimEnd('/') || normTarget.startsWith("${it.path.trimEnd('/')}/"))
        }
        val volId = vol?.id ?: shizukuManager.safManager.extractVolumeId(targetPath)
        if (!volId.isNullOrBlank()) {
            safPromptedVolumeIds.add(volId.lowercase())
        }
        onSafAccessRequested?.invoke(targetPath, volId)
    }

    /** 用户主动请求外置存储 SAF 访问授权 */
    fun requestSafAccess(targetPath: String) {
        launchSafAccessPicker(targetPath)
    }

    fun loadDirectory(path: String, allowAutoSafPrompt: Boolean = true) {
        directoryLoadJob?.cancel()
        officeAuthorJob?.cancel()
        when {
            path == ExplorerUiState.THIS_PC_PATH -> {
                loadVolumes()
                return
            }
            path == ExplorerUiState.NETWORK_PATH -> {
                updateState {
                    it.copy(
                        items = emptyList(),
                        isLoading = false,
                        errorMessage = null,
                        smbConnections = smbManager.getConnections()
                    )
                }
                return
            }
        }

        directoryLoadJob = viewModelScope.launch {
            updateState { it.copy(isLoading = true, errorMessage = null) }
            val result = if (path.startsWith(ExplorerUiState.SMB_PREFIX)) {
                smbManager.listDirectory(path)
            } else {
                shizukuManager.listDirectory(path)
            }
            // 目录已切换或任务已被取消：丢弃过期结果，避免旧目录覆盖新目录
            if (!isActive || currentState.currentPath != path) return@launch
            result
                .onSuccess { items ->
                    if (!isActive || currentState.currentPath != path) return@onSuccess
                    updateState {
                        it.copy(
                            items = items,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                    enrichOfficeAuthors(path, items)
                }
                .onFailure { err ->
                    if (!isActive || currentState.currentPath != path) return@onFailure
                    updateState {
                        it.copy(
                            items = emptyList(),
                            isLoading = false,
                            errorMessage = err.message ?: "无法读取目录"
                        )
                    }
                    if (allowAutoSafPrompt &&
                        !path.startsWith(ExplorerUiState.SMB_PREFIX) &&
                        canLaunchSafPicker()
                    ) {
                        val normPath = path.trimEnd('/')
                        val matchedVol = currentState.storageVolumes.firstOrNull {
                            !it.isPrimary && (normPath == it.path.trimEnd('/') || normPath.startsWith("${it.path.trimEnd('/')}/"))
                        }
                        val volId = matchedVol?.id ?: shizukuManager.safManager.extractVolumeId(path)
                        if (!volId.isNullOrBlank() &&
                            !shizukuManager.safManager.hasGrantForVolume(volId) &&
                            volId.lowercase() !in safPromptedVolumeIds
                        ) {
                            launchSafAccessPicker(path)
                        }
                    }
                }
        }
    }

    /**
     * 目录列表先以系统所有者快速返回；Office 文档的作者元数据在后台异步解析并合并回列表，
     * 避免大量 docx / xlsx / pptx 在枚举阶段同步打开压缩包拖慢目录显示。
     */
    private fun enrichOfficeAuthors(path: String, items: List<FileItemParcel>) {
        if (path.startsWith(ExplorerUiState.SMB_PREFIX)) return
        val targets = items.filter { !it.isDirectory && it.extension in OFFICE_AUTHOR_EXTENSIONS }
        if (targets.isEmpty()) return
        officeAuthorJob?.cancel()
        officeAuthorJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                val map = HashMap<String, String>()
                for (item in targets) {
                    if (!isActive) break
                    val file = File(item.path)
                    if (!file.isFile || !file.canRead()) continue
                    val creator = runCatching { FileMetadata.officeCreatorOf(file) }.getOrNull().orEmpty()
                    if (creator.isNotBlank()) map[item.path] = creator
                }
                map
            }
            if (resolved.isEmpty() || !isActive || currentState.currentPath != path) return@launch
            var changed = false
            val updated = currentState.items.map { item ->
                val creator = resolved[item.path]
                if (creator != null && creator != item.author) {
                    changed = true
                    item.copy(author = creator)
                } else {
                    item
                }
            }
            if (changed && currentState.currentPath == path) {
                updateState { it.copy(items = updated) }
            }
        }
    }

    fun scanNetwork() {
        networkScanJob?.cancel()
        networkScanJob = viewModelScope.launch {
            updateState { it.copy(isScanningNetwork = true) }
            val hosts = try {
                LanDiscoveryManager.scanLanHosts(getApplication())
            } catch (_: Exception) {
                emptyList()
            }
            updateState {
                it.copy(
                    discoveredHosts = hosts,
                    isScanningNetwork = false
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // 硬件快捷键请求计数
    // ---------------------------------------------------------------------

    fun requestDeleteConfirmation() {
        if (currentState.isVirtualRoot || currentState.selectedItems.isEmpty()) return
        _keyRequests.update { it.copy(deleteTick = it.deleteTick + 1) }
    }

    fun requestRenameDialog() {
        _keyRequests.update { it.copy(renameTick = it.renameTick + 1) }
    }

    fun requestNewFolderDialog() {
        _keyRequests.update { it.copy(newFolderTick = it.newFolderTick + 1) }
    }

    fun requestPropertiesDialog() {
        _keyRequests.update { it.copy(propertiesTick = it.propertiesTick + 1) }
    }

    fun requestEditPath() {
        _keyRequests.update { it.copy(editPathTick = it.editPathTick + 1) }
    }

    fun requestFocusSearch() {
        _keyRequests.update { it.copy(focusSearchTick = it.focusSearchTick + 1) }
    }
}
