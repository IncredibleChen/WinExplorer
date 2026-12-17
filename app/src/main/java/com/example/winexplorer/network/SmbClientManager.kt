package com.example.winexplorer.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.SmbConnectionConfig
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.EnumSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.withLock

/**
 * 基于 SMBJ 的 Windows SMB2/SMB3 网络共享客户端管理器：
 * - 使用 Android Keystore (AES-256-GCM) 加密持久化 SMB 密码，不落盘明文凭据
 * - 内置按共享会话复用的 DiskShare 连接池，显著加速目录浏览与跨端递归复制
 */
class SmbClientManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "winexplorer_smb_connections"
        private const val KEY_CONNECTIONS = "connections_json"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "winexplorer_smb_aes_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val POOL_IDLE_TTL_MS = 90_000L
    }

    private data class PooledShare(
        val key: String,
        val configId: String,
        val lock: ReentrantLock,
        val client: SMBClient,
        val connection: Connection,
        val session: Session,
        val diskShare: DiskShare,
        @Volatile var lastUsedMs: Long
    ) {
        fun isAlive(nowMs: Long): Boolean {
            return (nowMs - lastUsedMs) < POOL_IDLE_TTL_MS &&
                connection.isConnected &&
                diskShare.isConnected
        }

        fun closeQuietly() {
            try {
                diskShare.close()
            } catch (_: Exception) {
            }
            try {
                session.close()
            } catch (_: Exception) {
            }
            try {
                connection.close()
            } catch (_: Exception) {
            }
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val smbConfig: SmbConfig by lazy {
        SmbConfig.builder()
            .withTimeout(10, TimeUnit.SECONDS)
            .withSoTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val sharePool = ConcurrentHashMap<String, PooledShare>()

    fun getConnections(): List<SmbConnectionConfig> {
        val raw = prefs.getString(KEY_CONNECTIONS, null) ?: return emptyList()
        var needsMigration = false
        val list = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val encPass = obj.optString("passwordEnc", "")
                    val plainLegacy = obj.optString("password", "")
                    val password = when {
                        encPass.isNotEmpty() -> decryptPassword(encPass)
                        plainLegacy.isNotEmpty() -> {
                            needsMigration = true
                            plainLegacy
                        }
                        else -> ""
                    }
                    add(
                        SmbConnectionConfig(
                            id = obj.getString("id"),
                            displayName = obj.optString("displayName", obj.getString("host")),
                            host = obj.getString("host"),
                            port = obj.optInt("port", 445),
                            shareName = obj.getString("shareName"),
                            username = obj.optString("username", ""),
                            password = password,
                            domain = obj.optString("domain", ""),
                            isGuest = obj.optBoolean("isGuest", false),
                            driveLetter = obj.optString("driveLetter", "Z:")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
        if (needsMigration && list.isNotEmpty()) {
            persistConnections(list)
        }
        return list
    }

    fun saveConnection(config: SmbConnectionConfig): List<SmbConnectionConfig> {
        evictPoolById(config.id)
        val current = getConnections().toMutableList()
        val idx = current.indexOfFirst { it.id == config.id }
        if (idx >= 0) {
            current[idx] = config
        } else {
            current.add(config)
        }
        persistConnections(current)
        return current
    }

    fun removeConnection(id: String): List<SmbConnectionConfig> {
        evictPoolById(id)
        val next = getConnections().filterNot { it.id == id }
        persistConnections(next)
        return next
    }

    private fun persistConnections(list: List<SmbConnectionConfig>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("displayName", c.displayName)
                    put("host", c.host)
                    put("port", c.port)
                    put("shareName", c.shareName)
                    put("username", c.username)
                    put("passwordEnc", encryptPassword(c.password))
                    put("domain", c.domain)
                    put("isGuest", c.isGuest)
                    put("driveLetter", c.driveLetter)
                }
            )
        }
        prefs.edit { putString(KEY_CONNECTIONS, arr.toString()) }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptPassword(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val encrypted = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$ivB64:$dataB64"
        } catch (_: Exception) {
            ""
        }
    }

    private fun decryptPassword(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val parts = encoded.split(':')
        if (parts.size != 2) return ""
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * 解析 smb://<connId>/<shareName>/sub/path -> Triple(SmbConnectionConfig, shareName, relativeSmbPath)
     */
    fun parseSmbPath(smbPath: String): Triple<SmbConnectionConfig, String, String>? {
        if (!smbPath.startsWith(ExplorerUiState.SMB_PREFIX)) return null
        val trimmed = smbPath.removePrefix(ExplorerUiState.SMB_PREFIX).trim('/')
        val parts = trimmed.split('/')
        if (parts.isEmpty()) return null
        val connId = parts[0]
        val conn = getConnections().firstOrNull { it.id == connId } ?: return null
        val shareName = if (parts.size >= 2 && parts[1].isNotBlank()) parts[1] else conn.shareName.trim('/')
        val relative = if (parts.size > 2) parts.drop(2).joinToString("\\") else ""
        return Triple(conn, shareName, relative)
    }

    suspend fun testConnection(config: SmbConnectionConfig): Result<Unit> = withContext(Dispatchers.IO) {
        // 测试连接不走旧缓存池，确保凭据变更能即时校验
        evictPoolById(config.id)
        withDiskShare(config, config.shareName.trim('/'), allowRetry = false) { share ->
            share.list("")
            Unit
        }
    }

    suspend fun listDirectory(smbPath: String): Result<List<FileItemParcel>> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径: $smbPath"))
        val (conn, shareName, relPath) = parsed
        val basePrefix = "${ExplorerUiState.SMB_PREFIX}${conn.id}/$shareName"
        val urlRel = relPath.replace('\\', '/').trim('/')

        withDiskShare(conn, shareName) { share ->
            val entries = share.list(relPath)
            entries.mapNotNull { info ->
                val name = info.fileName ?: return@mapNotNull null
                if (name == "." || name == "..") return@mapNotNull null
                val attrs = info.fileAttributes
                val isDir = (attrs and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                val isHidden = (attrs and FileAttributes.FILE_ATTRIBUTE_HIDDEN.value) != 0L || name.startsWith(".")
                val itemPath = if (urlRel.isEmpty()) "$basePrefix/$name" else "$basePrefix/$urlRel/$name"
                val modifiedMillis = try {
                    info.lastWriteTime.toEpochMillis()
                } catch (_: Exception) {
                    0L
                }
                val createdMillis = try {
                    info.creationTime.toEpochMillis()
                } catch (_: Exception) {
                    0L
                }
                FileItemParcel(
                    name = name,
                    path = itemPath,
                    isDirectory = isDir,
                    size = if (isDir) 0L else info.endOfFile,
                    lastModified = modifiedMillis,
                    isHidden = isHidden,
                    createdDate = createdMillis,
                    author = ""
                )
            }
        }
    }

    suspend fun createDirectory(smbParentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbParentPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径"))
        val cleanName = name.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("文件夹名称非法"))
        }
        val (conn, shareName, relParent) = parsed
        val targetRel = if (relParent.isEmpty()) cleanName else "$relParent\\$cleanName"
        withDiskShare(conn, shareName) { share ->
            if (share.folderExists(targetRel) || share.fileExists(targetRel)) {
                error("目标已存在: $cleanName")
            }
            share.mkdir(targetRel)
        }
    }

    suspend fun createFile(smbParentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbParentPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径"))
        val cleanName = name.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("文件名非法"))
        }
        val (conn, shareName, relParent) = parsed
        val targetRel = if (relParent.isEmpty()) cleanName else "$relParent\\$cleanName"
        withDiskShare(conn, shareName) { share ->
            if (share.fileExists(targetRel) || share.folderExists(targetRel)) {
                error("文件已存在: $cleanName")
            }
            share.openFile(
                targetRel,
                EnumSet.of(AccessMask.GENERIC_WRITE),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_CREATE,
                EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
            ).close()
        }
    }

    suspend fun renameItem(smbPath: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径"))
        val cleanName = newName.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("名称非法"))
        }
        val (conn, shareName, relPath) = parsed
        if (relPath.isEmpty()) return@withContext Result.failure(IllegalArgumentException("不能重命名共享根目录"))
        val parentRel = relPath.substringBeforeLast('\\', "")
        val newRel = if (parentRel.isEmpty() || !relPath.contains('\\')) cleanName else "$parentRel\\$cleanName"
        withDiskShare(conn, shareName) { share ->
            if (share.folderExists(relPath)) {
                share.openDirectory(
                    relPath,
                    EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                ).use { dir ->
                    dir.rename(newRel, false)
                }
            } else {
                share.openFile(
                    relPath,
                    EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                ).use { file ->
                    file.rename(newRel, false)
                }
            }
        }
    }

    suspend fun deleteItem(smbPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径"))
        val (conn, shareName, relPath) = parsed
        if (relPath.isEmpty()) return@withContext Result.failure(IllegalArgumentException("不能删除共享根目录"))
        withDiskShare(conn, shareName) { share ->
            if (share.folderExists(relPath)) {
                share.rmdir(relPath, true)
            } else {
                share.rm(relPath)
            }
        }
    }

    suspend fun downloadToLocalFile(smbPath: String, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        FileOutputStream(destFile).use { fos ->
            downloadToStream(smbPath, fos).map { destFile }
        }
    }

    suspend fun downloadToStream(smbPath: String, output: OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的网络路径"))
        val (conn, shareName, relPath) = parsed
        withDiskShare(conn, shareName) { share ->
            share.openFile(
                relPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            ).use { smbFile ->
                smbFile.inputStream.use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                }
            }
        }
    }

    suspend fun uploadFromStream(
        smbDestDirPath: String,
        fileName: String,
        input: InputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseSmbPath(smbDestDirPath)
            ?: return@withContext Result.failure(IllegalArgumentException("无效的目标网络路径"))
        val (conn, shareName, relDestDir) = parsed
        // 单向 InputStream 被读取后不可重放，因此上传不自动跨断线重连重试
        withDiskShare(conn, shareName, allowRetry = false) { share ->
            val targetName = resolveConflictName(share, relDestDir, fileName)
            val targetRel = if (relDestDir.isEmpty()) targetName else "$relDestDir\\$targetName"
            share.openFile(
                targetRel,
                EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
            ).use { smbFile ->
                smbFile.outputStream.use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                }
            }
        }
    }

    private fun resolveConflictName(share: DiskShare, relDir: String, originalName: String): String {
        val existing = try {
            share.list(relDir).mapNotNull { it.fileName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
        if (originalName !in existing) return originalName
        val dot = originalName.lastIndexOf('.')
        val stem = if (dot > 0) originalName.substring(0, dot) else originalName
        val ext = if (dot > 0) originalName.substring(dot) else ""
        var idx = 1
        var candidate = "$stem ($idx)$ext"
        while (candidate in existing) {
            idx++
            candidate = "$stem ($idx)$ext"
        }
        return candidate
    }

    private fun buildPoolKey(config: SmbConnectionConfig, shareName: String): String {
        return "${config.id}|${config.host.trim()}|${config.port}|${config.username}|${config.password.hashCode()}|${config.domain}|${config.isGuest}|${shareName.trim('/')}"
    }

    private fun evictPoolById(configId: String) {
        val keys = sharePool.entries.filter { it.value.configId == configId }.map { it.key }
        keys.forEach { key ->
            sharePool.remove(key)?.let { entry ->
                entry.lock.withLock {
                    entry.closeQuietly()
                }
            }
        }
    }

    private fun openPooledShare(config: SmbConnectionConfig, shareName: String, poolKey: String): PooledShare {
        val client = SMBClient(smbConfig)
        try {
            val connection = client.connect(config.host.trim(), config.port)
            val auth = when {
                config.isGuest -> AuthenticationContext.guest()
                config.username.isBlank() -> AuthenticationContext.anonymous()
                else -> AuthenticationContext(
                    config.username.trim(),
                    config.password.toCharArray(),
                    config.domain.trim().ifBlank { null }
                )
            }
            val session = connection.authenticate(auth)
            val share = session.connectShare(shareName.trim('/'))
            if (share !is DiskShare) {
                share.close()
                session.close()
                connection.close()
                client.close()
                error("目标不是磁盘共享: $shareName")
            }
            return PooledShare(
                key = poolKey,
                configId = config.id,
                lock = ReentrantLock(),
                client = client,
                connection = connection,
                session = session,
                diskShare = share,
                lastUsedMs = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            try {
                client.close()
            } catch (_: Exception) {
            }
            throw e
        }
    }

    private fun getOrConnectPooledShare(config: SmbConnectionConfig, shareName: String): PooledShare {
        val now = System.currentTimeMillis()
        // 清理已过期的空闲连接
        sharePool.entries.forEach { (k, v) ->
            if (!v.isAlive(now) && sharePool.remove(k, v)) {
                v.lock.withLock { v.closeQuietly() }
            }
        }

        val key = buildPoolKey(config, shareName)
        val existing = sharePool[key]
        if (existing != null && existing.isAlive(now)) {
            return existing
        }
        if (existing != null && sharePool.remove(key, existing)) {
            existing.lock.withLock { existing.closeQuietly() }
        }
        val created = openPooledShare(config, shareName, key)
        val prev = sharePool.putIfAbsent(key, created)
        if (prev != null && prev.isAlive(now)) {
            created.closeQuietly()
            return prev
        }
        return created
    }

    private fun <T> withDiskShare(
        config: SmbConnectionConfig,
        shareName: String,
        allowRetry: Boolean = true,
        block: (DiskShare) -> T
    ): Result<T> {
        var attempt = 0
        while (true) {
            var pooled: PooledShare? = null
            try {
                pooled = getOrConnectPooledShare(config, shareName)
                val result = pooled.lock.withLock {
                    if (!pooled.diskShare.isConnected) {
                        error("SMB 连接已断开")
                    }
                    val out = block(pooled.diskShare)
                    pooled.lastUsedMs = System.currentTimeMillis()
                    out
                }
                return Result.success(result)
            } catch (e: Exception) {
                pooled?.let { stale ->
                    if (sharePool.remove(stale.key, stale)) {
                        stale.lock.withLock { stale.closeQuietly() }
                    }
                }
                if (attempt == 0 && allowRetry) {
                    attempt++
                    continue
                }
                return Result.failure(
                    IllegalStateException("SMB 连接或操作失败: ${e.message ?: e.javaClass.simpleName}", e)
                )
            }
        }
    }
}
