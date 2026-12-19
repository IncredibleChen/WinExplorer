package com.example.winexplorer.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.WebDavConnectionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * WebDAV 客户端（基于 JDK HttpURLConnection，无额外三方依赖）：
 * - 连接配置持久化（密码使用 Android Keystore AES/GCM 加密，与 SMB 凭据一致）；
 * - 支持 PROPFIND 列目录、GET 下载、PUT 上传、MKCOL 建目录、DELETE 删除、MOVE 重命名；
 * - 路径命名空间：`webdav://<连接 id>[/相对路径]`，与 SMB 的 `smb://` 并列统一在远程连接管理中。
 */
class WebDavClientManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "winexplorer_webdav_connections"
        private const val KEY_CONNECTIONS = "connections"
        private const val KEY_ALIAS = "winexplorer_webdav_password_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:displayname/><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getConnections(): List<WebDavConnectionConfig> {
        val raw = prefs.getString(KEY_CONNECTIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { continue }
                    val host = obj.optString("baseUrl").trim()
                    if (host.isBlank()) continue
                    val encPass = obj.optString("passwordEnc", "")
                    val plainLegacy = obj.optString("password", "")
                    val password = when {
                        encPass.isNotEmpty() -> decryptPassword(encPass)
                        plainLegacy.isNotEmpty() -> plainLegacy
                        else -> ""
                    }
                    add(
                        WebDavConnectionConfig(
                            id = id,
                            displayName = obj.optString("displayName").ifBlank { host },
                            baseUrl = host,
                            username = obj.optString("username", ""),
                            password = password
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 新增或更新连接，返回最新列表；id 为空时自动生成 */
    fun saveConnection(config: WebDavConnectionConfig): List<WebDavConnectionConfig> {
        val base = config.baseUrl.trim().let { url ->
            if (url.isBlank()) return getConnections()
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else "http://$url"
        }
        val id = config.id.ifBlank { "dav-${UUID.randomUUID().toString().take(8)}" }
        val toSave = config.copy(
            id = id,
            displayName = config.displayName.trim().ifBlank { base },
            baseUrl = base.trimEnd('/') + "/"
        )
        val current = getConnections().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) current[idx] = toSave else current.add(toSave)
        persist(current)
        return current
    }

    fun removeConnection(id: String): List<WebDavConnectionConfig> {
        val current = getConnections().filterNot { it.id == id }
        persist(current)
        return current
    }

    private fun persist(connections: List<WebDavConnectionConfig>) {
        val arr = JSONArray()
        connections.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("displayName", c.displayName)
                    put("baseUrl", c.baseUrl)
                    put("username", c.username)
                    put("passwordEnc", encryptPassword(c.password))
                }
            )
        }
        prefs.edit { putString(KEY_CONNECTIONS, arr.toString()) }
    }

    // ---------------------------------------------------------------------
    // 路径解析
    // ---------------------------------------------------------------------

    /** 解析 `webdav://<id>[/rel]`；无法匹配已保存连接时返回 null */
    data class DavTarget(val conn: WebDavConnectionConfig, val relPath: String)

    fun parsePath(path: String): DavTarget? {
        if (!path.startsWith(ExplorerUiState.WEBDAV_PREFIX)) return null
        val rest = path.removePrefix(ExplorerUiState.WEBDAV_PREFIX).trim('/')
        val id = rest.substringBefore('/')
        val rel = if (rest.contains('/')) rest.substringAfter('/') else ""
        val conn = getConnections().firstOrNull { it.id == id } ?: return null
        return DavTarget(conn, rel)
    }

    fun buildPath(connId: String, rel: String): String =
        ExplorerUiState.WEBDAV_PREFIX + connId + if (rel.isBlank()) "" else "/$rel"

    private fun encodeRelPath(rel: String): String =
        rel.split('/').filter { it.isNotEmpty() && it != "." }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun urlFor(conn: WebDavConnectionConfig, rel: String, isDirectory: Boolean = false): String {
        val base = conn.baseUrl.trimEnd('/') + "/"
        val encoded = encodeRelPath(rel)
        val suffix = if (encoded.isEmpty()) "" else encoded + if (isDirectory) "/" else ""
        return base + suffix
    }

    private fun openConnection(conn: WebDavConnectionConfig, method: String, url: String): HttpURLConnection {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        connection.requestMethod = method
        connection.connectTimeout = 8_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        if (!conn.username.isNullOrEmpty() || !conn.password.isNullOrEmpty()) {
            val token = Base64.encodeToString(
                "${conn.username}:${conn.password}".toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP
            )
            connection.setRequestProperty("Authorization", "Basic $token")
        }
        return connection
    }

    // ---------------------------------------------------------------------
    // 文件操作（全部在 IO 线程执行）
    // ---------------------------------------------------------------------

    suspend fun testConnection(config: WebDavConnectionConfig): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val conn = config.copy(baseUrl = normalizeBase(config.baseUrl))
            val c = openConnection(conn, "PROPFIND", urlFor(conn, ""))
            c.setRequestProperty("Depth", "0")
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
            c.outputStream.use { it.write(PROPFIND_BODY.toByteArray(StandardCharsets.UTF_8)) }
            val code = c.responseCode
            c.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("服务器返回 HTTP $code（请检查地址与用户名密码）"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("连接失败：${e.message ?: "网络错误"}"))
        }
    }

    suspend fun listDirectory(davPath: String): Result<List<FileItemParcel>> = withContext(Dispatchers.IO) {
        val target = parsePath(davPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        try {
            val (conn, rel) = target
            val c = openConnection(conn, "PROPFIND", urlFor(conn, rel))
            c.setRequestProperty("Depth", "1")
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
            c.outputStream.use { it.write(PROPFIND_BODY.toByteArray(StandardCharsets.UTF_8)) }
            val code = c.responseCode
            if (code != 207 && code != 200) {
                val errText = runCatching { c.errorStream?.bufferedReader()?.use { it.readLine() } }.getOrNull()
                c.disconnect()
                return@withContext Result.failure(
                    IllegalStateException("读取 WebDAV 目录失败：HTTP $code${if (errText.isNullOrBlank()) "" else "（$errText）"}")
                )
            }
            val parsed = c.inputStream.use { parseMultiStatus(it) }
            c.disconnect()
            val baseNorm = normalizeHrefPath(URI(conn.baseUrl).path.orEmpty())
            val relBase = rel.trim('/')
            val out = ArrayList<FileItemParcel>()
            for (entry in parsed) {
                val hrefRel = resolveHrefRelative(entry.href, baseNorm)
                val childRel = when {
                    relBase.isEmpty() -> hrefRel
                    hrefRel == relBase -> ""
                    hrefRel.startsWith("$relBase/") -> hrefRel.removePrefix("$relBase/")
                    else -> continue
                }.trim('/')
                if (childRel.isEmpty()) continue // 自身
                val name = childRel.substringAfterLast('/')
                if (name.isEmpty()) continue
                val fullPath = buildPath(conn.id, if (relBase.isEmpty()) childRel else "$relBase/$childRel")
                out.add(
                    FileItemParcel(
                        name = name,
                        path = fullPath,
                        isDirectory = entry.isCollection,
                        size = if (entry.isCollection) 0L else entry.contentLength.coerceAtLeast(0L),
                        lastModified = entry.lastModified,
                        isHidden = name.startsWith(".")
                    )
                )
            }
            out.sortWith(compareBy<FileItemParcel> { !it.isDirectory }.thenBy { it.name.lowercase() })
            Result.success(out)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("读取 WebDAV 目录失败：${e.message ?: "网络错误"}"))
        }
    }

    suspend fun downloadToLocalFile(davPath: String, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        val target = parsePath(davPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        try {
            val (conn, rel) = target
            val c = openConnection(conn, "GET", urlFor(conn, rel))
            val code = c.responseCode
            if (code !in 200..299) {
                c.disconnect()
                return@withContext Result.failure(IllegalStateException("下载失败：HTTP $code"))
            }
            c.inputStream.use { ins ->
                FileOutputStream(destFile).use { out -> ins.copyTo(out, bufferSize = 64 * 1024) }
            }
            c.disconnect()
            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "下载失败"))
        }
    }

    suspend fun uploadFromStream(parentDavPath: String, fileName: String, input: InputStream): Result<Unit> =
        withContext(Dispatchers.IO) {
            val target = parsePath(parentDavPath)
                ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
            try {
                val (conn, rel) = target
                val childRel = if (rel.isBlank()) fileName else "$rel/$fileName"
                val c = openConnection(conn, "PUT", urlFor(conn, childRel))
                c.doOutput = true
                c.setChunkedStreamingMode(64 * 1024)
                c.setRequestProperty("Content-Type", "application/octet-stream")
                c.outputStream.use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                }
                val code = c.responseCode
                c.disconnect()
                if (code in 200..299) Result.success(Unit)
                else Result.failure(IllegalStateException("上传失败：HTTP $code"))
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "上传失败"))
            }
        }

    suspend fun createDirectory(parentDavPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val target = parsePath(parentDavPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        try {
            val (conn, rel) = target
            val childRel = if (rel.isBlank()) name else "$rel/$name"
            val c = openConnection(conn, "MKCOL", urlFor(conn, childRel, isDirectory = true))
            c.doOutput = false
            val code = c.responseCode
            c.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("创建目录失败：HTTP $code"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "创建目录失败"))
        }
    }

    suspend fun createFile(parentDavPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val target = parsePath(parentDavPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        try {
            val (conn, rel) = target
            val childRel = if (rel.isBlank()) name else "$rel/$name"
            val c = openConnection(conn, "PUT", urlFor(conn, childRel))
            c.doOutput = true
            c.setFixedLengthStreamingMode(0)
            val code = runCatching {
                c.outputStream.use { }
                c.responseCode
            }.getOrDefault(-1)
            c.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("创建文件失败：HTTP $code"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "创建文件失败"))
        }
    }

    suspend fun deleteItem(davPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        val target = parsePath(davPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        try {
            val (conn, rel) = target
            if (rel.isBlank()) return@withContext Result.failure(IllegalStateException("不能删除 WebDAV 根目录"))
            val c = openConnection(conn, "DELETE", urlFor(conn, rel))
            val code = c.responseCode
            c.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("删除失败：HTTP $code"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "删除失败"))
        }
    }

    suspend fun renameItem(davPath: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val target = parsePath(davPath)
            ?: return@withContext Result.failure(IllegalStateException("WebDAV 连接不存在"))
        val cleanName = newName.trim()
        if (cleanName.isEmpty() || cleanName.contains('/')) {
            return@withContext Result.failure(IllegalArgumentException("名称非法"))
        }
        try {
            val (conn, rel) = target
            if (rel.isBlank()) return@withContext Result.failure(IllegalStateException("不能重命名 WebDAV 根目录"))
            val parentRel = rel.substringBeforeLast('/', "")
            val destRel = if (parentRel.isEmpty()) cleanName else "$parentRel/$cleanName"
            val c = openConnection(conn, "MOVE", urlFor(conn, rel))
            c.setRequestProperty("Destination", urlFor(conn, destRel))
            c.setRequestProperty("Overwrite", "F")
            val code = c.responseCode
            c.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("重命名失败：HTTP $code"))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "重命名失败"))
        }
    }

    // ---------------------------------------------------------------------
    // 响应解析
    // ---------------------------------------------------------------------

    private data class DavEntry(
        val href: String,
        val isCollection: Boolean,
        val contentLength: Long,
        val lastModified: Long
    )

    private fun parseMultiStatus(input: InputStream): List<DavEntry> {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")
        val out = ArrayList<DavEntry>()
        var href: String? = null
        var isCollection = false
        var contentLength = -1L
        var lastModified = 0L
        var inResponse = false
        var inResourceType = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = localName(parser)
                    when (name) {
                        "response" -> {
                            inResponse = true
                            href = null
                            isCollection = false
                            contentLength = -1L
                            lastModified = 0L
                        }
                        "resourcetype" -> inResourceType = true
                        "collection" -> if (inResourceType) isCollection = true
                        "href" -> if (inResponse) href = parser.nextText().trim()
                        "getcontentlength" -> if (inResponse) {
                            contentLength = parser.nextText().trim().toLongOrNull() ?: -1L
                        }
                        "getlastmodified" -> if (inResponse) {
                            lastModified = parseHttpDate(parser.nextText().trim())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = localName(parser)
                    when (name) {
                        "resourcetype" -> inResourceType = false
                        "response" -> {
                            if (inResponse && !href.isNullOrBlank()) {
                                out.add(DavEntry(href, isCollection, contentLength, lastModified))
                            }
                            inResponse = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun localName(parser: XmlPullParser): String =
        (parser.name ?: "").substringAfter(':')

    private fun parseHttpDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("GMT")
            fmt.parse(raw)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun normalizeHrefPath(path: String): String {
        val decoded = try {
            URLDecoder.decode(path, "UTF-8")
        } catch (_: Exception) {
            path
        }
        return decoded.trim('/')
    }

    private fun resolveHrefRelative(href: String, baseNorm: String): String {
        val hrefPath = try {
            val uri = URI(href)
            uri.path ?: href
        } catch (_: Exception) {
            href
        }
        val norm = normalizeHrefPath(hrefPath)
        return if (baseNorm.isNotEmpty() && norm.startsWith("$baseNorm/")) {
            norm.removePrefix("$baseNorm/")
        } else {
            norm
        }
    }

    private fun normalizeBase(raw: String): String {
        val trimmed = raw.trim().let {
            if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "http://$it"
        }
        return trimmed.trimEnd('/') + "/"
    }

    // ---------------------------------------------------------------------
    // 凭据加密（Android Keystore AES/GCM，与 SMB 相同方案）
    // ---------------------------------------------------------------------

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
}
