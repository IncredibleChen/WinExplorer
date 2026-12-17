package com.example.winexplorer

import android.Manifest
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
import androidx.annotation.RequiresApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.winexplorer.network.LanDiscoveryManager
import com.example.winexplorer.network.LanShareCoordinator
import com.example.winexplorer.network.SmbClientManager
import com.example.winexplorer.ui.OfficeCreatedDialogState
import com.example.winexplorer.ui.OfficeCreatedPathDialog
import com.example.winexplorer.ui.OpenWithDialog
import com.example.winexplorer.ui.OpenWithDialogState
import com.example.winexplorer.ui.WinExplorerActions
import com.example.winexplorer.ui.WinExplorerScreen
import com.example.winexplorer.ui.theme.WinExplorerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

/** 新窗口启动时携带的目标文件夹路径（由「在不同窗口中打开不同的文件夹」触发） */
private const val EXTRA_START_PATH = "com.example.winexplorer.extra.START_PATH"

/** 标签页标题：与 Windows 资源管理器一致，取当前文件夹名或特殊位置名称。 */
private fun tabTitleForPath(path: String): String = when {
    path == ExplorerUiState.THIS_PC_PATH -> "此电脑"
    path == ExplorerUiState.NETWORK_PATH -> "网络"
    path.startsWith(ExplorerUiState.SMB_PREFIX) ->
        path.trimEnd('/').substringAfterLast('/').ifBlank { "网络位置" }
    path == "/" -> "根目录"
    path == ExplorerUiState.DEFAULT_ROOT_PATH -> "内部存储"
    else -> path.trimEnd('/').substringAfterLast('/').ifBlank { path }
}

class MainActivity : ComponentActivity() {

    private lateinit var shizukuManager: ShizukuServiceManager
    private lateinit var defaultAppManager: DefaultAppManager
    private lateinit var smbManager: SmbClientManager
    private lateinit var fontSettingsManager: FontSettingsManager
    private lateinit var folderOptionsManager: FolderOptionsManager
    private var appFontFamily by mutableStateOf<FontFamily?>(null)
    private var contentSearchJob: Job? = null

    private var networkScanJob: Job? = null
    private var volumeRescanJob: Job? = null
    private var retainedAppShizuku = false
    private var knownExternalVolumeIds: Set<String>? = null
    private val safPromptedVolumeIds = mutableSetOf<String>()

    private lateinit var actions: WinExplorerActions

    /** 主窗口内是否有 Compose 文本输入框正在编辑（地址栏/搜索框），用于避免快捷键抢占文字编辑按键 */
    private var mainTextInputFocused by mutableStateOf(false)
    /** 由硬件快捷键触发的界面请求计数（Compose 侧监听计数变化后打开对应弹窗） */
    private var deleteKeyTick by mutableStateOf(0)
    private var renameKeyTick by mutableStateOf(0)
    private var newFolderKeyTick by mutableStateOf(0)
    private var propertiesKeyTick by mutableStateOf(0)

    private data class ExplorerTab(val id: String, val state: ExplorerUiState)

    private var tabs by mutableStateOf<List<ExplorerTab>>(emptyList())
    private var activeTabId by mutableStateOf("")
    private var tabIdCounter = 1
    private var uiStateBacking by mutableStateOf(
        ExplorerUiState(currentPath = ExplorerUiState.THIS_PC_PATH)
    )

    /** 当前激活标签页的状态；写入时同步回该标签页的快照，切换标签页时恢复 */
    private var uiState: ExplorerUiState
        get() = uiStateBacking
        set(value) {
            uiStateBacking = value
            val id = activeTabId
            if (id.isNotEmpty()) {
                val idx = tabs.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val updated = tabs.toMutableList()
                    updated[idx] = updated[idx].copy(state = value)
                    tabs = updated
                }
            }
        }
    private var openWithState by mutableStateOf<OpenWithDialogState?>(null)
    private var officeCreatedDialogState by mutableStateOf<OfficeCreatedDialogState?>(null)
    private var pendingPreviewUri by mutableStateOf<Uri?>(null)
    private var pendingRefreshAfterExternalEdit = false
    private var activeWpsEditTargetPath: String? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val allFilesAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        syncStoragePermissionState(reloadIfGranted = true)
    }

    private var pendingSafVolumeId: String? = null

    private val legacyStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        syncStoragePermissionState(reloadIfGranted = true)
    }

    private val safAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == RESULT_OK && uri != null) {
            val savedId = shizukuManager.safManager.saveGrantedTreeUri(uri, pendingSafVolumeId)
            pendingSafVolumeId = null
            if (savedId != null) {
                loadVolumes(autoAuthorizeNew = false)
                if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                    loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
                }
            } else {
                showToast("无法识别所选外置设备目录")
            }
        } else {
            pendingSafVolumeId = null
        }
    }

    private val mediaMountReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val expectMount = action == Intent.ACTION_MEDIA_MOUNTED || action == Intent.ACTION_MEDIA_CHECKING
            scheduleVolumeRescan(expectNewVolume = expectMount)
        }
    }

    private val usbAndVolumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                "android.os.storage.action.VOLUME_STATE_CHANGED" -> {
                    scheduleVolumeRescan(expectNewVolume = true)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    scheduleVolumeRescan(expectNewVolume = false)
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
            val targetPath = activeWpsEditTargetPath ?: return
            if (savedPath == targetPath || targetPath.startsWith(ExplorerUiState.SMB_PREFIX)) return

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
                            loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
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
                    scheduleVolumeRescan(expectNewVolume = mounted)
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
        shizukuManager = app.shizukuManager
        defaultAppManager = DefaultAppManager(applicationContext)
        smbManager = app.smbManager
        fontSettingsManager = FontSettingsManager(applicationContext)
        appFontFamily = runCatching {
            fontSettingsManager.resolveFontFamily(fontSettingsManager.loadState())
        }.getOrNull()

        folderOptionsManager = FolderOptionsManager(applicationContext)
        val folderOptions = folderOptionsManager.load()
        val viewDefaults = folderOptionsManager.loadViewDefaults()
        val restoredPath = if (folderOptions.restoreLastFolder) {
            folderOptionsManager.lastPath()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val requestedStartPath = intent?.getStringExtra(EXTRA_START_PATH)
            ?.takeIf { it.isNotBlank() }
        val startPath = requestedStartPath ?: restoredPath ?: when (folderOptions.startLocation) {
            StartLocation.QUICK_ACCESS -> ExplorerUiState.DEFAULT_ROOT_PATH
            StartLocation.THIS_PC -> ExplorerUiState.THIS_PC_PATH
        }
        uiState = uiState.copy(
            currentPath = startPath,
            folderOptions = folderOptions,
            isCompactView = folderOptions.compactView,
            showItemCheckBoxes = folderOptions.showItemCheckBoxes,
            showFileExtensions = !folderOptions.hideFileExtensions,
            showHiddenFiles = folderOptions.showHiddenFiles,
            recentFolders = folderOptionsManager.recentFolders(),
            viewMode = viewDefaults?.viewMode ?: ViewMode.DETAILS,
            sortColumn = viewDefaults?.sortColumn ?: SortColumn.NAME,
            sortOrder = viewDefaults?.sortOrder ?: SortOrder.ASCENDING,
            groupBy = viewDefaults?.groupBy ?: GroupByColumn.NONE
        )

        app.retainShizukuClient()
        retainedAppShizuku = true

        // 初始化首个标签页
        activeTabId = "tab-1"
        tabIdCounter = 1
        tabs = listOf(ExplorerTab("tab-1", uiState))

        uiState = uiState.copy(
            smbConnections = smbManager.getConnections(),
            lanShareStatus = LanShareCoordinator.status.value,
            hasAllFilesAccess = checkHasAllFilesAccess()
        )
        registerStorageHotPlugListeners()

        actions = createExplorerActions()

        setContent {
            val connectionState by shizukuManager.connectionState.collectAsState()
            val serverUid by shizukuManager.serverUid.collectAsState()
            val lanShareStatus by LanShareCoordinator.status.collectAsState()
            val focusRequester = remember { FocusRequester() }

            LaunchedEffect(connectionState, serverUid) {
                val previousState = uiState.shizukuState
                uiState = uiState.copy(
                    shizukuState = connectionState,
                    serverUid = serverUid
                )
                if (connectionState == ShizukuConnectionState.CONNECTED &&
                    previousState != ShizukuConnectionState.CONNECTED
                ) {
                    if (!checkHasAllFilesAccess()) {
                        shizukuManager.tryAutoGrantStoragePermissions()
                        syncStoragePermissionState(reloadIfGranted = false)
                    }
                    loadVolumes(autoAuthorizeNew = true)
                    if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                        loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
                    }
                }
            }

            LaunchedEffect(lanShareStatus) {
                uiState = uiState.copy(lanShareStatus = lanShareStatus)
                val shareErr = lanShareStatus.errorMessage
                if (!shareErr.isNullOrBlank()) {
                    showToast(shareErr)
                }
            }

            LaunchedEffect(Unit) {
                loadVolumes()
                if (!uiState.isVirtualRoot) {
                    loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
                }
                focusRequester.requestFocus()
            }

            BackHandler(
                enabled = uiState.searchQuery.isNotEmpty() ||
                    uiState.selectedPaths.isNotEmpty() ||
                    uiState.backStack.isNotEmpty()
            ) {
                when {
                    uiState.searchQuery.isNotEmpty() -> {
                        uiState = uiState.copy(searchQuery = "")
                    }
                    uiState.selectedPaths.isNotEmpty() -> {
                        actions.clearSelection()
                    }
                    uiState.backStack.isNotEmpty() -> {
                        actions.navigateBack()
                    }
                }
            }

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
                        deleteKeyRequestTick = deleteKeyTick,
                        renameKeyRequestTick = renameKeyTick,
                        newFolderKeyRequestTick = newFolderKeyTick,
                        propertiesKeyRequestTick = propertiesKeyTick
                    )

                    val picker = openWithState
                    if (picker != null) {
                        OpenWithDialog(
                            state = picker,
                            onDismiss = { openWithState = null },
                            onLaunchOnce = { chosen ->
                                val uri = pendingPreviewUri
                                openWithState = null
                                if (uri != null) {
                                    launchWithComponent(picker.item, uri, chosen.componentName)
                                }
                            },
                            onLaunchAlways = { chosen ->
                                defaultAppManager.setDefaultComponent(picker.item.name, chosen.componentName)
                                val ext = picker.item.extension.ifEmpty { "此类型" }
                                showToast("已将 ${chosen.label} 设为 .$ext 默认打开方式")
                                val uri = pendingPreviewUri
                                val shouldLaunch = !picker.isDefaultPickerMode
                                openWithState = null
                                if (shouldLaunch && uri != null) {
                                    launchWithComponent(picker.item, uri, chosen.componentName)
                                }
                            },
                            onClearDefault = {
                                defaultAppManager.clearDefaultComponent(picker.item.name)
                                showToast("已清除默认打开方式")
                                val uri = pendingPreviewUri
                                if (uri != null) {
                                    val refreshedApps = defaultAppManager.queryAppsForFile(picker.item.name, uri)
                                    openWithState = picker.copy(
                                        apps = refreshedApps,
                                        currentDefaultLabel = null
                                    )
                                } else {
                                    openWithState = null
                                }
                            },
                            onFallbackSystemChooser = {
                                val uri = pendingPreviewUri
                                openWithState = null
                                if (uri != null) {
                                    launchSystemChooser(picker.item, uri)
                                }
                            }
                        )
                    }

                    val officeCreated = officeCreatedDialogState
                    if (officeCreated != null) {
                        OfficeCreatedPathDialog(
                            state = officeCreated,
                            onDismiss = { officeCreatedDialogState = null },
                            onCopyPath = { copyText ->
                                val cm = getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("path", copyText))
                                showToast("已复制地址: $copyText")
                            },
                            onOpenWithWps = {
                                val uri = officeCreated.fallbackUri
                                officeCreatedDialogState = null
                                if (uri != null) {
                                    activeWpsEditTargetPath = officeCreated.item.path
                                    pendingRefreshAfterExternalEdit = true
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

    override fun onResume() {
        super.onResume()
        shizukuManager.refreshState()
        syncStoragePermissionState(reloadIfGranted = true)
        loadVolumes(autoAuthorizeNew = true)
        if (pendingRefreshAfterExternalEdit) {
            pendingRefreshAfterExternalEdit = false
            if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
            }
        }
    }

    override fun onDestroy() {
        volumeRescanJob?.cancel()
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

    private fun checkHasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun syncStoragePermissionState(reloadIfGranted: Boolean) {
        val granted = checkHasAllFilesAccess()
        val prev = uiState.hasAllFilesAccess
        if (granted != prev) {
            uiState = uiState.copy(hasAllFilesAccess = granted)
            if (reloadIfGranted && granted) {
                loadVolumes()
                if (!uiState.isVirtualRoot && !uiState.isSmbPath) {
                    loadDirectory(uiState.currentPath)
                }
            }
        }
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
     */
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
            KeyEvent.KEYCODE_MOVE_END -> true
            else -> false
        }
    }

    private fun handleHardwareKey(event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return false
        if (mainTextInputFocused && isTextEditingKey(event)) return false

        val code = event.keyCode
        val ctrl = event.isCtrlPressed
        val alt = event.isAltPressed
        val shift = event.isShiftPressed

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
                requestNewFolderDialog()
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
                requestDeleteConfirmation()
                true
            }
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
                requestPropertiesDialog()
                true
            }
            code == KeyEvent.KEYCODE_F2 -> {
                requestRenameDialog()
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
                    requestDeleteConfirmation()
                } else {
                    actions.navigateUp()
                }
                true
            }
            code == KeyEvent.KEYCODE_FORWARD_DEL -> {
                requestDeleteConfirmation()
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

    private fun requestDeleteConfirmation() {
        if (uiState.isVirtualRoot || uiState.selectedItems.isEmpty()) return
        deleteKeyTick++
    }

    private fun requestRenameDialog() {
        if (uiState.isVirtualRoot || uiState.selectedItems.size != 1) return
        renameKeyTick++
    }

    private fun requestNewFolderDialog() {
        if (uiState.isVirtualRoot) return
        newFolderKeyTick++
    }

    private fun requestPropertiesDialog() {
        if (uiState.selectedItems.size != 1) return
        propertiesKeyTick++
    }

    private fun createExplorerActions(): WinExplorerActions = object : WinExplorerActions {
        override fun navigateTo(path: String) {
            val normalized = when (path) {
                ExplorerUiState.THIS_PC_PATH -> ExplorerUiState.THIS_PC_PATH
                ExplorerUiState.NETWORK_PATH -> ExplorerUiState.NETWORK_PATH
                "/" -> "/"
                else -> path.trimEnd('/')
            }
            if (normalized == uiState.currentPath) {
                refreshPathContent(normalized, forceScanNetwork = false)
                return
            }
            uiState = uiState.copy(
                backStack = uiState.backStack + uiState.currentPath,
                forwardStack = emptyList(),
                currentPath = normalized,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                errorMessage = null
            )
            contentSearchJob?.cancel()
            recordVisitedFolder(normalized)
            refreshPathContent(normalized, forceScanNetwork = uiState.discoveredHosts.isEmpty())
        }

        override fun navigateBack() {
            if (uiState.backStack.isEmpty()) return
            val target = uiState.backStack.last()
            uiState = uiState.copy(
                backStack = uiState.backStack.dropLast(1),
                forwardStack = uiState.forwardStack + uiState.currentPath,
                currentPath = target,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                errorMessage = null
            )
            contentSearchJob?.cancel()
            recordVisitedFolder(target)
            refreshPathContent(target, forceScanNetwork = false)
        }

        override fun navigateForward() {
            if (uiState.forwardStack.isEmpty()) return
            val target = uiState.forwardStack.last()
            uiState = uiState.copy(
                backStack = uiState.backStack + uiState.currentPath,
                forwardStack = uiState.forwardStack.dropLast(1),
                currentPath = target,
                selectedPaths = emptySet(),
                lastSelectedAnchorPath = null,
                searchQuery = "",
                contentMatches = emptySet(),
                errorMessage = null
            )
            contentSearchJob?.cancel()
            recordVisitedFolder(target)
            refreshPathContent(target, forceScanNetwork = false)
        }

        override fun navigateUp() {
            val current = uiState.currentPath
            if (current == ExplorerUiState.THIS_PC_PATH || current == ExplorerUiState.NETWORK_PATH) return
            if (current == "/") {
                navigateTo(ExplorerUiState.THIS_PC_PATH)
                return
            }
            if (current.startsWith(ExplorerUiState.SMB_PREFIX)) {
                val isSmbRoot = uiState.smbConnections.any {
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
            val isVolumeRoot = uiState.storageVolumes.any { it.path.trimEnd('/') == current.trimEnd('/') }
            if (isVolumeRoot) {
                navigateTo(ExplorerUiState.THIS_PC_PATH)
                return
            }
            val parent = File(current).parent ?: "/"
            navigateTo(parent)
        }

        override fun refresh() {
            shizukuManager.refreshState()
            syncStoragePermissionState(reloadIfGranted = false)
            loadVolumes()
            when {
                uiState.isNetwork -> scanNetwork()
                !uiState.isThisPc -> loadDirectory(uiState.currentPath)
            }
        }

        override fun refreshVolumes() {
            shizukuManager.refreshState()
            loadVolumes()
            showToast("正在重新扫描存储设备...")
        }

        override fun toggleSidebar() {
            uiState = uiState.copy(isSidebarVisible = !uiState.isSidebarVisible)
        }

        override fun toggleCompactView() {
            val next = !uiState.isCompactView
            val options = uiState.folderOptions.copy(compactView = next)
            folderOptionsManager.save(options)
            uiState = uiState.copy(isCompactView = next, folderOptions = options)
        }

        override fun toggleItemCheckBoxes() {
            val next = !uiState.showItemCheckBoxes
            val options = uiState.folderOptions.copy(showItemCheckBoxes = next)
            folderOptionsManager.save(options)
            uiState = uiState.copy(showItemCheckBoxes = next, folderOptions = options)
        }

        override fun toggleFileExtensions() {
            val next = !uiState.showFileExtensions
            val options = uiState.folderOptions.copy(hideFileExtensions = !next)
            folderOptionsManager.save(options)
            uiState = uiState.copy(showFileExtensions = next, folderOptions = options)
        }

        override fun toggleHiddenFiles() {
            val next = !uiState.showHiddenFiles
            val options = uiState.folderOptions.copy(showHiddenFiles = next)
            folderOptionsManager.save(options)
            uiState = uiState.copy(showHiddenFiles = next, folderOptions = options)
        }

        override fun updateFolderOptions(options: FolderOptionsState) {
            folderOptionsManager.save(options)
            uiState = uiState.copy(
                folderOptions = options,
                isCompactView = options.compactView,
                showItemCheckBoxes = options.showItemCheckBoxes,
                showFileExtensions = !options.hideFileExtensions,
                showHiddenFiles = options.showHiddenFiles
            )
            if (options.searchContent) {
                scheduleContentSearch(uiState.searchQuery)
            } else if (uiState.contentMatches.isNotEmpty()) {
                uiState = uiState.copy(contentMatches = emptySet())
            }
        }

        override fun applyViewToAllFolders() {
            folderOptionsManager.saveViewDefaults(
                FolderViewDefaults(
                    viewMode = uiState.viewMode,
                    sortColumn = uiState.sortColumn,
                    sortOrder = uiState.sortOrder,
                    groupBy = uiState.groupBy
                )
            )
        }

        override fun resetFolderViews() {
            folderOptionsManager.clearViewDefaults()
            val options = uiState.folderOptions.copy(
                compactView = false,
                showItemCheckBoxes = false,
                hideFileExtensions = false,
                showHiddenFiles = false
            )
            folderOptionsManager.save(options)
            uiState = uiState.copy(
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

        override fun clearExplorerHistory() {
            folderOptionsManager.clearHistory()
            uiState = uiState.copy(recentFolders = emptyList())
        }

        override fun selectTab(tabId: String) {
            performSelectTab(tabId)
        }

        override fun newTab() {
            performNewTab()
        }

        override fun closeTab(tabId: String) {
            performCloseTab(tabId)
        }

        override fun popOutTab(tabId: String) {
            performPopOutTab(tabId)
        }

        override fun nextTab() {
            performNextTab()
        }

        override fun setViewMode(mode: ViewMode) {
            uiState = uiState.copy(viewMode = mode)
        }

        override fun setRightPaneMode(mode: RightPaneMode) {
            uiState = uiState.copy(rightPaneMode = mode)
        }

        override fun setSort(column: SortColumn, order: SortOrder) {
            uiState = uiState.copy(sortColumn = column, sortOrder = order)
        }

        override fun setGroupBy(groupBy: GroupByColumn) {
            uiState = uiState.copy(groupBy = groupBy)
        }

        override fun onSortHeaderClick(column: SortColumn) {
            val newOrder = if (uiState.sortColumn == column) {
                if (uiState.sortOrder == SortOrder.ASCENDING) SortOrder.DESCENDING else SortOrder.ASCENDING
            } else {
                SortOrder.ASCENDING
            }
            uiState = uiState.copy(sortColumn = column, sortOrder = newOrder)
        }

        override fun onSearchQueryChange(query: String) {
            uiState = uiState.copy(
                searchQuery = query,
                contentMatches = if (query.isBlank()) emptySet() else uiState.contentMatches
            )
            scheduleContentSearch(query)
        }

        override fun onItemClick(item: FileItemParcel, ctrlPressed: Boolean, shiftPressed: Boolean) {
            val visible = uiState.visibleItems
            val currentSelection = uiState.selectedPaths

            when {
                shiftPressed && uiState.lastSelectedAnchorPath != null -> {
                    val anchorIdx = visible.indexOfFirst { it.path == uiState.lastSelectedAnchorPath }
                    val targetIdx = visible.indexOfFirst { it.path == item.path }
                    if (anchorIdx >= 0 && targetIdx >= 0) {
                        val range = if (anchorIdx <= targetIdx) anchorIdx..targetIdx else targetIdx..anchorIdx
                        val rangePaths = range.map { visible[it].path }.toSet()
                        val merged = if (ctrlPressed) currentSelection + rangePaths else rangePaths
                        uiState = uiState.copy(selectedPaths = merged)
                        return
                    }
                }

                ctrlPressed -> {
                    val next = if (item.path in currentSelection) {
                        currentSelection - item.path
                    } else {
                        currentSelection + item.path
                    }
                    uiState = uiState.copy(
                        selectedPaths = next,
                        lastSelectedAnchorPath = item.path
                    )
                    return
                }
            }

            uiState = uiState.copy(
                selectedPaths = setOf(item.path),
                lastSelectedAnchorPath = item.path
            )
        }

        override fun onItemToggleCheck(item: FileItemParcel) {
            val current = uiState.selectedPaths
            val next = if (item.path in current) current - item.path else current + item.path
            uiState = uiState.copy(
                selectedPaths = next,
                lastSelectedAnchorPath = item.path
            )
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

        override fun clearSelection() {
            if (uiState.selectedPaths.isNotEmpty()) {
                uiState = uiState.copy(selectedPaths = emptySet(), lastSelectedAnchorPath = null)
            }
        }

        override fun selectAll() {
            if (uiState.isVirtualRoot) return
            val allPaths = uiState.visibleItems.map { it.path }.toSet()
            uiState = uiState.copy(selectedPaths = allPaths)
        }

        override fun copySelected() {
            val items = uiState.selectedItems
            if (items.isEmpty()) return
            uiState = uiState.copy(
                clipboard = ClipboardState(items = items, mode = ClipboardMode.COPY)
            )
            showToast("已复制 ${items.size} 个项目")
        }

        override fun cutSelected() {
            val items = uiState.selectedItems
            if (items.isEmpty()) return
            uiState = uiState.copy(
                clipboard = ClipboardState(items = items, mode = ClipboardMode.CUT)
            )
            showToast("已剪切 ${items.size} 个项目")
        }

        override fun pasteIntoDirectory(destDirPath: String) {
            if (destDirPath == ExplorerUiState.THIS_PC_PATH || destDirPath == ExplorerUiState.NETWORK_PATH) return
            val clipboard = uiState.clipboard
            if (clipboard.isEmpty) return

            lifecycleScope.launch {
                uiState = uiState.copy(isLoading = true)
                val involvesSmb = destDirPath.startsWith(ExplorerUiState.SMB_PREFIX) ||
                    clipboard.items.any { it.path.startsWith(ExplorerUiState.SMB_PREFIX) }
                val result = if (!involvesSmb) {
                    shizukuManager.pasteFiles(clipboard.items, destDirPath, clipboard.mode)
                } else {
                    pasteCrossFilesystem(clipboard.items, destDirPath, clipboard.mode)
                }
                result.onSuccess {
                    if (clipboard.mode == ClipboardMode.CUT) {
                        uiState = uiState.copy(clipboard = ClipboardState())
                    }
                    showToast("粘贴完成")
                    loadDirectory(uiState.currentPath)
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
                val res = if (parent.startsWith(ExplorerUiState.SMB_PREFIX)) {
                    smbManager.createDirectory(parent, name)
                } else {
                    shizukuManager.createDirectory(parent, name)
                }
                res.onSuccess {
                    showToast("已创建文件夹: $name")
                    loadDirectory(parent)
                }.onFailure { err ->
                    showToast(err.message ?: "创建文件夹失败")
                }
            }
        }

        override fun createFile(name: String) {
            val parent = uiState.currentPath
            if (parent == ExplorerUiState.THIS_PC_PATH || parent == ExplorerUiState.NETWORK_PATH) return
            lifecycleScope.launch {
                val res = if (parent.startsWith(ExplorerUiState.SMB_PREFIX)) {
                    smbManager.createFile(parent, name)
                } else {
                    shizukuManager.createFile(parent, name)
                }
                res.onSuccess {
                    showToast("已创建文件: $name")
                    loadDirectory(parent)
                }.onFailure { err ->
                    showToast(err.message ?: "创建文件失败")
                }
            }
        }

        override fun createOfficeDocumentAndOpenWps(type: OfficeDocType) {
            val parent = uiState.currentPath
            if (uiState.isVirtualRoot) return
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
                            loadDirectory(parent, allowAutoSafPrompt = false)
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
                        officeCreatedDialogState = OfficeCreatedDialogState(
                            item = created,
                            parentDir = parent,
                            mimeType = type.mimeType,
                            fallbackUri = fallbackUri,
                            hint = "已在当前网络目录创建空白文档。由于 WPS 无法直接就地写入 SMB 网络路径，您可以复制上方地址或先打开本地缓存副本。"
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
                        loadDirectory(parent, allowAutoSafPrompt = false)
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
                            activeWpsEditTargetPath = matchedCreated.path
                            pendingRefreshAfterExternalEdit = true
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
                    activeWpsEditTargetPath = matchedCreated.path
                    officeCreatedDialogState = OfficeCreatedDialogState(
                        item = matchedCreated,
                        parentDir = parent,
                        mimeType = type.mimeType,
                        fallbackUri = fallbackUri,
                        hint = hint
                    )
                }.onFailure { err ->
                    showToast(err.message ?: "创建${type.label}失败")
                }
            }
        }

        override fun renameItem(item: FileItemParcel, newName: String) {
            lifecycleScope.launch {
                val res = if (item.path.startsWith(ExplorerUiState.SMB_PREFIX)) {
                    smbManager.renameItem(item.path, newName)
                } else {
                    shizukuManager.renameFile(item.path, newName)
                }
                res.onSuccess {
                    showToast("已重命名为 $newName")
                    loadDirectory(uiState.currentPath)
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
                val localTargets = targets.filterNot { it.startsWith(ExplorerUiState.SMB_PREFIX) }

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

                val currentFailure = failure
                if (currentFailure == null) {
                    uiState = uiState.copy(selectedPaths = emptySet(), lastSelectedAnchorPath = null)
                    showToast("已删除 ${targets.size} 个项目")
                    loadDirectory(uiState.currentPath)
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
                            loadDirectory(destDir)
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
                            loadDirectory(destParent)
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
                        scheduleVolumeRescan(expectNewVolume = false)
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
                        Uri.parse("package:$packageName")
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
            launchSafAccessPicker(targetPath)
        }

        override suspend fun loadPreviewFile(item: FileItemParcel): Result<File> {
            return prepareFileForAccess(item)
        }

        override fun scanNetwork() {
            networkScanJob?.cancel()
            networkScanJob = lifecycleScope.launch {
                uiState = uiState.copy(isScanningNetwork = true)
                val hosts = try {
                    LanDiscoveryManager.scanLanHosts(applicationContext)
                } catch (_: Exception) {
                    emptyList()
                }
                uiState = uiState.copy(
                    discoveredHosts = hosts,
                    isScanningNetwork = false
                )
            }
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
    private fun openFolderInNewWindow(path: String) {
        recordVisitedFolder(path)
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_START_PATH, path)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            showToast("无法在新窗口中打开：${e.message ?: "未知错误"}")
        }
    }

    // ---------------------------------------------------------------------
    // 标签页管理
    // ---------------------------------------------------------------------

    /** 切换标签页：恢复该标签页的路径/目录内容/选中/前进后退栈，同时叠加全局显示设置。 */
    private fun performSelectTab(tabId: String) {
        if (tabId == activeTabId) return
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        contentSearchJob?.cancel()
        val global = uiState
        val merged = tab.state.copy(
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
        activeTabId = tabId
        uiState = merged
    }

    /** 新建标签页：默认打开「此电脑」，继承当前显示设置与权限状态。 */
    private fun performNewTab() {
        val global = uiState
        val fresh = ExplorerUiState(currentPath = ExplorerUiState.THIS_PC_PATH).copy(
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
        contentSearchJob?.cancel()
        val id = "tab-${++tabIdCounter}"
        val tab = ExplorerTab(id, fresh)
        tabs = tabs + tab
        activeTabId = id
        uiStateBacking = fresh
        loadVolumes()
    }

    /** 关闭标签页（至少保留一个标签页）；关闭激活标签时切换到相邻标签。 */
    private fun performCloseTab(tabId: String) {
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val remaining = tabs.toMutableList().also { it.removeAt(idx) }
        tabs = remaining
        if (tabId == activeTabId) {
            contentSearchJob?.cancel()
            val next = remaining.getOrElse(idx) { remaining.last() }
            activeTabId = next.id
            uiStateBacking = next.state
        }
    }

    /** 将标签页弹出为独立窗口（新任务窗口），多标签时原窗口移除该标签。 */
    private fun performPopOutTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        val path = tab.state.currentPath
        openFolderInNewWindow(path)
        if (tabs.size > 1) {
            performCloseTab(tabId)
        }
        showToast("已在新窗口中打开：${tabTitleForPath(path)}")
    }

    /** 切换到下一个标签页（Ctrl+Tab 循环）。 */
    private fun performNextTab() {
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        val next = tabs[(idx + 1) % tabs.size]
        performSelectTab(next.id)
    }

    private fun recordVisitedFolder(path: String) {        if (path.startsWith("winexplorer://") || path.startsWith(ExplorerUiState.SMB_PREFIX)) return
        folderOptionsManager.saveLastPath(path)
        folderOptionsManager.addRecentFolder(path)
        val recents = folderOptionsManager.recentFolders()
        if (uiState.recentFolders != recents) {
            uiState = uiState.copy(recentFolders = recents)
        }
    }

    /**
     * 「始终搜索文件名和内容」：
     * - 文本/代码/配置类文件（流式解码，支持 UTF-8 / UTF-16 / GBK），本地 ≤32 MB
     * - Office Open XML 文档（docx / xlsx / pptx）提取正文 XML 检索
     * - 本地受限目录经 Shizuku / SAF 读取流；SMB 路径下载 ≤4 MB 候选文件到临时缓存后检索
     */
    private fun scheduleContentSearch(rawQuery: String) {
        contentSearchJob?.cancel()
        val query = rawQuery.trim()
        if (query.isEmpty() || !uiState.folderOptions.searchContent) {
            if (uiState.contentMatches.isNotEmpty()) {
                uiState = uiState.copy(contentMatches = emptySet())
            }
            return
        }
        val snapshot = uiState.items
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
        contentSearchJob = lifecycleScope.launch {
            delay(250)
            val matches = withContext(Dispatchers.IO) {
                val result = HashSet<String>()
                for (item in localCandidates) {
                    val hit = runCatching {
                        val direct = File(item.path).takeIf {
                            it.isFile && it.canRead() && it.length() <= ContentSearch.MAX_LOCAL_BYTES
                        }
                        if (direct != null) {
                            ContentSearch.searchFile(direct, item.extension, query, ContentSearch.MAX_LOCAL_BYTES)
                        } else {
                            val stream = shizukuManager.openReadStreamSync(item.path).getOrNull()
                                ?: return@runCatching false
                            stream.use {
                                ContentSearch.searchStream(it, item.extension, query, ContentSearch.MAX_LOCAL_BYTES)
                            }
                        }
                    }.getOrDefault(false)
                    if (hit) result.add(item.path)
                }
                if (smbCandidates.isNotEmpty()) {
                    val tempDir = File(cacheDir, "content_search").apply { mkdirs() }
                    for (item in smbCandidates) {
                        val tempFile = File(tempDir, "search_${System.nanoTime()}_${item.name.hashCode()}")
                        try {
                            val downloaded = smbManager.downloadToLocalFile(item.path, tempFile).getOrNull()
                            if (downloaded != null &&
                                ContentSearch.searchFile(downloaded, item.extension, query, ContentSearch.MAX_SMB_BYTES)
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
            if (uiState.searchQuery.trim() == query) {
                uiState = uiState.copy(contentMatches = matches)
            }
        }
    }

    private fun refreshPathContent(path: String, forceScanNetwork: Boolean) {
        when (path) {
            ExplorerUiState.THIS_PC_PATH -> loadVolumes()
            ExplorerUiState.NETWORK_PATH -> {
                uiState = uiState.copy(
                    items = emptyList(),
                    isLoading = false,
                    errorMessage = null,
                    smbConnections = smbManager.getConnections()
                )
                if (forceScanNetwork) {
                    createExplorerActions().scanNetwork()
                }
            }
            else -> loadDirectory(path)
        }
    }

    private fun launchSafAccessPicker(targetPath: String) {
        val normTarget = targetPath.trimEnd('/')
        val vol = uiState.storageVolumes.firstOrNull {
            !it.isPrimary && (normTarget == it.path.trimEnd('/') || normTarget.startsWith("${it.path.trimEnd('/')}/"))
        }
        val volId = vol?.id ?: shizukuManager.safManager.extractVolumeId(targetPath)
        pendingSafVolumeId = volId
        if (!volId.isNullOrBlank()) {
            safPromptedVolumeIds.add(volId.lowercase())
        }
        try {
            val intent = shizukuManager.safManager.buildOpenDocumentTreeIntent(volId ?: targetPath)
            safAccessLauncher.launch(intent)
        } catch (_: Exception) {
            showToast("无法拉起系统文件授权选择器")
        }
    }

    private fun scheduleVolumeRescan(expectNewVolume: Boolean) {
        volumeRescanJob?.cancel()
        volumeRescanJob = lifecycleScope.launch {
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

    private fun loadVolumes(autoAuthorizeNew: Boolean = false) {
        lifecycleScope.launch {
            performLoadVolumes(autoAuthorizeNew = autoAuthorizeNew)
        }
    }

    private suspend fun performLoadVolumes(autoAuthorizeNew: Boolean): Boolean {
        val volumes = shizukuManager.discoverStorageVolumes()
        uiState = uiState.copy(
            storageVolumes = volumes,
            smbConnections = smbManager.getConnections()
        )
        val currentExtIds = volumes.filter { !it.isPrimary }.map { it.id.lowercase() }.toSet()
        safPromptedVolumeIds.retainAll(currentExtIds)

        val previousIds = knownExternalVolumeIds
        knownExternalVolumeIds = currentExtIds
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
                uiState.shizukuState == ShizukuConnectionState.CONNECTED
            ) {
                shizukuManager.tryAutoGrantStoragePermissions()
                syncStoragePermissionState(reloadIfGranted = false)
                val refreshed = shizukuManager.discoverStorageVolumes()
                uiState = uiState.copy(storageVolumes = refreshed)
                val refreshedVol = refreshed.firstOrNull { it.id.equals(targetVol.id, ignoreCase = true) } ?: targetVol
                accessible = shizukuManager.canAccessVolume(refreshedVol)
            }
            if (!accessible &&
                targetVol.id.lowercase() !in safPromptedVolumeIds &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                launchSafAccessPicker(targetVol.path)
            } else if (accessible && !uiState.isVirtualRoot && !uiState.isSmbPath && uiState.errorMessage != null) {
                loadDirectory(uiState.currentPath, allowAutoSafPrompt = false)
            }
        }
        return true
    }

    private fun loadDirectory(path: String, allowAutoSafPrompt: Boolean = true) {
        when {
            path == ExplorerUiState.THIS_PC_PATH -> {
                loadVolumes()
                return
            }
            path == ExplorerUiState.NETWORK_PATH -> {
                uiState = uiState.copy(
                    items = emptyList(),
                    isLoading = false,
                    errorMessage = null,
                    smbConnections = smbManager.getConnections()
                )
                return
            }
        }

        lifecycleScope.launch {
            uiState = uiState.copy(isLoading = true, errorMessage = null)
            val result = if (path.startsWith(ExplorerUiState.SMB_PREFIX)) {
                smbManager.listDirectory(path)
            } else {
                shizukuManager.listDirectory(path)
            }
            result
                .onSuccess { items ->
                    uiState = uiState.copy(
                        items = items,
                        isLoading = false,
                        errorMessage = null
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
                        items = emptyList(),
                        isLoading = false,
                        errorMessage = err.message ?: "无法读取目录"
                    )
                    if (allowAutoSafPrompt &&
                        !path.startsWith(ExplorerUiState.SMB_PREFIX) &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        val normPath = path.trimEnd('/')
                        val matchedVol = uiState.storageVolumes.firstOrNull {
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

    private suspend fun prepareFileForAccess(item: FileItemParcel): Result<File> {
        if (!item.path.startsWith(ExplorerUiState.SMB_PREFIX)) {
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
                smbManager.downloadToLocalFile(item.path, targetFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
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
        pendingPreviewUri = uri
        openWithState = OpenWithDialogState(
            item = item,
            apps = apps,
            isDefaultPickerMode = isDefaultPickerMode,
            currentDefaultLabel = currentDefaultLabel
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
                    activeWpsEditTargetPath = item.path
                    pendingRefreshAfterExternalEdit = true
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
                    activeWpsEditTargetPath = item.path
                    pendingRefreshAfterExternalEdit = true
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
                activeWpsEditTargetPath = item.path
                pendingRefreshAfterExternalEdit = true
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
