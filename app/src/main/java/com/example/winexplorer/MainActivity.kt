package com.example.winexplorer

import com.example.winexplorer.TabDragDescriptor
import com.example.winexplorer.TabDropSide
import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.FocusRequester
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import androidx.lifecycle.lifecycleScope
import com.example.winexplorer.network.LanShareCoordinator
import com.example.winexplorer.network.SmbClientManager
import java.io.FileInputStream
import com.example.winexplorer.network.WebDavClientManager
import com.example.winexplorer.ui.OfficeCreatedPathDialog
import com.example.winexplorer.ui.OpenWithDialog
import com.example.winexplorer.ui.ArchiveBrowserDialog
import com.example.winexplorer.ui.SpaceAnalysisDialog
import com.example.winexplorer.ui.TerminalDialog
import com.example.winexplorer.ui.TextEditorDialog
import com.example.winexplorer.ui.WinExplorerActions
import com.example.winexplorer.ui.WinExplorerScreen
import com.example.winexplorer.ui.theme.WinExplorerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

/** 新窗口启动时携带的目标文件夹路径（由「在不同窗口中打开不同的文件夹」触发） */
private const val EXTRA_START_PATH = "com.example.winexplorer.extra.START_PATH"
/** 标签页拖出时携带的注册表 token：新窗口据此恢复完整标签状态 */
private const val EXTRA_POPOUT_TOKEN = "com.example.winexplorer.extra.POPOUT_TOKEN"

class MainActivity : ComponentActivity() {

    private val viewModel: ExplorerViewModel by viewModels()
    private lateinit var shizukuManager: ShizukuServiceManager
    private lateinit var defaultAppManager: DefaultAppManager
    private lateinit var smbManager: SmbClientManager
    private lateinit var webDavManager: WebDavClientManager
    private lateinit var fontSettingsManager: FontSettingsManager
    private var appFontFamily by mutableStateOf<FontFamily?>(null)
    private var retainedAppShizuku = false

    private lateinit var actions: WinExplorerActions

    /** 主窗口内是否有 Compose 文本输入框正在编辑（地址栏/搜索框），用于避免快捷键抢占文字编辑按键 */
    private var mainTextInputFocused by mutableStateOf(false)

    private companion object {
        val LIST_NAV_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END
        )
    }

    /** 当前激活标签页的状态（由 ExplorerViewModel 的 StateFlow 承载，写入时同步回标签页快照） */
    private var uiState: ExplorerUiState
        get() = viewModel.currentState
        set(value) = viewModel.setState(value)

    private val tabs: List<ExplorerTab>
        get() = viewModel.tabs.value

    private val activeTabId: String
        get() = viewModel.activeTabId.value

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val allFilesAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel.syncStoragePermissionState(reloadIfGranted = true)
    }

    private val legacyStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.syncStoragePermissionState(reloadIfGranted = true)
    }

    private val safAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == RESULT_OK && uri != null) {
            val savedId = shizukuManager.safManager.saveGrantedTreeUri(uri, viewModel.pendingSafVolumeId)
            viewModel.pendingSafVolumeId = null
            if (savedId != null) {
                viewModel.loadVolumes(autoAuthorizeNew = false)
                if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                    viewModel.loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
                }
            } else {
                showToast("无法识别所选外置设备目录")
            }
        } else {
            viewModel.pendingSafVolumeId = null
        }
    }

    private val mediaMountReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val expectMount = action == Intent.ACTION_MEDIA_MOUNTED || action == Intent.ACTION_MEDIA_CHECKING
            viewModel.scheduleVolumeRescan(expectNewVolume = expectMount)
        }
    }

    private val usbAndVolumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                "android.os.storage.action.VOLUME_STATE_CHANGED" -> {
                    viewModel.scheduleVolumeRescan(expectNewVolume = true)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    viewModel.scheduleVolumeRescan(expectNewVolume = false)
                }
            }
        }
    }

    private val wpsFileSyncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action != OfficeTemplateHelper.WPS_ACTION_SAVE &&
                action != OfficeTemplateHelper.WPS_ACTION_CLOSE
            ) {
                return
            }
            val savedPath = intent.getStringExtra("SavePath")
                ?: intent.getStringExtra("CurrentPath")
                ?: intent.getStringExtra("CloseFile")
                ?: return
            val targetPath = viewModel.activeWpsEditTargetPath ?: return
            if (savedPath == targetPath || targetPath.startsWith(ExplorerUiState.SMB_PREFIX) ||
                targetPath.startsWith(ExplorerUiState.WEBDAV_PREFIX)
            ) return

            lifecycleScope.launch(Dispatchers.IO) {
                val input = shizukuManager.openReadStreamSync(savedPath).getOrNull() ?: return@launch
                val destDir = targetPath.trimEnd('/').substringBeforeLast('/', "")
                val destName = targetPath.trimEnd('/').substringAfterLast('/')
                if (destDir.isEmpty() || destName.isEmpty()) {
                    input.close()
                    return@launch
                }
                val writeRes = input.use { stream ->
                    shizukuManager.writeStreamSync(
                        destDirPath = destDir,
                        fileName = destName,
                        input = stream,
                        overwrite = true
                    )
                }
                if (writeRes.isSuccess) {
                    withContext(Dispatchers.Main) {
                        if (!uiState.isVirtualRoot && !uiState.isSmbPath &&
                            uiState.currentPath.trimEnd('/') == destDir.trimEnd('/')
                        ) {
                            viewModel.loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
                        }
                    }
                }
            }
        }
    }

    private val storageVolumeCallback: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) {
                runOnUiThread {
                    val mounted = volume.state == Environment.MEDIA_MOUNTED ||
                        volume.state == Environment.MEDIA_MOUNTED_READ_ONLY ||
                        volume.state == Environment.MEDIA_CHECKING
                    viewModel.scheduleVolumeRescan(expectNewVolume = mounted)
                }
            }
        }
    } else {
        null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as WinExplorerApp
        shizukuManager = viewModel.shizukuManager
        defaultAppManager = viewModel.defaultAppManager
        smbManager = viewModel.smbManager
        webDavManager = viewModel.webDavManager
        fontSettingsManager = viewModel.fontSettingsManager
        appFontFamily = runCatching {
            fontSettingsManager.resolveFontFamily(fontSettingsManager.loadState())
        }.getOrNull()

        val folderOptionsManager = viewModel.folderOptionsManager
        val folderOptions = folderOptionsManager.load()
        val viewDefaults = folderOptionsManager.loadViewDefaults()
        val restoredPath = if (folderOptions.restoreLastFolder) {
            folderOptionsManager.lastPath()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val requestedStartPath = intent?.getStringExtra(EXTRA_START_PATH)
            ?.takeIf { it.isNotBlank() }
        val popOutToken = intent?.getStringExtra(EXTRA_POPOUT_TOKEN)
            ?.takeIf { it.isNotBlank() }
        val startPath = requestedStartPath ?: restoredPath ?: when (folderOptions.startLocation) {
            StartLocation.QUICK_ACCESS -> ExplorerUiState.DEFAULT_ROOT_PATH
            StartLocation.THIS_PC -> ExplorerUiState.THIS_PC_PATH
        }
        viewModel.initialize(startPath, folderOptions, viewDefaults, popOutToken)

        app.retainShizukuClient()
        retainedAppShizuku = true

        viewModel.onToast = { message -> showToast(message) }
        viewModel.onOpenNewWindow = { path, token -> openFolderInNewWindow(path, token) }
        viewModel.onFinishWindow = { finishAndRemoveTask() }
        viewModel.onSafAccessRequested = { path, volId ->
            viewModel.pendingSafVolumeId = volId
            try {
                safAccessLauncher.launch(shizukuManager.safManager.buildOpenDocumentTreeIntent(volId ?: path))
            } catch (_: Exception) {
                showToast("无法拉起系统文件授权选择器")
            }
        }
        viewModel.canLaunchSafPicker = {
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        registerStorageHotPlugListeners()

        actions = createExplorerActions()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle(lifecycle)
            val tabs by viewModel.tabs.collectAsStateWithLifecycle(lifecycle)
            val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle(lifecycle)
            val keyRequests by viewModel.keyRequests.collectAsStateWithLifecycle(lifecycle)
            val openWithState by viewModel.openWithState.collectAsStateWithLifecycle(lifecycle)
            val officeCreatedDialogState by viewModel.officeCreatedDialogState.collectAsStateWithLifecycle(lifecycle)
            val textEditorState by viewModel.textEditorState.collectAsStateWithLifecycle(lifecycle)
            val archiveBrowserState by viewModel.archiveBrowserState.collectAsStateWithLifecycle(lifecycle)
            val terminalState by viewModel.terminalState.collectAsStateWithLifecycle(lifecycle)
            val spaceAnalysisState by viewModel.spaceAnalysisState.collectAsStateWithLifecycle(lifecycle)
            val connectionState by shizukuManager.connectionState.collectAsStateWithLifecycle(lifecycle)
            val serverUid by shizukuManager.serverUid.collectAsStateWithLifecycle(lifecycle)
            val lanShareStatus by LanShareCoordinator.status.collectAsStateWithLifecycle(lifecycle)
            val focusRequester = remember { FocusRequester() }

            LaunchedEffect(connectionState, serverUid) {
                viewModel.onShizukuConnectionChanged(connectionState, serverUid)
            }

            LaunchedEffect(lanShareStatus) {
                viewModel.onLanShareStatusChanged(lanShareStatus)
            }

            LaunchedEffect(Unit) {
                viewModel.onInitialLoad()
                focusRequester.requestFocus()
            }

            // 合并标签页后把输入焦点交回目标窗口（激活的标签页已由 ViewModel 切换）
            LaunchedEffect(keyRequests.focusWindowTick) {
                if (keyRequests.focusWindowTick > 0) {
                    focusRequester.requestFocus()
                }
            }

            BackHandler(
                enabled = uiState.searchQuery.isNotEmpty() ||
                    uiState.selectedPaths.isNotEmpty() ||
                    uiState.backStack.isNotEmpty()
            ) {
                when {
                    uiState.searchQuery.isNotEmpty() -> {
                        viewModel.updateState { it.copy(searchQuery = "") }
                    }
                    uiState.selectedPaths.isNotEmpty() -> {
                        actions.clearSelection()
                    }
                    uiState.backStack.isNotEmpty() -> {
                        actions.navigateBack()
                    }
                }
            }

            val systemDensity = LocalDensity.current
            val windowSize = LocalWindowInfo.current.containerSize
            val displayOptions = uiState.folderOptions
            val uiScale = DisplaySettingsLogic.computeUiScale(
                displayOptions.uiScaleMode,
                windowSize.width,
                windowSize.height,
                systemDensity.density
            )
            val scaledDensity = Density(systemDensity.density * uiScale, systemDensity.fontScale)

            LaunchedEffect(displayOptions.frameRateLimit) {
                applyFrameRateLimit(displayOptions.frameRateLimit)
            }

            CompositionLocalProvider(LocalDensity provides scaledDensity) {
            WinExplorerTheme(fontFamily = appFontFamily) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusable()
                ) {
                    WinExplorerScreen(
                        state = uiState,
                        actions = actions,
                        focusRequester = focusRequester,
                        windowId = viewModel.windowId,
                        tabs = tabs.map { tab ->
                            ExplorerTabUi(
                                id = tab.id,
                                title = tabTitleForPath(tab.state.currentPath),
                                path = tab.state.currentPath
                            )
                        },
                        activeTabId = activeTabId,
                        onFontSettingsApplied = {
                            appFontFamily = runCatching {
                                fontSettingsManager.resolveFontFamily(fontSettingsManager.loadState())
                            }.getOrNull()
                        },
                        onTextInputFocusChanged = { mainTextInputFocused = it },
                        deleteKeyRequestTick = keyRequests.deleteTick,
                        renameKeyRequestTick = keyRequests.renameTick,
                        newFolderKeyRequestTick = keyRequests.newFolderTick,
                        propertiesKeyRequestTick = keyRequests.propertiesTick,
                        editPathRequestTick = keyRequests.editPathTick,
                        focusSearchRequestTick = keyRequests.focusSearchTick
                    )

                    val picker = openWithState
                    if (picker != null) {
                        OpenWithDialog(
                            state = picker,
                            onDismiss = { viewModel.setOpenWithState(null) },
                            onLaunchOnce = { chosen ->
                                val uri = viewModel.pendingPreviewUri
                                viewModel.setOpenWithState(null)
                                if (uri != null) {
                                    launchWithComponent(picker.item, uri, chosen.componentName)
                                }
                            },
                            onLaunchAlways = { chosen ->
                                defaultAppManager.setDefaultComponent(picker.item.name, chosen.componentName)
                                val ext = picker.item.extension.ifEmpty { "此类型" }
                                showToast("已将 ${chosen.label} 设为 .$ext 默认打开方式")
                                val uri = viewModel.pendingPreviewUri
                                val shouldLaunch = !picker.isDefaultPickerMode
                                viewModel.setOpenWithState(null)
                                if (shouldLaunch && uri != null) {
                                    launchWithComponent(picker.item, uri, chosen.componentName)
                                }
                            },
                            onClearDefault = {
                                defaultAppManager.clearDefaultComponent(picker.item.name)
                                showToast("已清除默认打开方式")
                                val uri = viewModel.pendingPreviewUri
                                if (uri != null) {
                                    val refreshedApps = defaultAppManager.queryAppsForFile(picker.item.name, uri)
                                    viewModel.setOpenWithState(
                                        picker.copy(
                                            apps = refreshedApps,
                                            currentDefaultLabel = null
                                        )
                                    )
                                } else {
                                    viewModel.setOpenWithState(null)
                                }
                            },
                            onFallbackSystemChooser = {
                                val uri = viewModel.pendingPreviewUri
                                viewModel.setOpenWithState(null)
                                if (uri != null) {
                                    launchSystemChooser(picker.item, uri)
                                }
                            }
                        )
                    }

                    val editor = textEditorState
                    if (editor != null) {
                        TextEditorDialog(
                            state = editor,
                            onTextChange = viewModel::updateTextEditorText,
                            onSave = viewModel::saveTextEditor,
                            onClose = viewModel::closeTextEditor
                        )
                    }

                    val archiveBrowser = archiveBrowserState
                    if (archiveBrowser != null) {
                        ArchiveBrowserDialog(
                            state = archiveBrowser,
                            onQueryChange = viewModel::setArchiveQuery,
                            onToggleSelect = viewModel::toggleArchiveSelected,
                            onPreview = viewModel::previewArchiveEntry,
                            onClosePreview = viewModel::closeArchivePreview,
                            onSelectAll = viewModel::selectAllArchiveFiles,
                            onClearSelection = viewModel::clearArchiveSelection,
                            onExtract = viewModel::extractArchiveSelected,
                            onCancelExtract = viewModel::cancelArchiveExtract,
                            onClose = viewModel::closeArchiveBrowser
                        )
                    }

                    if (terminalState.isOpen) {
                        TerminalDialog(
                            state = terminalState,
                            onInputChange = viewModel::updateTerminalInput,
                            onSubmit = viewModel::runTerminalCommand,
                            onQuickCommand = viewModel::runTerminalQuickCommand,
                            onClear = viewModel::clearTerminal,
                            onClose = viewModel::closeTerminal
                        )
                    }

                    if (spaceAnalysisState.isOpen) {
                        SpaceAnalysisDialog(
                            state = spaceAnalysisState,
                            onFilterChange = viewModel::updateSpaceFilter,
                            onRescan = viewModel::rescanSpaceAnalysis,
                            onCancelScan = viewModel::cancelSpaceScan,
                            onStartDuplicateScan = viewModel::startDuplicateScan,
                            onToggleDuplicate = viewModel::toggleDuplicateSelection,
                            onDeleteSelectedDuplicates = viewModel::deleteSelectedDuplicates,
                            onLocate = { file ->
                                viewModel.closeSpaceAnalysis()
                                viewModel.navigateTo(file.path.substringBeforeLast('/', "").ifEmpty { "/" })
                            },
                            onClose = viewModel::closeSpaceAnalysis
                        )
                    }

                    val officeCreated = officeCreatedDialogState
                    if (officeCreated != null) {
                        OfficeCreatedPathDialog(
                            state = officeCreated,
                            onDismiss = { viewModel.setOfficeCreatedDialogState(null) },
                            onCopyPath = { copyText ->
                                val cm = getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("path", copyText))
                                showToast("已复制地址: $copyText")
                            },
                            onOpenWithWps = {
                                val uri = officeCreated.fallbackUri
                                viewModel.setOfficeCreatedDialogState(null)
                                if (uri != null) {
                                    viewModel.activeWpsEditTargetPath = officeCreated.item.path
                                    viewModel.pendingRefreshAfterExternalEdit = true
                                    val ok = OfficeTemplateHelper.launchWpsEditor(
                                        this@MainActivity,
                                        uri,
                                        officeCreated.mimeType
                                    )
                                    if (!ok) {
                                        launchWritableSystemChooser(
                                            officeCreated.item,
                                            uri,
                                            officeCreated.mimeType
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
            }
        }
    }

    private fun currentDisplay(): android.view.Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        }
    }

    /**
     * 应用帧率上限设置：优先选择与当前分辨率匹配、刷新率不超过目标的最高显示模式；
     * 设备无可用模式时回退为 preferredRefreshRate；「跟随系统」则清除两项偏好。
     */
    private fun applyFrameRateLimit(fpsLimit: Int) {
        val limit = DisplaySettingsLogic.normalizedFrameRate(fpsLimit)
        val attrs = window.attributes
        if (limit == DisplaySettingsLogic.FRAME_RATE_SYSTEM) {
            if (attrs.preferredDisplayModeId == 0 && attrs.preferredRefreshRate == 0f) return
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
            window.attributes = attrs
            return
        }
        val display = currentDisplay()
        val modes = display?.supportedModes?.map {
            DisplayModeInfo(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
        }.orEmpty()
        val currentMode = display?.mode
        val selectedId = DisplaySettingsLogic.chooseModeId(
            modes = modes,
            currentWidth = currentMode?.physicalWidth ?: 0,
            currentHeight = currentMode?.physicalHeight ?: 0,
            targetFps = limit
        )
        val modeId = selectedId ?: 0
        val targetRate = limit.toFloat()
        if (attrs.preferredDisplayModeId == modeId && attrs.preferredRefreshRate == targetRate) return
        attrs.preferredDisplayModeId = modeId
        attrs.preferredRefreshRate = targetRate
        window.attributes = attrs
    }

    override fun onResume() {
        super.onResume()
        applyFrameRateLimit(viewModel.currentState.folderOptions.frameRateLimit)
        shizukuManager.refreshState()
        viewModel.syncStoragePermissionState(reloadIfGranted = true)
        viewModel.loadVolumes(autoAuthorizeNew = true)
        if (viewModel.pendingRefreshAfterExternalEdit) {
            viewModel.pendingRefreshAfterExternalEdit = false
            if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                viewModel.loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
            }
        }
    }

    override fun onDestroy() {
        viewModel.clearHostCallbacks()
        try {
            unregisterReceiver(mediaMountReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(usbAndVolumeReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(wpsFileSyncReceiver)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val cb = storageVolumeCallback as? StorageManager.StorageVolumeCallback
                if (cb != null) {
                    getSystemService(StorageManager::class.java)?.unregisterStorageVolumeCallback(cb)
                }
            } catch (_: Exception) {
            }
        }
        if (retainedAppShizuku) {
            retainedAppShizuku = false
            (application as? WinExplorerApp)?.releaseShizukuClient()
        }
        super.onDestroy()
    }

    private fun registerStorageHotPlugListeners() {
        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_CHECKING)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(
            this,
            mediaMountReceiver,
            mediaFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction("android.os.storage.action.VOLUME_STATE_CHANGED")
        }
        ContextCompat.registerReceiver(
            this,
            usbAndVolumeReceiver,
            usbFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        val wpsFilter = IntentFilter().apply {
            addAction(OfficeTemplateHelper.WPS_ACTION_SAVE)
            addAction(OfficeTemplateHelper.WPS_ACTION_CLOSE)
        }
        ContextCompat.registerReceiver(
            this,
            wpsFileSyncReceiver,
            wpsFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            registerStorageVolumeCallbackApi30()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registerStorageVolumeCallbackApi30() {
        val cb = storageVolumeCallback as? StorageManager.StorageVolumeCallback ?: return
        try {
            getSystemService(StorageManager::class.java)
                ?.registerStorageVolumeCallback(mainExecutor, cb)
        } catch (_: Exception) {
        }
    }

    /**
     * 硬件键盘快捷键统一入口：
     * 在 Activity 层拦截，避免 Compose 焦点变化导致快捷键失效；文本输入框聚焦时把编辑类按键让给输入框。
     *
     * ComponentActivity 重写了 dispatchKeyEvent 并标记为 @RestrictTo(LIBRARY_GROUP_PREFIX)，
     * 但应用层必须调用 super 以保留 OnBackPressedDispatcher / 系统返回键等默认分发逻辑，
     * 因此这里显式忽略 RestrictedApi 静态检查（属于框架有意保留的 Activity 标准覆写点）。
     */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::actions.isInitialized) {
            if (handleHardwareKey(event)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** 文本输入框聚焦时，这些按键应交给输入框自己处理（输入、删除、光标移动、文本剪贴板） */
    private fun isTextEditingKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.isCtrlPressed) {
            when (code) {
                KeyEvent.KEYCODE_A,
                KeyEvent.KEYCODE_C,
                KeyEvent.KEYCODE_X,
                KeyEvent.KEYCODE_V,
                KeyEvent.KEYCODE_D -> return true
            }
        }
        return when (code) {
            KeyEvent.KEYCODE_DEL,
            KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END,
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN -> true
            else -> false
        }
    }

    private fun handleHardwareKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        val ctrl = event.isCtrlPressed
        val alt = event.isAltPressed
        val shift = event.isShiftPressed
        val isListNav = !ctrl && !alt && code in LIST_NAV_KEYS
        if (event.repeatCount > 0 && !isListNav) return false
        if (mainTextInputFocused && isTextEditingKey(event)) return false

        return when {
            ctrl && code == KeyEvent.KEYCODE_A -> {
                actions.selectAll()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_C -> {
                actions.copySelected()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_X -> {
                actions.cutSelected()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_V -> {
                if (!uiState.isVirtualRoot) actions.pasteIntoDirectory(uiState.currentPath)
                true
            }
            ctrl && shift && code == KeyEvent.KEYCODE_N -> {
                viewModel.requestNewFolderDialog()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_N -> {
                // 打开独立窗口（多窗口 / 桌面模式下变成两个窗口），当前标签页保持不变
                openFolderInNewWindow(uiState.currentPath)
                showToast("已在新窗口中打开：${tabTitleForPath(uiState.currentPath)}")
                true
            }
            ctrl && code == KeyEvent.KEYCODE_T -> {
                actions.newTab()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_W -> {
                actions.closeTab(activeTabId)
                true
            }
            ctrl && code == KeyEvent.KEYCODE_TAB -> {
                actions.nextTab()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_D -> {
                viewModel.requestDeleteConfirmation()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_F -> {
                viewModel.requestFocusSearch()
                true
            }
            ctrl && code == KeyEvent.KEYCODE_L -> {
                viewModel.requestEditPath()
                true
            }
            isListNav -> moveListSelection(code, shift)
            alt && code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                actions.navigateBack()
                true
            }
            alt && code == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                actions.navigateForward()
                true
            }
            alt && code == KeyEvent.KEYCODE_DPAD_UP -> {
                actions.navigateUp()
                true
            }
            alt && (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) -> {
                viewModel.requestPropertiesDialog()
                true
            }
            code == KeyEvent.KEYCODE_F2 -> {
                viewModel.requestRenameDialog()
                true
            }
            code == KeyEvent.KEYCODE_F5 -> {
                actions.refresh()
                true
            }
            code == KeyEvent.KEYCODE_DEL -> {
                // 部分键盘的 Del 键实际发送 KEYCODE_DEL（扫描码 111 = Linux KEY_DELETE），按删除处理；
                // 普通 Backspace（扫描码 14）保持“返回上一级”
                if (event.scanCode == 111) {
                    viewModel.requestDeleteConfirmation()
                } else {
                    actions.navigateUp()
                }
                true
            }
            code == KeyEvent.KEYCODE_FORWARD_DEL -> {
                viewModel.requestDeleteConfirmation()
                true
            }
            code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                val item = uiState.selectedItems.singleOrNull() ?: return false
                actions.onItemOpen(item)
                true
            }
            code == KeyEvent.KEYCODE_ESCAPE -> {
                when {
                    uiState.searchQuery.isNotEmpty() -> actions.onSearchQueryChange("")
                    uiState.selectedPaths.isNotEmpty() -> actions.clearSelection()
                    else -> return false
                }
                true
            }
            else -> false
        }
    }

    /** 文件列表键盘导航：↑/↓、PageUp/PageDown、Home/End；Shift 组合键扩展连续选择 */
    private fun moveListSelection(code: Int, extend: Boolean): Boolean {
        val visible = uiState.visibleItems
        if (visible.isEmpty()) return false
        val anchor = uiState.lastSelectedAnchorPath ?: uiState.selectedPaths.firstOrNull()
        val currentIndex = if (anchor != null) visible.indexOfFirst { it.path == anchor } else -1
        val pageStep = 10
        val targetIndex = when (code) {
            KeyEvent.KEYCODE_DPAD_DOWN ->
                if (currentIndex < 0) 0 else (currentIndex + 1).coerceAtMost(visible.lastIndex)
            KeyEvent.KEYCODE_DPAD_UP ->
                if (currentIndex < 0) visible.lastIndex else (currentIndex - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_PAGE_DOWN ->
                if (currentIndex < 0) pageStep.coerceAtMost(visible.lastIndex)
                else (currentIndex + pageStep).coerceAtMost(visible.lastIndex)
            KeyEvent.KEYCODE_PAGE_UP ->
                if (currentIndex < 0) 0 else (currentIndex - pageStep).coerceAtLeast(0)
            KeyEvent.KEYCODE_MOVE_HOME -> 0
            KeyEvent.KEYCODE_MOVE_END -> visible.lastIndex
            else -> return false
        }
        val target = visible[targetIndex]
        actions.onItemClick(target, ctrlPressed = false, shiftPressed = extend && anchor != null)
        return true
    }

    private fun createExplorerActions(): WinExplorerActions = object : WinExplorerActions {
        override fun navigateTo(path: String) {
            viewModel.navigateTo(path)
        }

        override fun navigateBack() {
            viewModel.navigateBack()
        }

        override fun navigateForward() {
            viewModel.navigateForward()
        }

        override fun navigateUp() {
            viewModel.navigateUp()
        }

        override fun refresh() {
            viewModel.refresh()
        }

        override fun refreshVolumes() {
            viewModel.refreshVolumes()
        }

        override fun toggleSidebar() {
            viewModel.toggleSidebar()
        }

        override fun toggleCompactView() {
            viewModel.toggleCompactView()
        }

        override fun toggleItemCheckBoxes() {
            viewModel.toggleItemCheckBoxes()
        }

        override fun toggleFileExtensions() {
            viewModel.toggleFileExtensions()
        }

        override fun toggleHiddenFiles() {
            viewModel.toggleHiddenFiles()
        }

        override fun updateFolderOptions(options: FolderOptionsState) {
            viewModel.updateFolderOptions(options)
        }

        override fun applyViewToAllFolders() {
            viewModel.applyViewToAllFolders()
        }

        override fun resetFolderViews() {
            viewModel.resetFolderViews()
        }

        override fun clearExplorerHistory() {
            viewModel.clearExplorerHistory()
        }

        override fun selectTab(tabId: String) {
            viewModel.selectTab(tabId)
        }

        override fun newTab() {
            viewModel.newTab()
        }

        override fun closeTab(tabId: String) {
            viewModel.closeTab(tabId)
        }

        override fun popOutTab(tabId: String) {
            viewModel.popOutTab(tabId)
        }

        override fun prepareTabMergeDrag(tabId: String): TabDragDescriptor? =
            viewModel.beginTabMergeDrag(tabId)

        override fun acceptTabMergeDrop(
            descriptor: TabDragDescriptor,
            targetTabId: String,
            side: TabDropSide
        ): Boolean = viewModel.acceptTabMergeDrop(descriptor, targetTabId, side)

        override fun detachTabDuringDrag(token: String) {
            viewModel.detachTabDuringDrag(token)
        }

        override fun onTabMergeDragEnded(token: String, shouldDetach: Boolean) {
            viewModel.onTabMergeDragEnded(token, shouldDetach)
        }

        override fun nextTab() {
            viewModel.nextTab()
        }

        override fun setViewMode(mode: ViewMode) {
            viewModel.setViewMode(mode)
        }

        override fun setRightPaneMode(mode: RightPaneMode) {
            viewModel.setRightPaneMode(mode)
        }

        override fun setSort(column: SortColumn, order: SortOrder) {
            viewModel.setSort(column, order)
        }

        override fun setGroupBy(groupBy: GroupByColumn) {
            viewModel.setGroupBy(groupBy)
        }

        override fun onSortHeaderClick(column: SortColumn) {
            viewModel.onSortHeaderClick(column)
        }

        override fun onSearchQueryChange(query: String) {
            viewModel.onSearchQueryChange(query)
        }

        override fun onItemClick(item: FileItemParcel, ctrlPressed: Boolean, shiftPressed: Boolean) {
            viewModel.onItemClick(item, ctrlPressed, shiftPressed)
        }

        override fun onItemToggleCheck(item: FileItemParcel) {
            viewModel.onItemToggleCheck(item)
        }

        override fun onItemOpen(item: FileItemParcel) {
            if (item.isDirectory) {
                if (uiState.folderOptions.openFoldersInNewWindows) {
                    openFolderInNewWindow(item.path)
                } else {
                    navigateTo(item.path)
                }
            } else {
                openFileWithDefaultOrPicker(item)
            }
        }

        override fun onOpenWith(item: FileItemParcel) {
            openAppPickerForFile(item, isDefaultPickerMode = false)
        }

        override fun onSelectDefaultApp(item: FileItemParcel) {
            openAppPickerForFile(item, isDefaultPickerMode = true)
        }

        override fun openTextEditor(item: FileItemParcel) {
            viewModel.openTextEditor(item)
        }

        override fun openArchiveBrowser(item: FileItemParcel) {
            viewModel.openArchiveBrowser(item)
        }

        override fun openTerminal() {
            viewModel.openTerminal(uiState.currentPath)
        }

        override fun openSpaceAnalysis() {
            viewModel.openSpaceAnalysis(uiState.currentPath)
        }

        override fun clearSelection() {
            viewModel.clearSelection()
        }

        override fun selectAll() {
            viewModel.selectAll()
        }

        override fun copySelected() {
            viewModel.copySelected()
        }

        override fun cutSelected() {
            viewModel.cutSelected()
        }

        override fun pasteIntoDirectory(destDirPath: String) {
            if (destDirPath == ExplorerUiState.THIS_PC_PATH || destDirPath == ExplorerUiState.NETWORK_PATH) return
            val clipboard = uiState.clipboard
            if (clipboard.isEmpty) return

            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val involvesDav = destDirPath.startsWith(ExplorerUiState.WEBDAV_PREFIX) ||
                    clipboard.items.any { it.path.startsWith(ExplorerUiState.WEBDAV_PREFIX) }
                val involvesSmb = destDirPath.startsWith(ExplorerUiState.SMB_PREFIX) ||
                    clipboard.items.any { it.path.startsWith(ExplorerUiState.SMB_PREFIX) }
                val result = when {
                    involvesDav -> pasteWebDav(clipboard.items, destDirPath, clipboard.mode)
                    involvesSmb -> pasteCrossFilesystem(clipboard.items, destDirPath, clipboard.mode)
                    else -> shizukuManager.pasteFiles(clipboard.items, destDirPath, clipboard.mode)
                }
                result.onSuccess {
                    if (clipboard.mode == ClipboardMode.CUT) {
                        uiState = uiState.copy(clipboard = ClipboardState())
                    }
                    showToast("粘贴完成")
                    viewModel.loadDirectory(uiState.currentPath)
                }.onFailure { err ->
                    uiState = uiState.copy(isLoading = false)
                    showToast(err.message ?: "粘贴失败")
                }
            }
        }

        override fun copyPathToClipboard(path: String) {
            val cm = getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("path", path))
            showToast("已复制路径: $path")
        }

        override fun createDirectory(name: String) {
            val parent = uiState.currentPath
            if (parent == ExplorerUiState.THIS_PC_PATH || parent == ExplorerUiState.NETWORK_PATH) return
            lifecycleScope.launch {
                val res = when {
                    parent.startsWith(ExplorerUiState.SMB_PREFIX) -> smbManager.createDirectory(parent, name)
                    parent.startsWith(ExplorerUiState.WEBDAV_PREFIX) -> webDavManager.createDirectory(parent, name)
                    else -> shizukuManager.createDirectory(parent, name)
                }
                res.onSuccess {
                    showToast("已创建文件夹: $name")
                    viewModel.loadDirectory(parent)
                }.onFailure { err ->
                    showToast(err.message ?: "创建文件夹失败")
                }
            }
        }

        override fun createFile(name: String) {
            val parent = uiState.currentPath
            if (parent == ExplorerUiState.THIS_PC_PATH || parent == ExplorerUiState.NETWORK_PATH) return
            lifecycleScope.launch {
                val res = when {
                    parent.startsWith(ExplorerUiState.SMB_PREFIX) -> smbManager.createFile(parent, name)
                    parent.startsWith(ExplorerUiState.WEBDAV_PREFIX) -> webDavManager.createFile(parent, name)
                    else -> shizukuManager.createFile(parent, name)
                }
                res.onSuccess {
                    showToast("已创建文件: $name")
                    viewModel.loadDirectory(parent)
                }.onFailure { err ->
                    showToast(err.message ?: "创建文件失败")
                }
            }
        }

        override fun createOfficeDocumentAndOpenWps(type: OfficeDocType) {
            val parent = uiState.currentPath
            if (uiState.isVirtualRoot) return
            if (parent.startsWith(ExplorerUiState.WEBDAV_PREFIX)) {
                showToast("暂不支持在 WebDAV 目录创建 Office 文档")
                return
            }
            lifecycleScope.launch {
                val templateBytes = withContext(Dispatchers.Default) {
                    OfficeTemplateHelper.buildTemplateBytes(type)
                }
                if (parent.startsWith(ExplorerUiState.SMB_PREFIX)) {
                    val existingNames = smbManager.listDirectory(parent)
                        .getOrNull()
                        ?.map { it.name }
                        ?.toSet()
                        ?: emptySet()
                    val targetName = resolveUniqueOfficeFileName(
                        existingNames,
                        type.defaultBaseName,
                        type.extension
                    )
                    val uploadRes = ByteArrayInputStream(templateBytes).use { stream ->
                        smbManager.uploadFromStream(parent, targetName, stream)
                    }
                    uploadRes.onSuccess {
                        val items = smbManager.listDirectory(parent).getOrNull()
                        val created = items?.firstOrNull { it.name == targetName } ?: FileItemParcel(
                            name = targetName,
                            path = "${parent.trimEnd('/')}/$targetName",
                            isDirectory = false,
                            size = templateBytes.size.toLong(),
                            lastModified = System.currentTimeMillis(),
                            isHidden = false,
                            createdDate = System.currentTimeMillis()
                        )
                        if (items != null) {
                            uiState = uiState.copy(
                                items = items,
                                selectedPaths = setOf(created.path),
                                lastSelectedAnchorPath = created.path,
                                isLoading = false,
                                errorMessage = null
                            )
                        } else {
                            viewModel.loadDirectory(parent, allowAutoSafPrompt = false)
                        }
                        val localFile = prepareFileForAccess(created).getOrNull()
                        val fallbackUri = if (localFile != null) {
                            FileProvider.getUriForFile(
                                this@MainActivity,
                                "$packageName.fileprovider",
                                localFile
                            )
                        } else {
                            null
                        }
                        viewModel.setOfficeCreatedDialogState(
                            OfficeCreatedDialogState(
                                item = created,
                                parentDir = parent,
                                mimeType = type.mimeType,
                                fallbackUri = fallbackUri,
                                hint = "已在当前网络目录创建空白文档。由于 WPS 无法直接就地写入 SMB 网络路径，您可以复制上方地址或先打开本地缓存副本。"
                            )
                        )
                    }.onFailure { err ->
                        showToast(err.message ?: "创建${type.label}失败")
                    }
                    return@launch
                }

                val writeRes = withContext(Dispatchers.IO) {
                    ByteArrayInputStream(templateBytes).use { stream ->
                        shizukuManager.writeStreamSync(
                            destDirPath = parent,
                            fileName = type.defaultFileName,
                            input = stream,
                            overwrite = false
                        )
                    }
                }
                writeRes.onSuccess { created ->
                    val refreshed = shizukuManager.listDirectory(parent).getOrNull()
                    val matchedCreated = refreshed?.firstOrNull { it.path == created.path || it.name == created.name } ?: created
                    if (refreshed != null) {
                        uiState = uiState.copy(
                            items = refreshed,
                            selectedPaths = setOf(matchedCreated.path),
                            lastSelectedAnchorPath = matchedCreated.path,
                            isLoading = false,
                            errorMessage = null
                        )
                    } else {
                        viewModel.loadDirectory(parent, allowAutoSafPrompt = false)
                    }

                    // 1. 优先以 file:// 路径直接唤起 WPS，使 WPS 就地打开并原地保存（避免被 WPS 另存到其私有 Documents 目录）
                    val inPlaceFile = shizukuManager.resolveInPlaceLocalFile(matchedCreated.path)
                    if (inPlaceFile != null) {
                        val fileUri = Uri.fromFile(inPlaceFile)
                        val launchedInPlace = OfficeTemplateHelper.launchWpsEditor(
                            this@MainActivity,
                            fileUri,
                            type.mimeType
                        )
                        if (launchedInPlace) {
                            viewModel.activeWpsEditTargetPath = matchedCreated.path
                            viewModel.pendingRefreshAfterExternalEdit = true
                            showToast("已就地创建: ${matchedCreated.name}")
                            return@onSuccess
                        }
                    }

                    // 2. 若当前目录受限（如 SAF 外置盘、Android/data）或 file:// 不可直接打开，提供可复制地址并支持打开回写
                    val safUri = shizukuManager.safManager.getDocumentUriForPath(matchedCreated.path)
                    val fallbackUri = safUri ?: prepareFileForAccess(matchedCreated).getOrNull()?.let { tempFile ->
                        FileProvider.getUriForFile(
                            this@MainActivity,
                            "$packageName.fileprovider",
                            tempFile
                        )
                    }
                    val hasWps = OfficeTemplateHelper.findWpsPackage(packageManager, type.mimeType) != null
                    val hint = if (hasWps) {
                        "文件已就地创建在当前目录。因该目录受系统存储沙盒限制，直接传入 content URI 时 WPS 可能会另存至其私有目录；您可先复制上方文件地址到 WPS 中使用，或点击“打开文档”（保存后将尝试自动同步回原位）。"
                    } else {
                        "文件已就地创建在当前目录。未检测到 WPS for Pad，您可复制上方文件地址或使用其他 Office 应用打开。"
                    }
                    viewModel.activeWpsEditTargetPath = matchedCreated.path
                    viewModel.setOfficeCreatedDialogState(
                        OfficeCreatedDialogState(
                            item = matchedCreated,
                            parentDir = parent,
                            mimeType = type.mimeType,
                            fallbackUri = fallbackUri,
                            hint = hint
                        )
                    )
                }.onFailure { err ->
                    showToast(err.message ?: "创建${type.label}失败")
                }
            }
        }

        override fun renameItem(item: FileItemParcel, newName: String) {
            lifecycleScope.launch {
                val res = when {
                    item.path.startsWith(ExplorerUiState.SMB_PREFIX) -> smbManager.renameItem(item.path, newName)
                    item.path.startsWith(ExplorerUiState.WEBDAV_PREFIX) -> webDavManager.renameItem(item.path, newName)
                    else -> shizukuManager.renameFile(item.path, newName)
                }
                res.onSuccess {
                    showToast("已重命名为 $newName")
                    viewModel.loadDirectory(uiState.currentPath)
                }.onFailure { err ->
                    showToast(err.message ?: "重命名失败")
                }
            }
        }

        override fun deleteSelected() {
            val targets = uiState.selectedItems.map { it.path }
            if (targets.isEmpty()) return
            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val smbTargets = targets.filter { it.startsWith(ExplorerUiState.SMB_PREFIX) }
                val davTargets = targets.filter { it.startsWith(ExplorerUiState.WEBDAV_PREFIX) }
                val localTargets = targets.filterNot {
                    it.startsWith(ExplorerUiState.SMB_PREFIX) || it.startsWith(ExplorerUiState.WEBDAV_PREFIX)
                }

                var failure: Throwable? = null
                if (localTargets.isNotEmpty()) {
                    shizukuManager.deleteFiles(localTargets).onFailure { failure = it }
                }
                if (failure == null) {
                    for (smbPath in smbTargets) {
                        smbManager.deleteItem(smbPath).onFailure {
                            failure = it
                        }
                        if (failure != null) break
                    }
                }
                if (failure == null) {
                    for (davPath in davTargets) {
                        webDavManager.deleteItem(davPath).onFailure { failure = it }
                        if (failure != null) break
                    }
                }

                val currentFailure = failure
                if (currentFailure == null) {
                    uiState = uiState.copy(selectedPaths = emptySet(), lastSelectedAnchorPath = null)
                    showToast("已删除 ${targets.size} 个项目")
                    viewModel.loadDirectory(uiState.currentPath)
                } else {
                    uiState = uiState.copy(isLoading = false)
                    showToast(currentFailure.message ?: "删除失败")
                }
            }
        }

        override fun compressSelected(archiveName: String, format: ArchiveFormat) {
            val targets = uiState.selectedItems
            val destDir = uiState.currentPath
            if (targets.isEmpty() || uiState.isVirtualRoot) {
                showToast("请先选择要压缩的文件或文件夹")
                return
            }
            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val result = ArchiveManager.createArchive(
                    context = applicationContext,
                    destDirPath = destDir,
                    archiveName = archiveName,
                    format = format,
                    sources = targets,
                    shizukuManager = shizukuManager,
                    smbManager = smbManager
                )
                result.onSuccess { created ->
                    showToast("已压缩为 ${created.name}")
                    if (uiState.currentPath == destDir) {
                        val refreshed = if (destDir.startsWith(ExplorerUiState.SMB_PREFIX)) {
                            smbManager.listDirectory(destDir).getOrNull()
                        } else {
                            shizukuManager.listDirectory(destDir).getOrNull()
                        }
                        if (refreshed != null) {
                            val matched = refreshed.firstOrNull {
                                it.path == created.path || it.name == created.name
                            } ?: created
                            uiState = uiState.copy(
                                items = refreshed,
                                selectedPaths = setOf(matched.path),
                                lastSelectedAnchorPath = matched.path,
                                isLoading = false,
                                errorMessage = null
                            )
                        } else {
                            uiState = uiState.copy(isLoading = false)
                            viewModel.loadDirectory(destDir)
                        }
                    } else {
                        uiState = uiState.copy(isLoading = false)
                    }
                }.onFailure { err ->
                    uiState = uiState.copy(isLoading = false)
                    showToast(err.message ?: "压缩失败")
                }
            }
        }

        override fun extractArchive(archive: FileItemParcel, targetFolderName: String) {
            val destParent = uiState.currentPath
            if (uiState.isVirtualRoot) {
                showToast("请在具体目录中解压压缩包")
                return
            }
            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val result = ArchiveManager.extractArchive(
                    context = applicationContext,
                    archive = archive,
                    destParentPath = destParent,
                    targetFolderName = targetFolderName,
                    shizukuManager = shizukuManager,
                    smbManager = smbManager
                )
                result.onSuccess { created ->
                    showToast("已解压到 ${created.name}/")
                    if (uiState.currentPath == destParent) {
                        val refreshed = if (destParent.startsWith(ExplorerUiState.SMB_PREFIX)) {
                            smbManager.listDirectory(destParent).getOrNull()
                        } else {
                            shizukuManager.listDirectory(destParent).getOrNull()
                        }
                        if (refreshed != null) {
                            val matched = refreshed.firstOrNull {
                                it.path == created.path || it.name == created.name
                            } ?: created
                            uiState = uiState.copy(
                                items = refreshed,
                                selectedPaths = setOf(matched.path),
                                lastSelectedAnchorPath = matched.path,
                                isLoading = false,
                                errorMessage = null
                            )
                        } else {
                            uiState = uiState.copy(isLoading = false)
                            viewModel.loadDirectory(destParent)
                        }
                    } else {
                        uiState = uiState.copy(isLoading = false)
                    }
                }.onFailure { err ->
                    uiState = uiState.copy(isLoading = false)
                    showToast(err.message ?: "解压失败")
                }
            }
        }

        override fun ejectVolume(volume: StorageVolumeParcel) {
            if (volume.isPrimary) return
            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val result = shizukuManager.unmountStorageVolume(volume.id)
                result.onSuccess {
                    uiState = uiState.copy(isLoading = false)
                    showToast("已弹出 ${volume.label}")
                    val volPath = volume.path.trimEnd('/')
                    val cur = uiState.currentPath.trimEnd('/')
                    if (cur == volPath || cur.startsWith("$volPath/")) {
                        navigateTo(ExplorerUiState.THIS_PC_PATH)
                    } else {
                        viewModel.scheduleVolumeRescan(expectNewVolume = false)
                    }
                }.onFailure { err ->
                    uiState = uiState.copy(isLoading = false)
                    showToast(err.message ?: "弹出外置存储失败")
                }
            }
        }

        override fun requestShizukuPermission() {
            shizukuManager.requestPermission()
        }

        override fun openShizukuApp() {
            val intent = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (intent != null) {
                startActivity(intent)
            } else {
                showToast("未检测到 Shizuku 客户端，请先安装 Shizuku")
            }
        }

        override fun requestAllFilesAccess() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        "package:$packageName".toUri()
                    )
                    allFilesAccessLauncher.launch(intent)
                } catch (_: Exception) {
                    try {
                        allFilesAccessLauncher.launch(
                            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        )
                    } catch (_: Exception) {
                        showToast("无法打开存储权限设置页，请在系统设置中手动授予所有文件访问权限")
                    }
                }
            } else {
                legacyStoragePermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }

        override fun requestSafAccess(targetPath: String) {
            viewModel.requestSafAccess(targetPath)
        }

        override suspend fun loadPreviewFile(item: FileItemParcel): Result<File> {
            return prepareFileForAccess(item)
        }

        override fun scanNetwork() {
            viewModel.scanNetwork()
        }

        override suspend fun testSmbConnection(config: SmbConnectionConfig): Result<Unit> {
            return smbManager.testConnection(config)
        }

        override fun saveSmbConnection(config: SmbConnectionConfig) {
            val updated = smbManager.saveConnection(config)
            uiState = uiState.copy(smbConnections = updated)
            showToast("已映射网络驱动器 ${config.driveLetter} (${config.displayName})")
            navigateTo(config.rootSmbPath)
        }

        override fun removeSmbConnection(id: String) {
            val removed = uiState.smbConnections.firstOrNull { it.id == id }
            val updated = smbManager.removeConnection(id)
            uiState = uiState.copy(smbConnections = updated)
            showToast("已断开网络驱动器")
            if (removed != null && uiState.currentPath.startsWith(removed.rootSmbPath)) {
                navigateTo(ExplorerUiState.NETWORK_PATH)
            }
        }

        override suspend fun testWebDavConnection(config: WebDavConnectionConfig): Result<Unit> =
            viewModel.webDavManager.testConnection(config)

        override fun saveWebDavConnection(config: WebDavConnectionConfig) {
            viewModel.saveWebDavConnection(config)
            val saved = viewModel.currentState.webDavConnections.firstOrNull {
                it.id == config.id || it.baseUrl == config.baseUrl.trimEnd('/') + "/"
            } ?: return
            showToast("已保存 WebDAV 连接：${saved.displayName}")
        }

        override fun removeWebDavConnection(id: String) {
            val removed = uiState.webDavConnections.firstOrNull { it.id == id }
            viewModel.removeWebDavConnection(id)
            showToast("已移除 WebDAV 连接")
            if (removed != null && uiState.currentPath.startsWith(removed.rootPath)) {
                navigateTo(ExplorerUiState.NETWORK_PATH)
            }
        }

        override fun startLanShare(config: LanShareStatus) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            LanShareCoordinator.startShare(applicationContext, config)
            showToast("正在启动局域网文件共享服务...")
        }

        override fun stopLanShare() {
            LanShareCoordinator.stopShare(applicationContext)
            showToast("已停止局域网文件共享")
        }

        override fun shareViaSystem(items: List<FileItemParcel>) {
            val fileItems = items.filter { !it.isDirectory }
            if (fileItems.isEmpty()) {
                showToast("系统分享仅支持单个或多个文件，文件夹请使用上方「局域网共享」")
                return
            }
            lifecycleScope.launch {
                val uris = ArrayList<Uri>(fileItems.size)
                for (item in fileItems) {
                    val prepared = prepareFileForAccess(item)
                    val file = prepared.getOrElse { err ->
                        showToast(err.message ?: "准备分享文件失败: ${item.name}")
                        return@launch
                    }
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        file
                    )
                    uris.add(uri)
                }

                try {
                    if (uris.size == 1) {
                        val singleUri = uris[0]
                        val mime = guessMimeType(fileItems[0].name)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = mime
                            putExtra(Intent.EXTRA_STREAM, singleUri)
                            clipData = ClipData.newRawUri(fileItems[0].name, singleUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(sendIntent, "共享文件"))
                    } else {
                        val clip = ClipData.newRawUri(fileItems[0].name, uris[0]).apply {
                            for (i in 1 until uris.size) {
                                addItem(ClipData.Item(uris[i]))
                            }
                        }
                        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                            type = "*/*"
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                            clipData = clip
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(sendIntent, "共享 ${uris.size} 个文件"))
                    }
                } catch (_: ActivityNotFoundException) {
                    showToast("未找到可接收文件分享的系统应用")
                } catch (e: Exception) {
                    showToast("系统分享失败: ${e.message}")
                }
            }
        }
    }

    /**
     * 「在不同窗口中打开不同的文件夹」：以新任务 / 独立窗口启动新的 MainActivity 实例，
     * 新窗口拥有独立的导航栈、选中状态与加载状态；平板桌面模式 / 自由窗口（DeX、桌面窗口化）下显示为独立窗口。
     */
    private fun openFolderInNewWindow(path: String, popOutToken: String? = null): Boolean {
        viewModel.recordVisitedFolder(path)
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_START_PATH, path)
            if (popOutToken != null) putExtra(EXTRA_POPOUT_TOKEN, popOutToken)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        return try {
            startActivity(intent)
            true
        } catch (e: Exception) {
            showToast("无法在新窗口中打开：${e.message ?: "未知错误"}")
            false
        }
    }

    // ---------------------------------------------------------------------
    // 标签页管理
    // ---------------------------------------------------------------------

    /** 切换标签页：恢复该标签页的路径/目录内容/选中/前进后退栈，同时叠加全局显示设置。 */
    /** 新建标签页：默认打开「此电脑」，继承当前显示设置与权限状态。 */
    /** 关闭标签页（至少保留一个标签页）；关闭激活标签时切换到相邻标签。 */
    /** 将标签页弹出为独立窗口（新任务窗口），多标签时原窗口移除该标签。 */
    /** 切换到下一个标签页（Ctrl+Tab 循环）。 */
    private suspend fun prepareFileForAccess(item: FileItemParcel): Result<File> {
        val isSmb = item.path.startsWith(ExplorerUiState.SMB_PREFIX)
        val isDav = item.path.startsWith(ExplorerUiState.WEBDAV_PREFIX)
        if (!isSmb && !isDav) {
            return shizukuManager.preparePreviewFile(item)
        }
        return withContext(Dispatchers.IO) {
            try {
                val previewDir = File(cacheDir, "preview").apply { mkdirs() }
                val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
                previewDir.listFiles()?.forEach { cached ->
                    if (cached.lastModified() < cutoff) {
                        cached.delete()
                    }
                }
                val targetFile = File(previewDir, item.name)
                if (isDav) {
                    webDavManager.downloadToLocalFile(item.path, targetFile)
                } else {
                    smbManager.downloadToLocalFile(item.path, targetFile)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * WebDAV 参与的粘贴：
     * - 本地 -> WebDAV：上传文件流（剪切时删除本地源文件）；
     * - WebDAV -> 本地/SAF：下载到临时文件后写入目标目录（剪切时删除远端文件）；
     * - 暂不支持文件夹与远程之间的互相复制，会返回明确错误。
     */
    private suspend fun pasteWebDav(
        items: List<FileItemParcel>,
        destDirPath: String,
        mode: ClipboardMode
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val destIsDav = destDirPath.startsWith(ExplorerUiState.WEBDAV_PREFIX)
        val tempDir = File(cacheDir, "dav_paste").apply { mkdirs() }
        try {
            for (item in items) {
                if (item.isDirectory) {
                    return@withContext Result.failure(
                        IllegalStateException("暂不支持对 WebDAV 文件夹执行复制/移动：${item.name}")
                    )
                }
                val srcIsDav = item.path.startsWith(ExplorerUiState.WEBDAV_PREFIX)
                val srcIsSmb = item.path.startsWith(ExplorerUiState.SMB_PREFIX)
                if (destIsDav) {
                    if (srcIsDav || srcIsSmb) {
                        return@withContext Result.failure(IllegalStateException("暂不支持在远程连接之间直接复制文件"))
                    }
                    val input = shizukuManager.openReadStreamSync(item.path)
                        .getOrElse { return@withContext Result.failure(it) }
                    input.use { stream ->
                        webDavManager.uploadFromStream(destDirPath, item.name, stream)
                            .getOrElse { return@withContext Result.failure(it) }
                    }
                    if (mode == ClipboardMode.CUT) {
                        shizukuManager.deleteFiles(listOf(item.path))
                            .getOrElse { return@withContext Result.failure(it) }
                    }
                } else {
                    if (!srcIsDav) {
                        return@withContext Result.failure(IllegalStateException("WebDAV 文件仅支持复制/移动到本地目录"))
                    }
                    val tmp = File(tempDir, "dav_${System.currentTimeMillis()}_${item.name.replace('/', '_')}")
                    try {
                        webDavManager.downloadToLocalFile(item.path, tmp)
                            .getOrElse { return@withContext Result.failure(it) }
                        FileInputStream(tmp).use { ins ->
                            shizukuManager.writeStreamSync(destDirPath, item.name, ins, overwrite = false)
                                .getOrElse { return@withContext Result.failure(it) }
                        }
                    } finally {
                        runCatching { tmp.delete() }
                    }
                    if (mode == ClipboardMode.CUT) {
                        webDavManager.deleteItem(item.path)
                            .getOrElse { return@withContext Result.failure(it) }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "远程粘贴失败"))
        }
    }

    private suspend fun pasteCrossFilesystem(
        items: List<FileItemParcel>,
        destDirPath: String,
        mode: ClipboardMode
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempRoot = File(cacheDir, "smb_transfer_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            for (item in items) {
                if (item.isDirectory &&
                    (destDirPath.trimEnd('/') == item.path.trimEnd('/') ||
                        destDirPath.startsWith("${item.path.trimEnd('/')}/"))
                ) {
                    return@withContext Result.failure(IllegalArgumentException("不能将文件夹复制到其自身内部: ${item.name}"))
                }
                transferSingleEntry(item, destDirPath, mode == ClipboardMode.CUT, tempRoot).getOrElse { err ->
                    return@withContext Result.failure(err)
                }
            }
            Result.success(Unit)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private suspend fun transferSingleEntry(
        item: FileItemParcel,
        destDirPath: String,
        isCut: Boolean,
        tempRoot: File
    ): Result<Unit> {
        val srcIsSmb = item.path.startsWith(ExplorerUiState.SMB_PREFIX)
        val dstIsSmb = destDirPath.startsWith(ExplorerUiState.SMB_PREFIX)

        if (!srcIsSmb && !dstIsSmb) {
            return shizukuManager.pasteFiles(
                listOf(item),
                destDirPath,
                if (isCut) ClipboardMode.CUT else ClipboardMode.COPY
            )
        }

        if (item.isDirectory) {
            val existingNames = if (dstIsSmb) {
                smbManager.listDirectory(destDirPath).getOrNull()?.map { it.name }?.toSet() ?: emptySet()
            } else {
                shizukuManager.listDirectorySync(destDirPath).getOrNull()?.map { it.name }?.toSet() ?: emptySet()
            }
            val targetDirName = resolveUniqueName(existingNames, item.name)
            val createRes = if (dstIsSmb) {
                smbManager.createDirectory(destDirPath, targetDirName)
            } else {
                shizukuManager.createDirectorySync(destDirPath, targetDirName)
            }
            createRes.getOrElse { return Result.failure(it) }

            val newDestDir = "${destDirPath.trimEnd('/')}/$targetDirName"
            val children = if (srcIsSmb) {
                smbManager.listDirectory(item.path).getOrElse { return Result.failure(it) }
            } else {
                shizukuManager.listDirectorySync(item.path).getOrElse { return Result.failure(it) }
            }
            for (child in children) {
                transferSingleEntry(child, newDestDir, isCut = false, tempRoot = tempRoot)
                    .getOrElse { return Result.failure(it) }
            }
            if (isCut) {
                if (srcIsSmb) {
                    smbManager.deleteItem(item.path).getOrElse { return Result.failure(it) }
                } else {
                    shizukuManager.deletePathSync(item.path).getOrElse { return Result.failure(it) }
                }
            }
            return Result.success(Unit)
        }

        // 文件传输：SMB->Local、Local->SMB 或 SMB->SMB
        if (srcIsSmb && !dstIsSmb) {
            val tmpFile = File(tempRoot, "${UUID.randomUUID()}_${item.name}")
            try {
                smbManager.downloadToLocalFile(item.path, tmpFile).getOrElse { return Result.failure(it) }
                tmpFile.inputStream().use { input ->
                    shizukuManager.writeStreamSync(destDirPath, item.name, input, overwrite = false)
                        .getOrElse { return Result.failure(it) }
                }
            } finally {
                tmpFile.delete()
            }
        } else if (!srcIsSmb) {
            val input = shizukuManager.openReadStreamSync(item.path).getOrElse { return Result.failure(it) }
            input.use { stream ->
                smbManager.uploadFromStream(destDirPath, item.name, stream)
                    .getOrElse { return Result.failure(it) }
            }
        } else {
            val tmpFile = File(tempRoot, "${UUID.randomUUID()}_${item.name}")
            try {
                smbManager.downloadToLocalFile(item.path, tmpFile).getOrElse { return Result.failure(it) }
                tmpFile.inputStream().use { input ->
                    smbManager.uploadFromStream(destDirPath, item.name, input)
                        .getOrElse { return Result.failure(it) }
                }
            } finally {
                tmpFile.delete()
            }
        }

        if (isCut) {
            if (srcIsSmb) {
                smbManager.deleteItem(item.path).getOrElse { return Result.failure(it) }
            } else {
                shizukuManager.deletePathSync(item.path).getOrElse { return Result.failure(it) }
            }
        }
        return Result.success(Unit)
    }

    private fun resolveUniqueName(existing: Set<String>, originalName: String): String {
        if (originalName !in existing) return originalName
        var idx = 1
        var candidate = "$originalName ($idx)"
        while (candidate in existing) {
            idx++
            candidate = "$originalName ($idx)"
        }
        return candidate
    }

    private fun openFileWithDefaultOrPicker(item: FileItemParcel) {
        lifecycleScope.launch {
            prepareFileForAccess(item)
                .onSuccess { tempFile ->
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        tempFile
                    )
                    val savedDefault = defaultAppManager.getDefaultComponent(item.name)
                    if (savedDefault != null) {
                        val ok = launchWithComponent(item, uri, savedDefault, silentOnFailure = true)
                        if (ok) return@onSuccess
                        defaultAppManager.clearDefaultComponent(item.name)
                    }
                    showOpenWithPicker(item, uri, isDefaultPickerMode = false)
                }
                .onFailure { err ->
                    showToast(err.message ?: "读取文件失败")
                }
        }
    }

    private fun openAppPickerForFile(item: FileItemParcel, isDefaultPickerMode: Boolean) {
        lifecycleScope.launch {
            prepareFileForAccess(item)
                .onSuccess { tempFile ->
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        tempFile
                    )
                    showOpenWithPicker(item, uri, isDefaultPickerMode)
                }
                .onFailure { err ->
                    showToast(err.message ?: "准备文件失败")
                }
        }
    }

    private fun showOpenWithPicker(
        item: FileItemParcel,
        uri: Uri,
        isDefaultPickerMode: Boolean
    ) {
        val apps = defaultAppManager.queryAppsForFile(item.name, uri)
        val currentDefaultLabel = apps.firstOrNull { it.isDefault }?.label
        viewModel.pendingPreviewUri = uri
        viewModel.setOpenWithState(
            OpenWithDialogState(
                item = item,
                apps = apps,
                isDefaultPickerMode = isDefaultPickerMode,
                currentDefaultLabel = currentDefaultLabel
            )
        )
    }

    private fun launchWithComponent(
        item: FileItemParcel,
        uri: Uri,
        component: ComponentName,
        silentOnFailure: Boolean = false
    ): Boolean {
        val mimeType = guessMimeType(item.name)
        if (OfficeTemplateHelper.isWpsPackage(component.packageName)) {
            val inPlaceFile = shizukuManager.resolveInPlaceLocalFile(item.path)
            if (inPlaceFile != null) {
                val ok = OfficeTemplateHelper.launchWpsEditor(
                    this,
                    Uri.fromFile(inPlaceFile),
                    mimeType,
                    targetComponent = component
                )
                if (ok) {
                    viewModel.activeWpsEditTargetPath = item.path
                    viewModel.pendingRefreshAfterExternalEdit = true
                    return true
                }
            }
            val safUri = shizukuManager.safManager.getDocumentUriForPath(item.path)
            if (safUri != null) {
                val ok = OfficeTemplateHelper.launchWpsEditor(
                    this,
                    safUri,
                    mimeType,
                    targetComponent = component
                )
                if (ok) {
                    viewModel.activeWpsEditTargetPath = item.path
                    viewModel.pendingRefreshAfterExternalEdit = true
                    return true
                }
            }
            val ok = OfficeTemplateHelper.launchWpsEditor(
                this,
                uri,
                mimeType,
                targetComponent = component
            )
            if (ok) {
                viewModel.activeWpsEditTargetPath = item.path
                viewModel.pendingRefreshAfterExternalEdit = true
                return true
            }
        }
        return try {
            grantUriPermission(component.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                this.component = component
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
            true
        } catch (_: Exception) {
            if (!silentOnFailure) {
                launchSystemChooser(item, uri)
            }
            false
        }
    }

    private fun launchSystemChooser(item: FileItemParcel, uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, guessMimeType(item.name))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "打开方式"))
        } catch (_: ActivityNotFoundException) {
            showToast("没有找到可打开此类型文件的应用")
        } catch (e: Exception) {
            showToast("打开文件失败: ${e.message}")
        }
    }

    private fun launchWritableSystemChooser(item: FileItemParcel, uri: Uri, mimeType: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                clipData = ClipData.newUri(contentResolver, "office_document", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "未检测到 WPS for Pad，请选择编辑应用"))
        } catch (_: ActivityNotFoundException) {
            showToast("已创建 ${item.name}，请先安装 WPS for Pad 或其他 Office 应用")
        } catch (e: Exception) {
            showToast("已创建 ${item.name}，打开失败: ${e.message}")
        }
    }

    private fun resolveUniqueOfficeFileName(
        existing: Set<String>,
        baseName: String,
        extension: String
    ): String {
        val initial = "$baseName.$extension"
        if (initial !in existing) return initial
        var idx = 1
        var candidate = "$baseName ($idx).$extension"
        while (candidate in existing) {
            idx++
            candidate = "$baseName ($idx).$extension"
        }
        return candidate
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

/**
 * 生命周期感知的 StateFlow 收集：仅在 Activity 至少 STARTED 时收集并触发 Compose 重组，
 * 进入后台 / STOPPED 时暂停收集（保留最后状态），回到前台后立即同步最新值。
 */
@Composable
private fun <T> StateFlow<T>.collectAsStateWithLifecycle(owner: Lifecycle): State<T> {
    val state = remember { mutableStateOf(value) }
    LaunchedEffect(this, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            collect { state.value = it }
        }
    }
    return state
}
