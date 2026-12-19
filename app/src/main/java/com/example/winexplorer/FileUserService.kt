package com.example.winexplorer

import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.StatFs
import android.system.Os
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * 运行在 Shizuku 特权进程（Root UID=0 或 ADB Shell UID=2000）中的文件后端服务。
 * 通过直接调用 POSIX/java.io.File 绕过 Scoped Storage 对 /Android/data、/Android/obb 及外置存储的限制。
 */
class FileUserService : IFileService.Stub() {

    // Binder 线程池会在任意线程执行 AIDL 调用，ThreadLocal 会让客户端的 getLastError() 读到空串，
    // 把「无权限/不存在」误判成空目录；改为跨线程可见的 volatile 字段。
    @Volatile
    private var lastError: String = ""

    private fun clearError() {
        lastError = ""
    }

    private fun setError(message: String) {
        lastError = message
    }

    override fun listStorageVolumes(): List<StorageVolumeParcel> {
        val result = linkedMapOf<String, StorageVolumeParcel>()

        fun addCandidate(id: String, label: String, path: String, isPrimary: Boolean, isRemovable: Boolean) {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory) return
            if (!isPrimary) {
                val distinctMount = try {
                    Os.stat(dir.absolutePath).st_dev != Os.stat(dir.parent ?: "/").st_dev
                } catch (_: Exception) {
                    false
                }
                if (!distinctMount) return
                // 外置卷（如 /mnt/media_rw/<uuid>）Shell 进程通常不能 listFiles，但 StatFs 仍可能有效：
                // 不再要求目录可列，改用容量查询成功来确认挂载点。
                val (probeTotal, probeAvail) = queryStatFs(path)
                if (probeTotal <= 0L || probeAvail !in 0L..probeTotal) return
            }

            val (total, avail) = queryStatFs(path)
            if ((total <= 0L || avail !in 0L..total) && !isPrimary) return
            val key = try {
                dir.canonicalPath
            } catch (_: Exception) {
                path
            }
            if (!result.containsKey(key)) {
                result[key] = StorageVolumeParcel(
                    id = id,
                    label = label,
                    path = path,
                    totalBytes = total,
                    availableBytes = avail,
                    isPrimary = isPrimary,
                    isRemovable = isRemovable
                )
            }
        }

        // 1. 内部共享存储
        addCandidate(
            id = "primary",
            label = "内部存储",
            path = "/storage/emulated/0",
            isPrimary = true,
            isRemovable = false
        )

        // 2. 扫描 /storage 下的 UUID 挂载点（如 /storage/1234-5678）
        File("/storage").listFiles()?.forEach { child ->
            val name = child.name
            if (child.isDirectory && name != "emulated" && name != "self") {
                addCandidate(
                    id = name,
                    label = "外置存储 ($name)",
                    path = child.absolutePath,
                    isPrimary = false,
                    isRemovable = true
                )
            }
        }

        // 3. 扫描 /mnt/media_rw、/mnt/pass_through/0、/mnt/user/0 下的物理卷，优先选取实际可读的挂载路径
        listOf("/mnt/media_rw", "/mnt/pass_through/0", "/mnt/user/0").forEach { scanRoot ->
            File(scanRoot).listFiles()?.forEach { child ->
                val name = child.name
                if (child.isDirectory && name != "emulated" && name != "self") {
                    val candidates = listOf(
                        "/storage/$name",
                        "/mnt/pass_through/0/$name",
                        "/mnt/user/0/$name",
                        "/mnt/media_rw/$name"
                    )
                    val readablePath = candidates.firstOrNull { cand ->
                        val f = File(cand)
                        f.exists() && f.isDirectory && f.listFiles() != null
                    }
                    if (readablePath != null) {
                        addCandidate(
                            id = name,
                            label = "外置存储 ($name)",
                            path = readablePath,
                            isPrimary = false,
                            isRemovable = true
                        )
                    }
                }
            }
        }

        // 4. 解析 /proc/mounts 兜底发现其它外置挂载点（如部分厂商的 /mnt/usb_storage 等）
        try {
            val mountsFile = File("/proc/mounts")
            if (mountsFile.canRead()) {
                mountsFile.readLines().forEach { line ->
                    val parts = line.split(' ')
                    if (parts.size >= 3) {
                        val mountPoint = parts[1]
                        val fsType = parts[2].lowercase()
                        val isExternalPath = (mountPoint.startsWith("/storage/") &&
                            !mountPoint.startsWith("/storage/emulated") &&
                            mountPoint != "/storage/self") ||
                            mountPoint.startsWith("/mnt/media_rw/") ||
                            mountPoint.startsWith("/mnt/usb")
                        val isKnownStorageFs = fsType in setOf("vfat", "exfat", "ntfs", "fuse", "fuseblk", "sdfat", "texfat", "ext4", "f2fs")
                        if (isExternalPath && isKnownStorageFs) {
                            val volName = mountPoint.substringAfterLast('/')
                            // 不依赖目录可读/存在：/mnt/media_rw 等挂载点 Shell 往往无法 listFiles，
                            // 但 StatFs 可返回有效容量时即可作为外置卷（补齐 U 盘容量展示）。
                            val (total, avail) = queryStatFs(mountPoint)
                            if (total > 0L && avail in 0L..total) {
                                val key = try {
                                    File(mountPoint).canonicalPath
                                } catch (_: Exception) {
                                    mountPoint
                                }
                                if (!result.containsKey(key)) {
                                    result[key] = StorageVolumeParcel(
                                        id = volName,
                                        label = "外置设备 ($volName)",
                                        path = mountPoint,
                                        totalBytes = total,
                                        availableBytes = avail,
                                        isPrimary = false,
                                        isRemovable = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        return result.values.toList()
    }

    override fun listFiles(path: String?): List<FileItemParcel> {
        clearError()
        if (path.isNullOrBlank()) {
            setError("路径不能为空")
            return emptyList()
        }
        return try {
            val dir = resolveReadableDirectory(path)
            if (!dir.exists()) {
                setError("目录不存在: $path")
                return emptyList()
            }
            if (!dir.isDirectory) {
                setError("目标不是目录: $path")
                return emptyList()
            }
            val children = dir.listFiles()
            if (children == null) {
                setError("无法读取目录权限或内容: $path")
                return emptyList()
            }
            children.map { it.toFileItemParcel() }
        } catch (e: Exception) {
            setError(e.message ?: "读取目录失败")
            emptyList()
        }
    }

    override fun listFilesStream(path: String?): ParcelFileDescriptor? {
        clearError()
        if (path.isNullOrBlank()) {
            setError("路径不能为空")
            return null
        }
        val dir = resolveReadableDirectory(path)
        if (!dir.exists() || !dir.isDirectory) {
            setError("目录无效或不存在: $path")
            return null
        }

        val pipe = ParcelFileDescriptor.createPipe()
        val readEnd = pipe[0]
        val writeEnd = pipe[1]

        thread(name = "WinExplorer-ListStream", isDaemon = true) {
            try {
                DataOutputStream(BufferedOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(writeEnd))).use { dos ->
                    val children = dir.listFiles()
                    if (children == null) {
                        val err = "无法列出目录内容（权限不足）: $path"
                        dos.writeInt(-1)
                        dos.writeUTF(err)
                        return@use
                    }
                    dos.writeInt(children.size)
                    for (file in children) {
                        val isDir = file.isDirectory
                        val size = if (isDir) 0L else file.length()
                        val modified = file.lastModified()
                        val name = file.name
                        dos.writeUTF(name)
                        dos.writeUTF(file.absolutePath)
                        dos.writeBoolean(isDir)
                        dos.writeLong(size)
                        dos.writeLong(modified)
                        dos.writeBoolean(name.startsWith("."))
                        dos.writeLong(FileMetadata.createdDateMillis(file))
                        // 列表阶段只做快速的 uid 所有者映射；Office 创建者由 UI 侧异步补全
                        dos.writeUTF(FileMetadata.ownerOf(file))
                    }
                    dos.flush()
                }
            } catch (_: Exception) {
                try {
                    writeEnd.close()
                } catch (_: Exception) {
                }
            }
        }
        return readEnd
    }

    override fun statFile(path: String?): FileItemParcel? {
        clearError()
        if (path.isNullOrBlank()) return null
        return try {
            val target = resolveExistingPath(path)
            if (!target.exists() && !Files.isSymbolicLink(target.toPath())) {
                return null
            }
            target.toFileItemParcel()
        } catch (e: Exception) {
            setError(e.message ?: "获取文件信息失败")
            null
        }
    }

    override fun renameFile(path: String?, newName: String?): Boolean {
        clearError()
        if (path.isNullOrBlank() || newName.isNullOrBlank()) {
            setError("路径或新名称不能为空")
            return false
        }
        val cleanName = newName.trim()
        if (cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            setError("文件名包含非法字符")
            return false
        }
        return try {
            val src = resolveExistingWritablePath(path)
            if (!src.exists()) {
                setError("源文件不存在")
                return false
            }
            val parent = src.parentFile ?: run {
                setError("无法解析父目录")
                return false
            }
            val target = File(parent, cleanName)
            if (target.exists()) {
                setError("目标名称 \"$cleanName\" 已存在")
                return false
            }
            val ok = src.renameTo(target)
            if (!ok) {
                setError("重命名失败，请检查目标目录权限")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "重命名异常")
            false
        }
    }

    override fun deleteFile(path: String?): Boolean {
        clearError()
        if (path.isNullOrBlank()) {
            setError("路径不能为空")
            return false
        }
        return try {
            val target = resolveExistingWritablePath(path)
            if (!target.exists() && !Files.isSymbolicLink(target.toPath())) {
                setError("目标不存在: $path")
                return false
            }
            val ok = deleteRecursivelySafe(target)
            if (!ok) {
                setError("删除失败: ${target.name}")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "删除异常")
            false
        }
    }

    override fun copyFile(srcPath: String?, destDirPath: String?): Boolean {
        clearError()
        if (srcPath.isNullOrBlank() || destDirPath.isNullOrBlank()) {
            setError("源路径或目标目录不能为空")
            return false
        }
        return try {
            val src = resolveExistingPath(srcPath)
            val destDir = resolveWritableDirectory(destDirPath)
            if (!src.exists()) {
                setError("源文件不存在: $srcPath")
                return false
            }
            if (!destDir.exists() || !destDir.isDirectory) {
                setError("目标路径不是有效目录: $destDirPath")
                return false
            }
            if (src.isDirectory && isSameOrSubPath(src, destDir)) {
                setError("不能将文件夹复制到其自身或子目录中")
                return false
            }
            val target = resolveConflictTarget(destDir, src.name, src.isDirectory)
            val ok = copyRecursive(src, target)
            if (!ok && lastError.isEmpty()) {
                setError("复制失败: ${src.name}")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "复制异常")
            false
        }
    }

    override fun moveFile(srcPath: String?, destDirPath: String?): Boolean {
        clearError()
        if (srcPath.isNullOrBlank() || destDirPath.isNullOrBlank()) {
            setError("源路径或目标目录不能为空")
            return false
        }
        return try {
            val src = resolveExistingWritablePath(srcPath)
            val destDir = resolveWritableDirectory(destDirPath)
            if (!src.exists()) {
                setError("源文件不存在: $srcPath")
                return false
            }
            if (!destDir.exists() || !destDir.isDirectory) {
                setError("目标路径不是有效目录: $destDirPath")
                return false
            }
            if (src.parentFile?.canonicalPath == destDir.canonicalPath) {
                return true
            }
            if (src.isDirectory && isSameOrSubPath(src, destDir)) {
                setError("不能将文件夹移动到其自身或子目录中")
                return false
            }
            val target = resolveConflictTarget(destDir, src.name, src.isDirectory)
            if (src.renameTo(target)) {
                return true
            }
            if (copyRecursive(src, target)) {
                if (!deleteRecursivelySafe(src)) {
                    setError("已复制到目标位置，但清理源文件失败")
                    return false
                }
                return true
            }
            if (lastError.isEmpty()) {
                setError("移动失败: ${src.name}")
            }
            false
        } catch (e: Exception) {
            setError(e.message ?: "移动异常")
            false
        }
    }

    override fun movePathTo(
        srcPath: String?,
        destParentDirPath: String?,
        destName: String?,
        overwrite: Boolean
    ): Boolean {
        clearError()
        if (srcPath.isNullOrBlank() || destParentDirPath.isNullOrBlank() || destName.isNullOrBlank()) {
            setError("移动参数不能为空")
            return false
        }
        val cleanName = destName.trim()
        if (cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            setError("目标名称包含非法字符")
            return false
        }
        return try {
            val src = resolveExistingWritablePath(srcPath)
            val destDir = resolveWritableDirectory(destParentDirPath)
            if (!src.exists()) {
                setError("源路径不存在: $srcPath")
                return false
            }
            if (!destDir.exists() || !destDir.isDirectory) {
                setError("目标父目录无效: $destParentDirPath")
                return false
            }
            if (src.isDirectory && isSameOrSubPath(src, destDir)) {
                setError("不能将文件夹移动到其自身或子目录中")
                return false
            }
            val target = File(destDir, cleanName)
            if (src.canonicalPath == target.canonicalPath) {
                return true
            }
            if (target.exists() || Files.isSymbolicLink(target.toPath())) {
                if (!overwrite) {
                    setError("目标已存在: $cleanName")
                    return false
                }
                if (!deleteRecursivelySafe(target)) {
                    setError("无法覆盖已存在的目标: $cleanName")
                    return false
                }
            }
            if (src.renameTo(target)) {
                return true
            }
            if (copyRecursive(src, target)) {
                if (!deleteRecursivelySafe(src)) {
                    setError("已移动到目标位置，但清理源文件失败")
                    return false
                }
                return true
            }
            if (lastError.isEmpty()) {
                setError("移动失败: ${src.name}")
            }
            false
        } catch (e: Exception) {
            setError(e.message ?: "移动异常")
            false
        }
    }

    override fun copyPathTo(
        srcPath: String?,
        destParentDirPath: String?,
        destName: String?,
        overwrite: Boolean
    ): Boolean {
        clearError()
        if (srcPath.isNullOrBlank() || destParentDirPath.isNullOrBlank() || destName.isNullOrBlank()) {
            setError("复制参数不能为空")
            return false
        }
        val cleanName = destName.trim()
        if (cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            setError("目标名称包含非法字符")
            return false
        }
        return try {
            val src = resolveExistingPath(srcPath)
            val destDir = resolveWritableDirectory(destParentDirPath)
            if (!src.exists()) {
                setError("源路径不存在: $srcPath")
                return false
            }
            if (!destDir.exists() || !destDir.isDirectory) {
                setError("目标父目录无效: $destParentDirPath")
                return false
            }
            if (src.isDirectory && isSameOrSubPath(src, destDir)) {
                setError("不能将文件夹复制到其自身或子目录中")
                return false
            }
            val target = File(destDir, cleanName)
            if (src.canonicalPath == target.canonicalPath) {
                setError("源路径与目标路径相同")
                return false
            }
            if (target.exists() || Files.isSymbolicLink(target.toPath())) {
                if (!overwrite) {
                    setError("目标已存在: $cleanName")
                    return false
                }
                if (!deleteRecursivelySafe(target)) {
                    setError("无法覆盖已存在的目标: $cleanName")
                    return false
                }
            }
            val ok = copyRecursive(src, target)
            if (!ok && lastError.isEmpty()) {
                setError("复制失败: ${src.name}")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "复制异常")
            false
        }
    }

    override fun createDirectory(parentPath: String?, name: String?): Boolean {
        clearError()
        if (parentPath.isNullOrBlank() || name.isNullOrBlank()) {
            setError("父目录或文件夹名称不能为空")
            return false
        }
        val cleanName = name.trim()
        if (cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            setError("文件夹名称包含非法字符")
            return false
        }
        return try {
            val parent = resolveWritableDirectory(parentPath)
            if (!parent.exists() || !parent.isDirectory) {
                setError("父目录不存在: $parentPath")
                return false
            }
            val newDir = File(parent, cleanName)
            if (newDir.exists()) {
                setError("文件夹 \"$cleanName\" 已存在")
                return false
            }
            val ok = newDir.mkdir()
            if (!ok) {
                setError("创建文件夹失败，请检查目录权限")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "创建文件夹异常")
            false
        }
    }

    override fun createFile(parentPath: String?, name: String?): Boolean {
        clearError()
        if (parentPath.isNullOrBlank() || name.isNullOrBlank()) {
            setError("父目录或文件名不能为空")
            return false
        }
        val cleanName = name.trim()
        if (cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            setError("文件名包含非法字符")
            return false
        }
        return try {
            val parent = resolveWritableDirectory(parentPath)
            if (!parent.exists() || !parent.isDirectory) {
                setError("父目录不存在: $parentPath")
                return false
            }
            val newFile = File(parent, cleanName)
            if (newFile.exists()) {
                setError("文件 \"$cleanName\" 已存在")
                return false
            }
            val ok = newFile.createNewFile()
            if (!ok) {
                setError("创建文件失败，请检查目录权限")
            }
            ok
        } catch (e: Exception) {
            setError(e.message ?: "创建文件异常")
            false
        }
    }

    override fun openReadFd(path: String?): ParcelFileDescriptor? {
        clearError()
        if (path.isNullOrBlank()) {
            setError("路径不能为空")
            return null
        }
        return try {
            val file = resolveReadableFile(path)
            if (!file.exists() || !file.isFile) {
                setError("文件不存在或不是普通文件")
                return null
            }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: Exception) {
            setError(e.message ?: "打开文件描述符失败")
            null
        }
    }

    override fun openWriteFd(path: String?): ParcelFileDescriptor? {
        clearError()
        if (path.isNullOrBlank()) {
            setError("路径不能为空")
            return null
        }
        return try {
            val file = resolveWritableFile(path)
            val parent = file.parentFile
            if (parent == null || !parent.exists() || !parent.isDirectory) {
                setError("父目录不存在: ${parent?.absolutePath}")
                return null
            }
            ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_WRITE_ONLY or
                    ParcelFileDescriptor.MODE_TRUNCATE
            )
        } catch (e: Exception) {
            setError(e.message ?: "打开写入文件描述符失败")
            null
        }
    }

    override fun getLastError(): String = lastError

    /**
     * 内置终端后端：以 Shizuku 进程身份（Shell 2000 / Root）在工作目录下执行 sh -c 命令。
     * - 合并 stdout/stderr，最多保留 256 KB 输出，避免大输出撑爆 Binder 事务；
     * - 超时 15 秒强制结束进程并返回退出码 124；
     * - 返回协议："EXIT:<code>\n<输出文本>"。
     */
    override fun execShellCommand(command: String?, workingDir: String?): String {
        val cmd = command?.trim().orEmpty()
        if (cmd.isEmpty()) return "EXIT:0\n"
        val cwd = workingDir?.trim().orEmpty()
        if (cwd.isNotEmpty()) {
            val dir = File(cwd)
            if (!dir.exists() || !dir.isDirectory) {
                return "EXIT:1\n目录不存在或不可访问: $cwd\n"
            }
        }
        val maxChars = 256 * 1024
        val process = try {
            ProcessBuilder("sh", "-c", cmd).apply {
                if (cwd.isNotEmpty()) directory(File(cwd))
                redirectErrorStream(true)
            }.start()
        } catch (e: Exception) {
            return "EXIT:-1\n无法启动命令: ${e.message ?: "未知错误"}\n"
        }
        try {
            runCatching { process.outputStream.close() }
            val output = StringBuilder()
            var truncated = false
            val reader = Thread {
                try {
                    process.inputStream.bufferedReader().use { br ->
                        val buf = CharArray(4096)
                        while (true) {
                            val n = br.read(buf)
                            if (n < 0) break
                            synchronized(output) {
                                if (output.length < maxChars) {
                                    val take = minOf(n, maxChars - output.length)
                                    output.append(buf, 0, take)
                                    if (take < n) truncated = true
                                } else {
                                    truncated = true
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            reader.isDaemon = true
            reader.start()
            val finished = try {
                process.waitFor(15, TimeUnit.SECONDS)
            } catch (_: Exception) {
                false
            }
            if (!finished) {
                runCatching { process.destroyForcibly() }
                reader.join(300)
                val text = synchronized(output) { output.toString() }
                val sep = if (text.isNotEmpty() && !text.endsWith("\n")) "\n" else ""
                return "EXIT:124\n$text$sep[命令执行超时（15 秒），进程已终止]\n"
            }
            reader.join(500)
            val text = synchronized(output) { output.toString() }
            val suffix = if (truncated) "\n[输出过长，已截断至 256 KB]\n" else ""
            return "EXIT:${process.exitValue()}\n$text$suffix"
        } catch (e: Exception) {
            runCatching { process.destroyForcibly() }
            return "EXIT:-1\n命令执行异常: ${e.message ?: "未知错误"}\n"
        }
    }

    override fun getServerUid(): Int = Process.myUid()

    override fun grantPackageStoragePermissions(packageName: String?): Boolean {
        clearError()
        val pkg = packageName?.trim().orEmpty()
        if (!pkg.matches(Regex("^[a-zA-Z0-9_.]+$"))) {
            setError("包名非法")
            return false
        }
        val uid = Process.myUid()
        if (uid != 0 && uid != 2000) {
            setError("当前进程 UID ($uid) 无权执行自动授权")
            return false
        }
        var manageGranted = runPrivCommand(
            listOf("cmd", "appops", "set", pkg, "MANAGE_EXTERNAL_STORAGE", "allow")
        )
        if (!manageGranted) {
            manageGranted = runPrivCommand(
                listOf("appops", "set", pkg, "MANAGE_EXTERNAL_STORAGE", "allow")
            )
        }
        runPrivCommand(listOf("pm", "grant", pkg, "android.permission.READ_EXTERNAL_STORAGE"))
        runPrivCommand(listOf("pm", "grant", pkg, "android.permission.WRITE_EXTERNAL_STORAGE"))
        runPrivCommand(listOf("pm", "grant", pkg, "android.permission.POST_NOTIFICATIONS"))
        return manageGranted
    }

    private fun runPrivCommand(args: List<String>): Boolean {
        return try {
            val proc = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    override fun unmountStorageVolume(volumeId: String?): Boolean {
        clearError()
        val id = volumeId?.trim().orEmpty()
        if (id.isEmpty() || id.equals("primary", ignoreCase = true)) {
            setError("无效的可弹出存储卷标识")
            return false
        }
        val listed = runPrivCommandOutput(listOf("sm", "list-volumes", "all")).getOrElse { err ->
            setError("无法读取系统存储卷状态: ${err.message ?: "sm 命令不可用"}")
            return false
        }
        val target = resolveSmVolumeId(id, listed)
        if (target == null) {
            setError("系统存储服务未找到该外置存储卷（$id），可能已弹出或设备不支持")
            return false
        }
        val (smId, state) = target
        if (state.equals("unmounted", ignoreCase = true) || state.equals("ejected", ignoreCase = true)) {
            return true
        }
        val unmount = runPrivCommandOutput(listOf("sm", "unmount", smId))
        return if (unmount.isSuccess) {
            true
        } else {
            val err = unmount.exceptionOrNull()
            setError(err?.message?.takeIf { it.isNotBlank() } ?: "弹出存储卷失败")
            false
        }
    }

    /**
     * 解析 `sm list-volumes all` 输出，按卷 ID / UUID 定位可卸载的系统卷标识。
     * 示例：
     *   private:179,ABCD-1234 unmounted null
     *   public:179,ABCD-1234 mounted ABCD-1234
     *   emulated;0 mounted null
     */
    private fun resolveSmVolumeId(volumeId: String, listVolumesOutput: String): Pair<String, String>? {
        var fallback: Pair<String, String>? = null
        for (rawLine in listVolumesOutput.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val tokens = line.split(Regex("\\s+"))
            if (tokens.size < 2) continue
            val smId = tokens[0]
            val state = tokens[1]
            if (smId.startsWith("emulated", ignoreCase = true)) continue
            val matched = tokens.any { it.equals(volumeId, ignoreCase = true) } ||
                smId.equals(volumeId, ignoreCase = true) ||
                smId.endsWith(",$volumeId", ignoreCase = true) ||
                smId.endsWith(";$volumeId", ignoreCase = true)
            if (!matched) continue
            if (state.equals("mounted", ignoreCase = true) || state.equals("mounted_ro", ignoreCase = true)) {
                return smId to state
            }
            if (fallback == null) fallback = smId to state
        }
        return fallback
    }

    private fun runPrivCommandOutput(args: List<String>, timeoutSeconds: Long = 5L): Result<String> {
        return try {
            val proc = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
            val output = StringBuilder()
            val reader = thread(name = "WinExplorer-PrivCmd", isDaemon = true) {
                try {
                    proc.inputStream.bufferedReader().use { br ->
                        output.append(br.readText())
                    }
                } catch (_: Exception) {
                }
            }
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                reader.join(500)
                Result.failure(IllegalStateException("命令执行超时: ${args.joinToString(" ")}"))
            } else {
                reader.join(1000)
                val text = output.toString().trim()
                if (proc.exitValue() == 0) {
                    Result.success(text)
                } else {
                    Result.failure(IllegalStateException(text.ifBlank { "命令执行失败 (exit=${proc.exitValue()})" }))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun destroy() {
        exitProcess(0)
    }

    private fun alternativeStoragePaths(path: String): List<String> {
        val norm = path.trimEnd('/')
        val prefixes = listOf("/storage/", "/mnt/media_rw/", "/mnt/pass_through/0/", "/mnt/user/0/")
        val matchedPrefix = prefixes.firstOrNull { norm.startsWith(it) } ?: return emptyList()
        val rest = norm.removePrefix(matchedPrefix)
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

    private fun resolveExistingPath(path: String): File {
        val primary = File(path)
        if (primary.exists() || Files.isSymbolicLink(primary.toPath())) {
            return primary
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() || Files.isSymbolicLink(candidate.toPath())) {
                return candidate
            }
        }
        return primary
    }

    private fun resolveExistingWritablePath(path: String): File {
        val primary = File(path)
        val primaryParent = primary.parentFile
        if ((primary.exists() || Files.isSymbolicLink(primary.toPath())) &&
            primaryParent != null && primaryParent.canWrite()
        ) {
            return primary
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            val parent = candidate.parentFile
            if ((candidate.exists() || Files.isSymbolicLink(candidate.toPath())) &&
                parent != null && parent.canWrite()
            ) {
                return candidate
            }
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() || Files.isSymbolicLink(candidate.toPath())) {
                return candidate
            }
        }
        return primary
    }

    private fun resolveReadableDirectory(path: String): File {
        val primary = File(path)
        // 候选路径中优先选择实际有内容的目录：部分 FUSE 挂载点对受限访问返回空数组而非 null，
        // 直接采用首个可 listFiles 的候选会读到「假空」，导致偶发显示空文件夹。
        var firstEmpty: File? = null
        if (primary.exists() && primary.isDirectory) {
            val children = primary.listFiles()
            if (children != null) {
                if (children.isNotEmpty()) return primary
                firstEmpty = primary
            }
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() && candidate.isDirectory) {
                val children = candidate.listFiles() ?: continue
                if (children.isNotEmpty()) return candidate
                if (firstEmpty == null) firstEmpty = candidate
            }
        }
        return firstEmpty ?: primary
    }

    private fun resolveWritableDirectory(path: String): File {
        val primary = File(path)
        if (primary.exists() && primary.isDirectory && primary.canWrite()) {
            return primary
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() && candidate.isDirectory && candidate.canWrite()) {
                return candidate
            }
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() && candidate.isDirectory) {
                return candidate
            }
        }
        return primary
    }

    private fun resolveReadableFile(path: String): File {
        val primary = File(path)
        if (primary.exists() && primary.isFile && primary.canRead()) {
            return primary
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                return candidate
            }
        }
        return primary
    }

    private fun resolveWritableFile(path: String): File {
        val primary = File(path)
        val primaryParent = primary.parentFile
        if (primaryParent != null && primaryParent.exists() && primaryParent.canWrite()) {
            return primary
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            val parent = candidate.parentFile
            if (parent != null && parent.exists() && parent.canWrite()) {
                return candidate
            }
        }
        for (alt in alternativeStoragePaths(path)) {
            val candidate = File(alt)
            val parent = candidate.parentFile
            if (parent != null && parent.exists()) {
                return candidate
            }
        }
        return primary
    }

    private fun queryStatFs(path: String): Pair<Long, Long> {
        return try {
            val stat = StatFs(path)
            stat.totalBytes to stat.availableBytes
        } catch (_: Exception) {
            val f = File(path)
            f.totalSpace to f.usableSpace
        }
    }

    private fun File.toFileItemParcel(): FileItemParcel {
        val dir = isDirectory
        return FileItemParcel(
            name = name,
            path = absolutePath,
            isDirectory = dir,
            size = if (dir) 0L else length(),
            lastModified = lastModified(),
            isHidden = name.startsWith("."),
            createdDate = FileMetadata.createdDateMillis(this),
            author = FileMetadata.authorOf(this)
        )
    }

    private fun deleteRecursivelySafe(file: File): Boolean {
        val path = file.toPath()
        if (Files.isSymbolicLink(path)) {
            return file.delete()
        }
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children != null) {
                for (child in children) {
                    if (!deleteRecursivelySafe(child)) {
                        return false
                    }
                }
            }
        }
        return file.delete()
    }

    private fun copyRecursive(src: File, dest: File): Boolean {
        // 跳过符号链接，避免循环软链导致无限递归栈溢出或撑爆存储
        if (Files.isSymbolicLink(src.toPath())) {
            return true
        }
        if (src.isDirectory) {
            if (!dest.exists() && !dest.mkdirs()) {
                setError("无法创建目标目录: ${dest.name}")
                return false
            }
            val children = src.listFiles() ?: return true
            for (child in children) {
                if (!copyRecursive(child, File(dest, child.name))) {
                    return false
                }
            }
            return true
        } else {
            val buffer = ByteArray(64 * 1024)
            FileInputStream(src).use { input ->
                FileOutputStream(dest).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            return true
        }
    }

    private fun isSameOrSubPath(parent: File, candidate: File): Boolean {
        val parentPath = parent.canonicalPath
        val candidatePath = candidate.canonicalPath
        return candidatePath == parentPath || candidatePath.startsWith(parentPath + File.separator)
    }

    private fun resolveConflictTarget(destDir: File, originalName: String, isDir: Boolean): File {
        var candidate = File(destDir, originalName)
        if (!candidate.exists()) return candidate

        val dotIndex = if (isDir) -1 else originalName.lastIndexOf('.')
        val base = if (dotIndex > 0) originalName.substring(0, dotIndex) else originalName
        val ext = if (dotIndex > 0) originalName.substring(dotIndex) else ""

        var index = 1
        while (candidate.exists()) {
            candidate = File(destDir, "$base ($index)$ext")
            index++
        }
        return candidate
    }
}
