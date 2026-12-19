package com.example.winexplorer

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.os.storage.StorageManager
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files

/**
 * 封装 Shizuku Binder 生命周期、动态权限申请、UserService 绑定、外置存储卷发现与特权文件流式读取。
 */
class ShizukuServiceManager(
    private val context: Context
) {
    companion object {
        const val REQUEST_CODE_PERMISSION = 1001
        private const val SERVICE_TAG = "WinExplorerFileService"
    }

    val safManager = SafVolumeManager(context)

    private val _connectionState = MutableStateFlow(ShizukuConnectionState.NOT_RUNNING)
    val connectionState: StateFlow<ShizukuConnectionState> = _connectionState.asStateFlow()

    private val _serverUid = MutableStateFlow(-1)
    val serverUid: StateFlow<Int> = _serverUid.asStateFlow()

    @Volatile
    private var fileService: IFileService? = null

    private var isBound = false
    private var listenersRegistered = false
    private var hasAutoRequestedPermission = false

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val versionCode = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            @Suppress("DEPRECATION")
            info.versionCode
        } catch (_: Exception) {
            1
        }
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, FileUserService::class.java.name)
        )
            .daemon(false)
            .tag(SERVICE_TAG)
            .processNameSuffix("file_service")
            .debuggable(isDebuggable)
            .version(versionCode)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                val stub = IFileService.Stub.asInterface(service)
                fileService = stub
                _serverUid.value = try {
                    stub.serverUid
                } catch (_: Exception) {
                    -1
                }
                _connectionState.value = ShizukuConnectionState.CONNECTED
            } else {
                fileService = null
                _serverUid.value = -1
                _connectionState.value = ShizukuConnectionState.NOT_RUNNING
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            fileService = null
            _serverUid.value = -1
            isBound = false
            refreshState()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        fileService = null
        _serverUid.value = -1
        isBound = false
        _connectionState.value = ShizukuConnectionState.NOT_RUNNING
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_PERMISSION) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindUserServiceIfReady()
                } else {
                    _connectionState.value = ShizukuConnectionState.PERMISSION_REQUIRED
                }
            }
        }

    fun register() {
        if (!listenersRegistered) {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = true
        }
        refreshState()
    }

    fun unregister() {
        if (listenersRegistered) {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = false
        }
        if (isBound) {
            try {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            } catch (_: Exception) {
            }
            isBound = false
            fileService = null
        }
    }

    fun refreshState() {
        if (!Shizuku.pingBinder()) {
            fileService = null
            _serverUid.value = -1
            _connectionState.value = ShizukuConnectionState.NOT_RUNNING
            return
        }
        if (Shizuku.isPreV11()) {
            _connectionState.value = ShizukuConnectionState.NOT_RUNNING
            return
        }
        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        if (!granted) {
            _connectionState.value = ShizukuConnectionState.PERMISSION_REQUIRED
            if (!hasAutoRequestedPermission) {
                hasAutoRequestedPermission = true
                try {
                    Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
                } catch (_: Exception) {
                }
            }
            return
        }
        if (fileService != null && fileService?.asBinder()?.pingBinder() == true) {
            _connectionState.value = ShizukuConnectionState.CONNECTED
        } else {
            bindUserServiceIfReady()
        }
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            _connectionState.value = ShizukuConnectionState.NOT_RUNNING
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindUserServiceIfReady()
        } else {
            Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
        }
    }

    private fun bindUserServiceIfReady() {
        if (isBound && fileService != null) return
        _connectionState.value = ShizukuConnectionState.BINDING
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
            isBound = true
        } catch (_: Exception) {
            isBound = false
            _connectionState.value = ShizukuConnectionState.NOT_RUNNING
        }
    }

    suspend fun tryAutoGrantStoragePermissions(): Boolean = withContext(Dispatchers.IO) {
        val service = activeService() ?: return@withContext false
        try {
            service.grantPackageStoragePermissions(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 通过 Shizuku 特权服务卸载（弹出）外置存储卷（U 盘 / SD 卡）。
     * 实际执行由特权进程调用系统 `sm unmount <volumeId>` 完成。
     */
    suspend fun unmountStorageVolume(volumeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val service = activeService()
            ?: return@withContext Result.failure(IllegalStateException("弹出外置存储需要先连接 Shizuku 服务"))
        try {
            if (service.unmountStorageVolume(volumeId)) {
                Result.success(Unit)
            } else {
                val err = try {
                    service.lastError
                } catch (_: Exception) {
                    null
                }
                Result.failure(IllegalStateException(err?.takeIf { it.isNotBlank() } ?: "弹出外置存储失败"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun canAccessVolume(volume: StorageVolumeParcel): Boolean = withContext(Dispatchers.IO) {
        if (safManager.hasGrantForVolume(volume.id) || safManager.hasGrantForPath(volume.path)) {
            return@withContext true
        }
        if (resolveLocalReadableDirectory(volume.path) != null) {
            return@withContext true
        }
        val service = activeService()
        if (service != null) {
            try {
                val pfd = service.listFilesStream(volume.path)
                if (pfd != null) {
                    val count = DataInputStream(BufferedInputStream(ParcelFileDescriptor.AutoCloseInputStream(pfd))).use {
                        it.readInt()
                    }
                    if (count >= 0) return@withContext true
                }
            } catch (_: Exception) {
            }
        }
        false
    }

    /**
     * 合并 Android StorageManager、Shizuku 特权进程与 SAF 授权卷列表，准确识别内部存储、TF/SD 卡及 USB OTG 设备。
     */
    suspend fun discoverStorageVolumes(): List<StorageVolumeParcel> = withContext(Dispatchers.IO) {
        val merged = linkedMapOf<String, StorageVolumeParcel>()
        val idToKey = mutableMapOf<String, String>()

        // 1. 先从系统 StorageManager 获取所有已挂载卷（含 TF 卡、U 盘的系统描述与路径）
        try {
            val sm = context.getSystemService(StorageManager::class.java)
            sm?.storageVolumes?.forEach { volume ->
                val state = volume.state
                if (state == Environment.MEDIA_MOUNTED || state == Environment.MEDIA_MOUNTED_READ_ONLY) {
                    val dir: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        volume.directory
                    } else {
                        try {
                            volume.javaClass.getMethod("getPathFile").invoke(volume) as? File
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val rawPath = dir?.absolutePath ?: if (volume.isPrimary) {
                        "/storage/emulated/0"
                    } else {
                        volume.uuid?.let { "/storage/$it" }
                    }
                    if (rawPath != null) {
                        val id = volume.uuid ?: if (volume.isPrimary) "primary" else rawPath.substringAfterLast('/')
                        val preferredPath = if (volume.isPrimary) {
                            rawPath
                        } else {
                            pickLocallyReadableRoot(rawPath, id) ?: rawPath
                        }
                        var (total, avail) = queryStatFsMulti(preferredPath, id, volume.isPrimary)
                        if (total <= 0L && !volume.isPrimary) {
                            // 目录不可读时也尝试直接 StatFs 候选挂载点（部分 ROM 上获取容量不需要列目录权限）
                            queryDirectStatFsCapacity(
                                listOf(
                                    rawPath,
                                    preferredPath,
                                    "/storage/$id",
                                    "/mnt/media_rw/$id",
                                    "/mnt/pass_through/0/$id",
                                    "/mnt/user/0/$id"
                                )
                            )?.let { (cap, free) ->
                                total = cap
                                avail = free
                            }
                        }
                        if (total <= 0L && !volume.isPrimary) {
                            safManager.resolveRootCapacity(id)?.let { (cap, free) ->
                                total = cap
                                avail = free
                            }
                        }
                        val desc = volume.getDescription(context).orEmpty().ifBlank {
                            if (volume.isPrimary) "内部存储" else "外置存储"
                        }
                        val label = if (volume.isPrimary) "内部存储" else desc
                        val key = preferredPath.trimEnd('/')
                        merged[key] = StorageVolumeParcel(
                            id = id,
                            label = label,
                            path = preferredPath,
                            totalBytes = total,
                            availableBytes = if (total > 0L) avail.coerceIn(0L, total) else 0L,
                            isPrimary = volume.isPrimary,
                            isRemovable = volume.isRemovable
                        )
                        idToKey[id.lowercase()] = key
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. 再通过 Shizuku 特权进程补充扫描 /storage、/mnt/pass_through/0、/mnt/media_rw 与 /proc/mounts
        val service = fileService
        if (service != null && service.asBinder().pingBinder()) {
            try {
                service.listStorageVolumes().forEach { vol ->
                    val normPath = vol.path.trimEnd('/')
                    val existingKeyById = idToKey[vol.id.lowercase()]
                    if (existingKeyById != null) {
                        val existing = merged[existingKeyById]
                        if (existing != null) {
                            // 若 StorageManager 给出不可直接访问的 /mnt/media_rw/<uuid>，而 Shizuku 探测到可读路径，则替换路径
                            val shouldUpgradePath = existingKeyById.startsWith("/mnt/media_rw/") &&
                                !normPath.startsWith("/mnt/media_rw/")
                            val updatedPath = if (shouldUpgradePath) normPath else existing.path
                            val volCapValid = vol.totalBytes > 0L && vol.availableBytes in 0L..vol.totalBytes
                            val updatedTotal = if (existing.totalBytes <= 0L && volCapValid) vol.totalBytes else existing.totalBytes
                            val updatedAvail = if (existing.totalBytes <= 0L && volCapValid) vol.availableBytes else existing.availableBytes
                            if (shouldUpgradePath) {
                                merged.remove(existingKeyById)
                                merged[normPath] = existing.copy(
                                    path = updatedPath,
                                    totalBytes = updatedTotal,
                                    availableBytes = updatedAvail
                                )
                                idToKey[vol.id.lowercase()] = normPath
                            } else if (updatedTotal != existing.totalBytes) {
                                merged[existingKeyById] = existing.copy(
                                    totalBytes = updatedTotal,
                                    availableBytes = updatedAvail
                                )
                            }
                        }
                    } else {
                        val samePath = merged[normPath]
                        val volCapValid = vol.totalBytes > 0L && vol.availableBytes in 0L..vol.totalBytes
                        if (samePath != null) {
                            // 部分 ROM 的挂载目录名与 StorageManager 报告的外置卷 uuid 不一致：
                            // id 未匹配但挂载路径相同，仍视为同一卷并补齐缺失的容量信息。
                            if (samePath.totalBytes <= 0L && volCapValid) {
                                merged[normPath] = samePath.copy(
                                    totalBytes = vol.totalBytes,
                                    availableBytes = vol.availableBytes
                                )
                            }
                        } else {
                            merged[normPath] = vol
                        }
                        idToKey[vol.id.lowercase()] = normPath
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (merged.isEmpty()) {
            val (total, avail) = queryStatFsLocal("/storage/emulated/0")
            merged["/storage/emulated/0"] = StorageVolumeParcel(
                id = "primary",
                label = "内部存储",
                path = "/storage/emulated/0",
                totalBytes = total,
                availableBytes = avail,
                isPrimary = true,
                isRemovable = false
            )
        }

        val list = merged.values.toList()
        safManager.registerKnownVolumes(list)
        list
    }

    private fun queryDirectStatFsCapacity(candidates: List<String>): Pair<Long, Long>? {
        for (cand in candidates) {
            if (cand.isBlank()) continue
            val (total, avail) = queryStatFsLocal(cand)
            if (total > 0L && avail in 0L..total) return total to avail
        }
        return null
    }

    private fun isDistinctReadableMount(path: String): Boolean {
        return try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory || dir.listFiles() == null) return false
            val parentPath = dir.parent ?: "/"
            Os.stat(dir.absolutePath).st_dev != Os.stat(parentPath).st_dev
        } catch (_: Exception) {
            false
        }
    }

    private fun pickLocallyReadableRoot(rawPath: String, volId: String): String? {
        val candidates = linkedSetOf(
            "/storage/$volId",
            "/mnt/pass_through/0/$volId",
            "/mnt/user/0/$volId",
            rawPath
        )
        return candidates.firstOrNull { cand -> isDistinctReadableMount(cand) }
    }

    private fun queryStatFsMulti(path: String, volId: String, isPrimary: Boolean): Pair<Long, Long> {
        if (isPrimary) {
            val (total, avail) = queryStatFsLocal(path)
            return if (total > 0L && avail in 0L..total) total to avail else 0L to 0L
        }
        val candidates = linkedSetOf(
            path,
            "/storage/$volId",
            "/mnt/pass_through/0/$volId",
            "/mnt/user/0/$volId",
            "/mnt/media_rw/$volId"
        )
        for (cand in candidates) {
            if (!isDistinctReadableMount(cand)) continue
            val (total, avail) = queryStatFsLocal(cand)
            if (total > 0L && avail in 0L..total) return total to avail
        }
        return 0L to 0L
    }

    private fun queryStatFsLocal(path: String): Pair<Long, Long> {
        return try {
            val stat = StatFs(path)
            stat.totalBytes to stat.availableBytes
        } catch (_: Exception) {
            try {
                val f = File(path)
                f.totalSpace to f.usableSpace
            } catch (_: Exception) {
                0L to 0L
            }
        }
    }

    suspend fun listDirectory(path: String): Result<List<FileItemParcel>> = withContext(Dispatchers.IO) {
        listDirectorySync(path)
    }

    /** 内置终端：在 Shizuku 特权进程中执行 shell 命令 */
    data class ShellCommandResult(val exitCode: Int, val output: String)

    suspend fun execShellCommand(command: String, workingDir: String): Result<ShellCommandResult> =
        withContext(Dispatchers.IO) {
            val service = activeService()
                ?: return@withContext Result.failure(IllegalStateException("Shizuku 服务未连接，无法使用终端"))
            try {
                val raw = service.execShellCommand(command, workingDir)
                val nl = raw.indexOf('\n')
                val head = if (nl >= 0) raw.substring(0, nl) else raw
                val exitCode = head.removePrefix("EXIT:").trim().toIntOrNull() ?: 0
                val output = if (nl >= 0) raw.substring(nl + 1) else ""
                Result.success(ShellCommandResult(exitCode, output))
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "执行命令失败"))
            }
        }

    private fun tryLocalList(path: String): List<FileItemParcel>? {
        return try {
            val dir = resolveLocalReadableDirectory(path) ?: return null
            val children = dir.listFiles() ?: return null
            // Scoped Storage 下未获授权的外置卷/受限目录在 FUSE 上会返回空数组而非 null，
            // 不能把这个「假空」当作空目录结果，否则刷新时会偶发显示空文件夹；
            // 返回 null 交给上层 SAF 授权读取或给出明确错误提示。
            if (children.isEmpty() && isScopedStorageRestricted(path) && !isExternalStorageManagerGranted()) {
                return null
            }
            val basePath = path.trimEnd('/')
            children.map { child ->
                val isDir = child.isDirectory
                FileItemParcel(
                    name = child.name,
                    path = "$basePath/${child.name}",
                    isDirectory = isDir,
                    size = if (isDir) 0L else child.length(),
                    lastModified = child.lastModified(),
                    isHidden = child.name.startsWith("."),
                    createdDate = FileMetadata.createdDateMillis(child),
                    author = FileMetadata.ownerOf(child)
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /** 是否属于 Scoped Storage 限制目录（外置卷路径或主存储 Android/data、Android/obb） */
    private fun isScopedStorageRestricted(path: String): Boolean {
        val norm = path.trimEnd('/')
        if (isExternalVolumePath(norm)) return true
        val rel = norm.removePrefix("/storage/emulated/0")
        if (rel == norm) return false
        return rel == "/Android/data" || rel.startsWith("/Android/data/") ||
            rel == "/Android/obb" || rel.startsWith("/Android/obb/")
    }

    private fun isExternalStorageManagerGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    private fun alternativeLocalPaths(path: String): List<String> {
        val norm = path.trimEnd('/')
        val prefixes = listOf("/mnt/media_rw/", "/storage/", "/mnt/pass_through/0/", "/mnt/user/0/")
        val matched = prefixes.firstOrNull { norm.startsWith(it) } ?: return emptyList()
        val rest = norm.removePrefix(matched)
        val slash = rest.indexOf('/')
        val volId = if (slash >= 0) rest.substring(0, slash) else rest
        if (volId.isEmpty() || volId == "emulated" || volId == "self") return emptyList()
        val suffix = if (slash >= 0) rest.substring(slash) else ""
        return listOf(
            "/storage/$volId$suffix",
            "/mnt/pass_through/0/$volId$suffix",
            "/mnt/user/0/$volId$suffix",
            "/mnt/media_rw/$volId$suffix"
        ).filter { it != norm }
    }

    private fun resolveLocalReadableDirectory(path: String): File? {
        val primary = File(path)
        if (primary.exists() && primary.isDirectory && primary.listFiles() != null) return primary
        for (alt in alternativeLocalPaths(path)) {
            val cand = File(alt)
            if (cand.exists() && cand.isDirectory && cand.listFiles() != null) return cand
        }
        return null
    }

    private fun resolveLocalExistingFile(path: String): File? {
        val primary = File(path)
        if (primary.exists() || Files.isSymbolicLink(primary.toPath())) return primary
        for (alt in alternativeLocalPaths(path)) {
            val cand = File(alt)
            if (cand.exists() || Files.isSymbolicLink(cand.toPath())) return cand
        }
        return null
    }

    private fun resolveLocalWritableDir(path: String): File? {
        val primary = File(path)
        if (primary.exists() && primary.isDirectory && primary.canWrite()) return primary
        for (alt in alternativeLocalPaths(path)) {
            val cand = File(alt)
            if (cand.exists() && cand.isDirectory && cand.canWrite()) return cand
        }
        return null
    }

    private fun isExternalVolumePath(path: String): Boolean {
        val norm = path.trimEnd('/')
        return norm.startsWith("/mnt/media_rw/") ||
            norm.startsWith("/mnt/pass_through/0/") ||
            norm.startsWith("/mnt/user/0/") ||
            (norm.startsWith("/storage/") &&
                !norm.startsWith("/storage/emulated") &&
                norm != "/storage/self")
    }

    private fun readDirectoryStream(pfd: ParcelFileDescriptor): Result<List<FileItemParcel>> {
        return try {
            DataInputStream(BufferedInputStream(ParcelFileDescriptor.AutoCloseInputStream(pfd))).use { dis ->
                val count = dis.readInt()
                if (count < 0) {
                    val errMsg = dis.readUTF()
                    return Result.failure(IllegalStateException(errMsg.ifBlank { "读取目录失败" }))
                }
                val list = ArrayList<FileItemParcel>(count)
                for (i in 0 until count) {
                    val name = dis.readUTF()
                    val path = dis.readUTF()
                    val isDir = dis.readBoolean()
                    val size = dis.readLong()
                    val modified = dis.readLong()
                    val isHidden = dis.readBoolean()
                    val created = dis.readLong()
                    val author = dis.readUTF()
                    list.add(
                        FileItemParcel(
                            name = name,
                            path = path,
                            isDirectory = isDir,
                            size = size,
                            lastModified = modified,
                            isHidden = isHidden,
                            createdDate = created,
                            author = author
                        )
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createDirectory(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        createDirectorySync(parentPath, name)
    }

    suspend fun createFile(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val service = activeService()
        if (service != null) {
            try {
                if (service.createFile(parentPath, name)) return@withContext Result.success(Unit)
            } catch (_: Exception) {
            }
        }
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("文件名非法"))
        }
        val localParent = resolveLocalWritableDir(parentPath)
        if (localParent != null) {
            return@withContext try {
                val target = File(localParent, cleanName)
                if (target.exists()) {
                    Result.failure(IllegalStateException("文件已存在"))
                } else if (target.createNewFile()) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("创建文件失败"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (safManager.hasGrantForPath(parentPath)) {
            return@withContext safManager.createFile(parentPath, cleanName)
        }
        val serviceErr = try {
            service?.lastError?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        Result.failure(IllegalStateException(serviceErr ?: "创建文件失败，请授予存储权限、SAF 权限或连接 Shizuku"))
    }

    suspend fun renameFile(path: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        renamePathSync(path, newName)
    }

    suspend fun deleteFiles(paths: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        for (path in paths) {
            val res = deletePathSync(path)
            if (res.isFailure) return@withContext res
        }
        Result.success(Unit)
    }

    suspend fun pasteFiles(
        items: List<FileItemParcel>,
        destDirPath: String,
        mode: ClipboardMode
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val service = activeService()
        val destNeedsSaf = safManager.hasGrantForPath(destDirPath) && resolveLocalWritableDir(destDirPath) == null
        if (service != null && !destNeedsSaf) {
            var allSucceeded = true
            var lastServiceErr: String? = null
            for (item in items) {
                val srcNeedsSaf = safManager.hasGrantForPath(item.path) && resolveLocalExistingFile(item.path) == null
                if (srcNeedsSaf) {
                    allSucceeded = false
                    break
                }
                val ok = try {
                    when (mode) {
                        ClipboardMode.COPY -> service.copyFile(item.path, destDirPath)
                        ClipboardMode.CUT -> service.moveFile(item.path, destDirPath)
                    }
                } catch (_: Exception) {
                    false
                }
                if (!ok) {
                    allSucceeded = false
                    lastServiceErr = try { service.lastError } catch (_: Exception) { null }
                    break
                }
            }
            if (allSucceeded) return@withContext Result.success(Unit)
            // 若是单侧 SAF 或本地权限可兜底，则继续走通用流式/本地复制
            val canCrossFallback = items.any { safManager.hasGrantForPath(it.path) || resolveLocalExistingFile(it.path) != null } ||
                safManager.hasGrantForPath(destDirPath) || resolveLocalWritableDir(destDirPath) != null
            if (!canCrossFallback) {
                return@withContext Result.failure(
                    IllegalStateException(lastServiceErr?.takeIf { it.isNotBlank() } ?: "粘贴操作失败")
                )
            }
        }

        for (item in items) {
            val localRes = if (!safManager.hasGrantForPath(item.path) && !destNeedsSaf) {
                pasteSingleLocal(item.path, destDirPath, mode)
            } else {
                Result.failure(IllegalStateException("need cross backend"))
            }
            if (localRes.isSuccess) continue

            val crossRes = copyOrMoveCrossBackend(item, destDirPath, mode)
            if (crossRes.isFailure) return@withContext crossRes
        }
        Result.success(Unit)
    }

    private fun copyOrMoveCrossBackend(
        item: FileItemParcel,
        destDirPath: String,
        mode: ClipboardMode
    ): Result<Unit> {
        val normSrc = item.path.trimEnd('/')
        val normDest = destDirPath.trimEnd('/')
        if (item.isDirectory && (normDest == normSrc || normDest.startsWith("$normSrc/"))) {
            return Result.failure(IllegalArgumentException("不能将文件夹操作到其自身或子目录中"))
        }
        val copyRes = copyItemRecursiveAcrossBackends(item, destDirPath)
        if (copyRes.isFailure) return copyRes
        if (mode == ClipboardMode.CUT) {
            val delRes = deletePathSync(item.path)
            if (delRes.isFailure) {
                return Result.failure(
                    IllegalStateException("已复制到目标位置，但删除源文件失败: ${delRes.exceptionOrNull()?.message}")
                )
            }
        }
        return Result.success(Unit)
    }

    private fun copyItemRecursiveAcrossBackends(
        item: FileItemParcel,
        destDirPath: String
    ): Result<Unit> {
        if (item.isDirectory) {
            val existingNames = listDirectorySync(destDirPath).getOrNull()?.map { it.name }?.toSet() ?: emptySet()
            var targetDirName = item.name
            var idx = 1
            while (targetDirName in existingNames) {
                targetDirName = "${item.name} ($idx)"
                idx++
            }
            val mkdirRes = createDirectorySync(destDirPath, targetDirName)
            if (mkdirRes.isFailure) return mkdirRes
            val nextDestDir = "${destDirPath.trimEnd('/')}/$targetDirName"
            val children = listDirectorySync(item.path).getOrElse { return Result.failure(it) }
            for (child in children) {
                val childRes = copyItemRecursiveAcrossBackends(child, nextDestDir)
                if (childRes.isFailure) return childRes
            }
            return Result.success(Unit)
        } else {
            val input = openReadStreamSync(item.path).getOrElse { return Result.failure(it) }
            return input.use { stream ->
                writeStreamSync(destDirPath, item.name, stream, overwrite = false).map { }
            }
        }
    }

    /**
     * 若文件位于外部编辑器可直接读写（非 Android/data、Android/obb 或应用私有缓存）的本地/挂载路径，
     * 返回真实 File 以便通过 file:// URI 让 WPS 等应用就地编辑并保存。
     */
    fun resolveInPlaceLocalFile(path: String): File? {
        val localFile = resolveLocalExistingFile(path) ?: return null
        if (!localFile.isFile || !localFile.canRead()) return null
        val canonical = try {
            localFile.canonicalPath
        } catch (_: Exception) {
            localFile.absolutePath
        }
        val lower = canonical.lowercase()
        if (lower.contains("/android/data/") ||
            lower.endsWith("/android/data") ||
            lower.contains("/android/obb/") ||
            lower.endsWith("/android/obb")
        ) {
            return null
        }
        val cacheCanonical = try {
            context.cacheDir.canonicalPath
        } catch (_: Exception) {
            context.cacheDir.absolutePath
        }
        if (canonical.startsWith(cacheCanonical + File.separator)) return null
        val externalRoot = try {
            Environment.getExternalStorageDirectory().canonicalPath
        } catch (_: Exception) {
            "/storage/emulated/0"
        }
        return if (canonical.startsWith(externalRoot + File.separator) || canonical.startsWith("/storage/")) {
            localFile
        } else {
            null
        }
    }

    suspend fun preparePreviewFile(item: FileItemParcel): Result<File> = withContext(Dispatchers.IO) {
        try {
            // 对可直接读取的常规内部共享存储文件（FileProvider <external-path> 已覆盖）零拷贝直接打开
            val localFile = resolveLocalExistingFile(item.path)
            if (localFile != null && localFile.isFile && localFile.canRead()) {
                val externalRoot = try {
                    Environment.getExternalStorageDirectory().canonicalPath
                } catch (_: Exception) {
                    "/storage/emulated/0"
                }
                val canonical = try {
                    localFile.canonicalPath
                } catch (_: Exception) {
                    localFile.absolutePath
                }
                if (canonical.startsWith(externalRoot + File.separator)) {
                    return@withContext Result.success(localFile)
                }
            }

            val previewDir = File(context.cacheDir, "preview").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
            previewDir.listFiles()?.forEach { cached ->
                if (cached.lastModified() < cutoff) {
                    cached.delete()
                }
            }
            val targetFile = File(previewDir, item.name)
            val service = activeService()
            if (service != null) {
                val pfd = try {
                    service.openReadFd(item.path)
                } catch (_: Exception) {
                    null
                }
                if (pfd != null) {
                    ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                    return@withContext Result.success(targetFile)
                }
            }

            if (localFile != null && localFile.canRead()) {
                localFile.inputStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                return@withContext Result.success(targetFile)
            }

            if (safManager.hasGrantForPath(item.path)) {
                val stream = safManager.openReadStream(item.path).getOrElse { return@withContext Result.failure(it) }
                stream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                return@withContext Result.success(targetFile)
            }

            Result.failure(IllegalStateException("无读取权限，请授权访问外置设备 (SAF)、授予所有文件访问权限或连接 Shizuku"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listDirectorySync(path: String): Result<List<FileItemParcel>> {
        val service = activeService()
        var shizukuErr: String? = null
        if (service != null) {
            try {
                val streamFd = service.listFilesStream(path)
                if (streamFd != null) {
                    val streamed = readDirectoryStream(streamFd)
                    if (streamed.isSuccess) return streamed
                    // 管道读取失败（中断/异常）：记录错误并继续走本地/SAF 兜底。
                    // 不再回退 service.listFiles(path)：它对「空目录」与「无权限/不存在」都返回空列表，
                    // 而错误文本经 Binder 线程池可能取不到，会把访问失败误判为成功空目录。
                    shizukuErr = streamed.exceptionOrNull()?.message
                } else {
                    shizukuErr = try {
                        service.lastError.takeIf { it.isNotBlank() }
                    } catch (_: Exception) {
                        null
                    }
                }
            } catch (e: Exception) {
                shizukuErr = e.message
            }
        }

        val local = tryLocalList(path)
        if (local != null) {
            return Result.success(local)
        }

        if (safManager.hasGrantForPath(path)) {
            return safManager.listDirectory(path)
        }

        if (isExternalVolumePath(path)) {
            return Result.failure(
                IllegalStateException(
                    "无法直接读取外置设备（Android 系统限制 Shell/应用直接访问 $path）。请点击下方「授权访问外置设备 (SAF)」或授予所有文件访问权限。"
                )
            )
        }

        return Result.failure(
            IllegalStateException(
                shizukuErr?.takeIf { it.isNotBlank() }
                    ?: "目录无权限访问或不存在（请启动并授权 Shizuku，或授予所有文件访问权限）"
            )
        )
    }

    fun statFileSync(path: String): FileItemParcel? {
        val service = activeService()
        if (service != null) {
            try {
                val stat = service.statFile(path)
                if (stat != null) return stat
            } catch (_: Exception) {
            }
        }
        try {
            val f = resolveLocalExistingFile(path)
            if (f != null) {
                val isDir = f.isDirectory
                return FileItemParcel(
                    name = f.name,
                    path = path.trimEnd('/'),
                    isDirectory = isDir,
                    size = if (isDir) 0L else f.length(),
                    lastModified = f.lastModified(),
                    isHidden = f.name.startsWith("."),
                    createdDate = FileMetadata.createdDateMillis(f),
                    author = FileMetadata.authorOf(f)
                )
            }
        } catch (_: Exception) {
        }
        if (safManager.hasGrantForPath(path)) {
            return safManager.statFile(path)
        }
        return null
    }

    fun openReadStreamSync(path: String): Result<InputStream> {
        val service = activeService()
        if (service != null) {
            try {
                val pfd = service.openReadFd(path)
                if (pfd != null) {
                    return Result.success(ParcelFileDescriptor.AutoCloseInputStream(pfd))
                }
            } catch (_: Exception) {
            }
        }
        try {
            val file = resolveLocalExistingFile(path)
            if (file != null && file.isFile && file.canRead()) {
                return Result.success(FileInputStream(file))
            }
        } catch (_: Exception) {
        }
        if (safManager.hasGrantForPath(path)) {
            return safManager.openReadStream(path)
        }
        return Result.failure(IllegalStateException("无读取权限或文件不存在: $path"))
    }

    fun writeStreamSync(
        destDirPath: String,
        fileName: String,
        input: InputStream,
        overwrite: Boolean = false
    ): Result<FileItemParcel> {
        val cleanName = fileName.trim().replace('/', '_')
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("文件名非法"))
        }
        val targetPath = resolveTargetFilePath(destDirPath, cleanName, overwrite)
        val service = activeService()
        val pfd = if (service != null) {
            try {
                service.openWriteFd(targetPath)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        // 仅在尚未开始消费 input（pfd 为 null）时才回退到本地 FileOutputStream 或 SAF，避免半截损坏文件
        if (pfd != null) {
            return try {
                ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                }
                val resolvedName = targetPath.substringAfterLast('/')
                val item = statFileSync(targetPath) ?: FileItemParcel(
                    name = resolvedName,
                    path = targetPath,
                    isDirectory = false,
                    size = 0L,
                    lastModified = System.currentTimeMillis(),
                    isHidden = resolvedName.startsWith("."),
                    createdDate = System.currentTimeMillis()
                )
                Result.success(item)
            } catch (e: Exception) {
                deletePathSync(targetPath)
                Result.failure(e)
            }
        }

        val localParent = resolveLocalWritableDir(destDirPath)
        if (localParent != null) {
            val resolvedName = targetPath.substringAfterLast('/')
            val destFile = File(localParent, resolvedName)
            return try {
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                }
                Result.success(
                    FileItemParcel(
                        name = destFile.name,
                        path = targetPath,
                        isDirectory = false,
                        size = destFile.length(),
                        lastModified = destFile.lastModified(),
                        isHidden = destFile.name.startsWith("."),
                        createdDate = FileMetadata.createdDateMillis(destFile),
                        author = FileMetadata.authorOf(destFile)
                    )
                )
            } catch (e: Exception) {
                try {
                    destFile.delete()
                } catch (_: Exception) {
                }
                Result.failure(e)
            }
        }

        if (safManager.hasGrantForPath(destDirPath)) {
            return safManager.writeStream(destDirPath, cleanName, input, overwrite)
        }

        return Result.failure(IllegalStateException("无写入权限，请授权访问外置设备 (SAF)、授予所有文件访问权限或连接 Shizuku"))
    }

    fun createDirectorySync(parentPath: String, name: String): Result<Unit> {
        val service = activeService()
        if (service != null) {
            try {
                if (service.createDirectory(parentPath, name)) return Result.success(Unit)
            } catch (_: Exception) {
            }
        }
        val localParent = resolveLocalWritableDir(parentPath)
        if (localParent != null) {
            return try {
                val dir = File(localParent, name.trim())
                if (dir.exists()) Result.failure(IllegalStateException("文件夹已存在"))
                else if (dir.mkdir()) Result.success(Unit)
                else Result.failure(IllegalStateException("创建文件夹失败"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (safManager.hasGrantForPath(parentPath)) {
            return safManager.createDirectory(parentPath, name)
        }
        val serviceErr = try {
            service?.lastError?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return Result.failure(IllegalStateException(serviceErr ?: "创建文件夹失败，请授予存储权限、SAF 权限或连接 Shizuku"))
    }

    fun deletePathSync(path: String): Result<Unit> {
        val service = activeService()
        if (service != null) {
            try {
                if (service.deleteFile(path)) return Result.success(Unit)
            } catch (_: Exception) {
            }
        }
        val localTarget = resolveLocalExistingFile(path)
        if (localTarget != null && localTarget.parentFile?.canWrite() == true) {
            return try {
                if (deleteLocalRecursivelySafe(localTarget)) Result.success(Unit)
                else Result.failure(IllegalStateException("删除失败"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (safManager.hasGrantForPath(path)) {
            return safManager.deleteFile(path)
        }
        val serviceErr = try {
            service?.lastError?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return Result.failure(IllegalStateException(serviceErr ?: "删除失败，请授予存储权限、SAF 权限或连接 Shizuku"))
    }

    fun renamePathSync(path: String, newName: String): Result<Unit> {
        val service = activeService()
        if (service != null) {
            try {
                if (service.renameFile(path, newName)) return Result.success(Unit)
            } catch (_: Exception) {
            }
        }
        val localSrc = resolveLocalExistingFile(path)
        if (localSrc != null && localSrc.parentFile?.canWrite() == true) {
            return try {
                val dest = File(localSrc.parentFile, newName.trim())
                if (localSrc.renameTo(dest)) Result.success(Unit)
                else Result.failure(IllegalStateException("重命名失败"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (safManager.hasGrantForPath(path)) {
            return safManager.renameFile(path, newName)
        }
        val serviceErr = try {
            service?.lastError?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return Result.failure(IllegalStateException(serviceErr ?: "重命名失败，请授予存储权限、SAF 权限或连接 Shizuku"))
    }

    fun movePathToSync(
        srcPath: String,
        destParentDirPath: String,
        destName: String,
        overwrite: Boolean = true
    ): Result<Unit> {
        val service = activeService()
        val useSaf = (safManager.hasGrantForPath(srcPath) && resolveLocalExistingFile(srcPath) == null) ||
            (safManager.hasGrantForPath(destParentDirPath) && resolveLocalWritableDir(destParentDirPath) == null)
        if (service != null && !useSaf) {
            try {
                if (service.movePathTo(srcPath, destParentDirPath, destName, overwrite)) {
                    return Result.success(Unit)
                }
            } catch (_: Exception) {
            }
        }
        val localSrc = resolveLocalExistingFile(srcPath)
        val localDestDir = resolveLocalWritableDir(destParentDirPath)
        if (localSrc != null && localDestDir != null) {
            return try {
                val target = File(localDestDir, destName.trim())
                if (localSrc.canonicalPath == target.canonicalPath) return Result.success(Unit)
                if (target.exists() || Files.isSymbolicLink(target.toPath())) {
                    if (!overwrite) return Result.failure(IllegalStateException("目标已存在"))
                    if (!deleteLocalRecursivelySafe(target)) return Result.failure(IllegalStateException("无法覆盖目标"))
                }
                if (localSrc.renameTo(target)) return Result.success(Unit)
                if (copyLocalRecursive(localSrc, target) && deleteLocalRecursivelySafe(localSrc)) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("移动失败"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (safManager.hasGrantForPath(srcPath) || safManager.hasGrantForPath(destParentDirPath)) {
            val copyRes = copyPathToSync(srcPath, destParentDirPath, destName, overwrite)
            if (copyRes.isFailure) return copyRes
            return deletePathSync(srcPath)
        }
        return Result.failure(IllegalStateException("移动失败，请检查目标目录权限"))
    }

    fun copyPathToSync(
        srcPath: String,
        destParentDirPath: String,
        destName: String,
        overwrite: Boolean = true
    ): Result<Unit> {
        val service = activeService()
        val useSaf = (safManager.hasGrantForPath(srcPath) && resolveLocalExistingFile(srcPath) == null) ||
            (safManager.hasGrantForPath(destParentDirPath) && resolveLocalWritableDir(destParentDirPath) == null)
        if (service != null && !useSaf) {
            try {
                if (service.copyPathTo(srcPath, destParentDirPath, destName, overwrite)) {
                    return Result.success(Unit)
                }
            } catch (_: Exception) {
            }
        }
        val localSrc = resolveLocalExistingFile(srcPath)
        val localDestDir = resolveLocalWritableDir(destParentDirPath)
        if (localSrc != null && localDestDir != null) {
            return try {
                val target = File(localDestDir, destName.trim())
                if (target.exists() || Files.isSymbolicLink(target.toPath())) {
                    if (!overwrite) return Result.failure(IllegalStateException("目标已存在"))
                    if (!deleteLocalRecursivelySafe(target)) return Result.failure(IllegalStateException("无法覆盖目标"))
                }
                if (copyLocalRecursive(localSrc, target)) Result.success(Unit)
                else Result.failure(IllegalStateException("复制失败"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        val srcItem = statFileSync(srcPath) ?: return Result.failure(IllegalStateException("源路径不存在: $srcPath"))
        if (!srcItem.isDirectory) {
            val input = openReadStreamSync(srcPath).getOrElse { return Result.failure(it) }
            return input.use { stream ->
                writeStreamSync(destParentDirPath, destName, stream, overwrite).map { }
            }
        }
        val renamedItem = srcItem.copy(name = destName.trim())
        return copyItemRecursiveAcrossBackends(renamedItem, destParentDirPath)
    }

    private fun activeService(): IFileService? {
        val service = fileService ?: return null
        return if (service.asBinder().pingBinder()) service else null
    }

    private fun pasteSingleLocal(srcPath: String, destDirPath: String, mode: ClipboardMode): Result<Unit> {
        return try {
            val src = resolveLocalExistingFile(srcPath)
            val destDir = resolveLocalWritableDir(destDirPath)
            if (src == null || destDir == null) {
                return Result.failure(IllegalStateException("源文件或目标目录无权限"))
            }
            val srcCanon = src.canonicalPath
            val destCanon = destDir.canonicalPath
            if (src.isDirectory && (destCanon == srcCanon || destCanon.startsWith(srcCanon + File.separator))) {
                return Result.failure(IllegalArgumentException("不能将文件夹操作到其自身或子目录中"))
            }
            var target = File(destDir, src.name)
            if (target.exists()) {
                val dot = if (src.isDirectory) -1 else src.name.lastIndexOf('.')
                val stem = if (dot > 0) src.name.substring(0, dot) else src.name
                val ext = if (dot > 0) src.name.substring(dot) else ""
                var idx = 1
                while (target.exists()) {
                    target = File(destDir, "$stem ($idx)$ext")
                    idx++
                }
            }
            if (mode == ClipboardMode.CUT && src.renameTo(target)) {
                return Result.success(Unit)
            }
            if (!copyLocalRecursive(src, target)) {
                return Result.failure(IllegalStateException("复制失败: ${src.name}"))
            }
            if (mode == ClipboardMode.CUT && !deleteLocalRecursivelySafe(src)) {
                return Result.failure(IllegalStateException("移动后清理源文件失败: ${src.name}"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun deleteLocalRecursivelySafe(file: File): Boolean {
        if (Files.isSymbolicLink(file.toPath())) return file.delete()
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                if (!deleteLocalRecursivelySafe(child)) return false
            }
        }
        return file.delete()
    }

    private fun copyLocalRecursive(src: File, dest: File): Boolean {
        if (Files.isSymbolicLink(src.toPath())) return true
        if (src.isDirectory) {
            if (!dest.exists() && !dest.mkdirs()) return false
            src.listFiles()?.forEach { child ->
                if (!copyLocalRecursive(child, File(dest, child.name))) return false
            }
            return true
        }
        src.inputStream().use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
                output.flush()
            }
        }
        return true
    }

    private fun resolveTargetFilePath(destDirPath: String, fileName: String, overwrite: Boolean): String {
        val baseDir = destDirPath.trimEnd('/')
        if (overwrite) return "$baseDir/$fileName"
        val existingNames = listDirectorySync(destDirPath).getOrNull()?.map { it.name }?.toSet() ?: emptySet()
        if (fileName !in existingNames) return "$baseDir/$fileName"
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        var candidate = "$stem ($index)$ext"
        while (candidate in existingNames) {
            index++
            candidate = "$stem ($index)$ext"
        }
        return "$baseDir/$candidate"
    }
}
