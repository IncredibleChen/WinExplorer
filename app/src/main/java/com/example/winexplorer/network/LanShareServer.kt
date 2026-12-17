package com.example.winexplorer.network

import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.FileMetadata
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.ShizukuServiceManager
import com.example.winexplorer.describeFileType
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.formatTimestamp
import com.example.winexplorer.guessMimeType
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 轻量级 HTTP/1.1 + WebDAV (DAV: 1,2) 局域网文件共享服务器。
 * - Windows 11 资源管理器可通过“添加网络位置”或“映射网络驱动器”直接挂载 http://IP:Port/
 * - 任意电脑/手机浏览器可直接浏览、下载、并（开启写入权限时）上传文件与新建文件夹
 * - 通过 ShizukuServiceManager 透明读取受限目录及外置 TF/USB 设备文件
 */
/** 单行请求行 / 请求头最大字节数，防止恶意超长行耗尽内存 */
private const val MAX_LINE_BYTES = 16 * 1024
/** 单个上传文件（PUT / WebDAV 表单）的大小上限与保留可用空间 */
private const val MAX_UPLOAD_BYTES = 2L * 1024 * 1024 * 1024
private const val MIN_FREE_SPACE_RESERVE = 64L * 1024 * 1024

class LanShareServer(
    private val config: LanShareStatus,
    private val shizukuManager: ShizukuServiceManager,
    private val onStopped: ((String?) -> Unit)? = null
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    // 有界线程池：避免局域网突发/恶意连接无限创建线程
    private val workerPool: ExecutorService = ThreadPoolExecutor(
        4,
        16,
        60L,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(64),
        { runnable ->
            Thread(runnable, "WinExplorer-LanShareWorker").apply { isDaemon = true }
        },
        ThreadPoolExecutor.AbortPolicy()
    )
    private val activeLocks = ConcurrentHashMap<String, String>()

    private val httpDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
    }

    private val rootDir: String = config.sharedPath.trimEnd('/').ifEmpty { "/" }
    /** 共享根目录规范路径：用于阻止符号链接把访问/写入带出共享根目录 */
    private val rootCanonicalPath: String by lazy {
        runCatching { File(rootDir).canonicalPath }.getOrDefault(rootDir)
    }
    private val selectedFilesMap: Map<String, FileItemParcel> = buildSelectedItemsMap()

    private fun buildSelectedItemsMap(): Map<String, FileItemParcel> {
        if (config.selectedItemPaths.isEmpty()) return emptyMap()
        val map = linkedMapOf<String, FileItemParcel>()
        config.selectedItemPaths.forEach { path ->
            val stat = shizukuManager.statFileSync(path)
            if (stat != null) {
                map[stat.name] = stat
            } else {
                val f = File(path)
                val isDir = f.isDirectory
                map[f.name] = FileItemParcel(
                    name = f.name,
                    path = path,
                    isDirectory = isDir,
                    size = if (isDir) 0L else f.length(),
                    lastModified = f.lastModified(),
                    isHidden = f.name.startsWith("."),
                    createdDate = FileMetadata.createdDateMillis(f),
                    author = FileMetadata.ownerOf(f)
                )
            }
        }
        return map
    }

    fun start(): Int {
        val socket = ServerSocket()
        socket.reuseAddress = true
        try {
            socket.bind(InetSocketAddress(config.port))
        } catch (_: Exception) {
            socket.bind(InetSocketAddress(0))
        }
        serverSocket = socket
        running.set(true)
        acceptThread = Thread({
            var stopReason: String? = null
            try {
                while (running.get()) {
                    val client = socket.accept()
                    try {
                        workerPool.execute { handleClient(client) }
                    } catch (_: RejectedExecutionException) {
                        runCatching { client.close() }
                    }
                }
            } catch (e: Exception) {
                if (running.get()) {
                    stopReason = e.message
                }
            } finally {
                running.set(false)
                onStopped?.invoke(stopReason)
            }
        }, "WinExplorer-LanShare").apply {
            isDaemon = true
            start()
        }
        return socket.localPort
    }

    fun stop() {
        running.set(false)
        activeLocks.clear()
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        workerPool.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = 30_000
        try {
            socket.use { sock ->
                val rawIn = BufferedInputStream(sock.getInputStream(), 64 * 1024)
                val out = sock.getOutputStream()

                val requestLine = readAsciiLine(rawIn) ?: return
                if (requestLine.isBlank()) return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawTarget = parts[1]

                val headers = linkedMapOf<String, String>()
                var headerCount = 0
                while (headerCount < 128) {
                    val line = readAsciiLine(rawIn) ?: break
                    if (line.isEmpty()) break
                    headerCount++
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase(Locale.US)
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                    }
                }

                if (!checkAuthorization(headers)) {
                    drainSmallBody(rawIn, headers)
                    sendUnauthorized(out)
                    return
                }

                val pathOnly = rawTarget.substringBefore('?')
                val query = rawTarget.substringAfter('?', "")
                val decodedRelPath = decodeRelativePath(pathOnly)

                when (method) {
                    "OPTIONS" -> {
                        drainSmallBody(rawIn, headers)
                        sendOptions(out)
                    }
                    "PROPFIND" -> {
                        drainSmallBody(rawIn, headers)
                        val depth = headers["depth"]?.lowercase(Locale.US) ?: "1"
                        handlePropfind(out, pathOnly, decodedRelPath, depth)
                    }
                    "PROPPATCH" -> {
                        drainSmallBody(rawIn, headers)
                        handleProppatch(out, pathOnly, decodedRelPath)
                    }
                    "LOCK" -> {
                        drainSmallBody(rawIn, headers)
                        handleLock(out, decodedRelPath, headers)
                    }
                    "UNLOCK" -> {
                        drainSmallBody(rawIn, headers)
                        handleUnlock(out, headers["lock-token"])
                    }
                    "GET", "HEAD" -> {
                        handleGetOrHead(out, method == "HEAD", decodedRelPath, query, headers)
                    }
                    "POST" -> {
                        handlePost(rawIn, out, decodedRelPath, query, headers)
                    }
                    "PUT" -> {
                        handlePut(rawIn, out, decodedRelPath, headers)
                    }
                    "MKCOL" -> {
                        drainSmallBody(rawIn, headers)
                        handleMkcol(out, decodedRelPath)
                    }
                    "DELETE" -> {
                        drainSmallBody(rawIn, headers)
                        handleDelete(out, decodedRelPath)
                    }
                    "MOVE" -> {
                        drainSmallBody(rawIn, headers)
                        handleMoveOrCopy(out, isMove = true, decodedRelPath, headers["destination"], headers)
                    }
                    "COPY" -> {
                        drainSmallBody(rawIn, headers)
                        handleMoveOrCopy(out, isMove = false, decodedRelPath, headers["destination"], headers)
                    }
                    else -> {
                        drainSmallBody(rawIn, headers)
                        sendTextResponse(out, "405 Method Not Allowed", "Unsupported method: $method")
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun checkAuthorization(headers: Map<String, String>): Boolean {
        if (!config.requirePassword || config.password.isEmpty()) return true
        val auth = headers["authorization"] ?: return false
        if (!auth.startsWith("Basic ", ignoreCase = true)) return false
        return try {
            val decoded = String(Base64.getDecoder().decode(auth.substring(6).trim()), StandardCharsets.UTF_8)
            val providedPassword = decoded.substringAfter(':', "")
            val expected = config.password.toByteArray(StandardCharsets.UTF_8)
            val provided = providedPassword.toByteArray(StandardCharsets.UTF_8)
            // 常量时间比较，避免时序侧信道
            MessageDigest.isEqual(provided, expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun sendUnauthorized(out: OutputStream) {
        val body = "401 Unauthorized - 请输入共享访问凭据".toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 401 Unauthorized\r\n")
            append("WWW-Authenticate: Basic realm=\"WinExplorer Share\", charset=\"UTF-8\"\r\n")
            append("Content-Type: text/plain; charset=UTF-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun sendOptions(out: OutputStream) {
        val resp = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Allow: OPTIONS, GET, HEAD, POST, PUT, DELETE, PROPFIND, PROPPATCH, MKCOL, MOVE, COPY, LOCK, UNLOCK\r\n")
            append("DAV: 1, 2\r\n")
            append("MS-Author-Via: DAV\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    private fun handleLock(out: OutputStream, relPath: String, headers: Map<String, String>) {
        if (!config.allowWrite || config.isSelectedItemsMode) {
            sendTextResponse(out, "403 Forbidden", "当前共享为只读模式")
            return
        }
        if (resolveFsPath(relPath) == null) {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val existingToken = headers["if"]?.let { rawIf ->
            val start = rawIf.indexOf("opaquelocktoken:")
            if (start >= 0) {
                rawIf.substring(start).substringBefore('>').substringBefore(')').trim()
            } else {
                null
            }
        }
        val token = existingToken ?: "opaquelocktoken:${UUID.randomUUID()}"
        activeLocks[token] = relPath
        val href = encodeRedirectLocation(relPath)
        val xml = """<?xml version="1.0" encoding="utf-8" ?>
<D:prop xmlns:D="DAV:">
  <D:lockdiscovery>
    <D:activelock>
      <D:locktype><D:write/></D:locktype>
      <D:lockscope><D:exclusive/></D:lockscope>
      <D:depth>infinity</D:depth>
      <D:timeout>Second-3600</D:timeout>
      <D:locktoken><D:href>$token</D:href></D:locktoken>
      <D:lockroot><D:href>${escapeXml(href)}</D:href></D:lockroot>
    </D:activelock>
  </D:lockdiscovery>
</D:prop>"""
        val bytes = xml.toByteArray(StandardCharsets.UTF_8)
        val respHeaders = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/xml; charset=utf-8\r\n")
            append("Lock-Token: <$token>\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(respHeaders.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun handleUnlock(out: OutputStream, lockTokenHeader: String?) {
        val token = lockTokenHeader?.trim()?.trim('<', '>')
        if (!token.isNullOrBlank()) {
            activeLocks.remove(token)
        }
        val resp = "HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    private fun handleProppatch(out: OutputStream, rawRequestPath: String, relPath: String) {
        if (!config.allowWrite || config.isSelectedItemsMode) {
            sendTextResponse(out, "403 Forbidden", "当前共享为只读模式")
            return
        }
        if (resolveFsPath(relPath) == null) {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val href = rawRequestPath.ifBlank { encodeRedirectLocation(relPath) }
        val inner = """  <D:response>
    <D:href>${escapeXml(href)}</D:href>
    <D:propstat>
      <D:prop/>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
"""
        sendMultiStatusXml(out, inner)
    }

    private fun handlePropfind(
        out: OutputStream,
        rawRequestPath: String,
        relPath: String,
        depth: String
    ) {
        if (config.isSelectedItemsMode) {
            val hrefBase = rawRequestPath.trimEnd('/')
            val responses = StringBuilder()
            if (relPath.isEmpty()) {
                responses.append(
                    buildDavResponseXml(
                        href = "/",
                        displayName = config.shareName,
                        isDir = true,
                        size = 0L,
                        modifiedMillis = System.currentTimeMillis()
                    )
                )
                if (depth != "0") {
                    selectedFilesMap.values.forEach { item ->
                        responses.append(
                            buildDavResponseXml(
                                href = "/${encodeUriSegment(item.name)}${if (item.isDirectory) "/" else ""}",
                                displayName = item.name,
                                isDir = item.isDirectory,
                                size = item.size,
                                modifiedMillis = item.lastModified
                            )
                        )
                    }
                }
            } else {
                val resolved = resolveVirtualToFs(relPath)
                if (resolved == null) {
                    sendTextResponse(out, "404 Not Found", "Not Found")
                    return
                }
                val (fsPath, item) = resolved
                responses.append(
                    buildDavResponseXml(
                        href = (hrefBase.ifEmpty { "/" }) + if (item.isDirectory && !hrefBase.endsWith("/")) "/" else "",
                        displayName = item.name,
                        isDir = item.isDirectory,
                        size = item.size,
                        modifiedMillis = item.lastModified
                    )
                )
                if (item.isDirectory && depth != "0") {
                    shizukuManager.listDirectorySync(fsPath).getOrNull().orEmpty().forEach { child ->
                        responses.append(
                            buildDavResponseXml(
                                href = "$hrefBase/${encodeUriSegment(child.name)}${if (child.isDirectory) "/" else ""}",
                                displayName = child.name,
                                isDir = child.isDirectory,
                                size = child.size,
                                modifiedMillis = child.lastModified
                            )
                        )
                    }
                }
            }
            sendMultiStatusXml(out, responses.toString())
            return
        }

        val fsPath = resolveFsPath(relPath) ?: run {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }

        val targetInfo = queryFsItemInfo(fsPath, relPath)
        if (targetInfo == null) {
            sendTextResponse(out, "404 Not Found", "Not Found")
            return
        }

        val normalizedHref = encodeRedirectLocation(relPath)
        val selfHref = if (targetInfo.isDirectory && !normalizedHref.endsWith("/")) "$normalizedHref/" else normalizedHref

        val responses = StringBuilder()
        responses.append(
            buildDavResponseXml(
                href = selfHref,
                displayName = if (relPath.isEmpty()) config.shareName else targetInfo.name,
                isDir = targetInfo.isDirectory,
                size = targetInfo.size,
                modifiedMillis = targetInfo.lastModified
            )
        )
        if (targetInfo.isDirectory && depth != "0") {
            val children = shizukuManager.listDirectorySync(fsPath).getOrNull().orEmpty()
            val childBase = selfHref.trimEnd('/')
            children.forEach { child ->
                responses.append(
                    buildDavResponseXml(
                        href = "$childBase/${encodeUriSegment(child.name)}${if (child.isDirectory) "/" else ""}",
                        displayName = child.name,
                        isDir = child.isDirectory,
                        size = child.size,
                        modifiedMillis = child.lastModified
                    )
                )
            }
        }
        sendMultiStatusXml(out, responses.toString())
    }

    private fun sendMultiStatusXml(out: OutputStream, innerResponses: String) {
        val xml = """<?xml version="1.0" encoding="utf-8" ?>
<D:multistatus xmlns:D="DAV:">
$innerResponses</D:multistatus>"""
        val bytes = xml.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 207 Multi-Status\r\n")
            append("Content-Type: application/xml; charset=utf-8\r\n")
            append("DAV: 1, 2\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun buildDavResponseXml(
        href: String,
        displayName: String,
        isDir: Boolean,
        size: Long,
        modifiedMillis: Long
    ): String {
        val escapedHref = escapeXml(href)
        val escapedName = escapeXml(displayName)
        val dateStr = formatHttpDate(if (modifiedMillis > 0) modifiedMillis else System.currentTimeMillis())
        val resourceType = if (isDir) "<D:resourcetype><D:collection/></D:resourcetype>" else "<D:resourcetype/>"
        val lengthTag = if (isDir) "" else "<D:getcontentlength>$size</D:getcontentlength>"
        return """  <D:response>
    <D:href>$escapedHref</D:href>
    <D:propstat>
      <D:prop>
        <D:displayname>$escapedName</D:displayname>
        <D:getlastmodified>$dateStr</D:getlastmodified>
        $resourceType
        $lengthTag
      </D:prop>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
"""
    }

    private fun handleGetOrHead(
        out: OutputStream,
        isHead: Boolean,
        relPath: String,
        query: String,
        headers: Map<String, String>
    ) {
        if (config.isSelectedItemsMode && relPath.isEmpty()) {
            val html = buildDirectoryHtml("", selectedFilesMap.values.toList())
            sendHtmlResponse(out, html, isHead)
            return
        }

        val resolved = resolveVirtualToFs(relPath)
        if (resolved == null) {
            sendTextResponse(out, "404 Not Found", "文件或目录不存在")
            return
        }
        val (fsPath, info) = resolved
        if (info.isDirectory) {
            val children = shizukuManager.listDirectorySync(fsPath).getOrElse { emptyList() }
            val html = buildDirectoryHtml(relPath, children)
            sendHtmlResponse(out, html, isHead)
            return
        }

        val mime = guessMimeType(info.name).let {
            if (it == "*/*") "application/octet-stream" else it
        }
        val forceDownload = query.contains("download=1")
        val encodedName = encodeUriSegment(info.name)
        val totalLen = info.size.coerceAtLeast(0L)
        val rangeHeader = headers["range"]

        val streamResult = shizukuManager.openReadStreamSync(fsPath)
        if (streamResult.isFailure) {
            sendTextResponse(out, "403 Forbidden", streamResult.exceptionOrNull()?.message ?: "无法读取文件")
            return
        }

        streamResult.getOrThrow().use { input ->
            var statusLine = "HTTP/1.1 200 OK"
            var start = 0L
            var lengthToSend = totalLen
            var contentRange: String? = null

            if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLen > 0) {
                val spec = rangeHeader.removePrefix("bytes=").trim()
                val dash = spec.indexOf('-')
                if (dash >= 0) {
                    val sStr = spec.substring(0, dash).trim()
                    val eStr = spec.substring(dash + 1).trim()
                    val reqStart = sStr.toLongOrNull() ?: 0L
                    val reqEnd = eStr.toLongOrNull() ?: (totalLen - 1)
                    if (reqStart in 0 until totalLen && reqEnd >= reqStart) {
                        val clampedEnd = reqEnd.coerceAtMost(totalLen - 1)
                        start = reqStart
                        lengthToSend = clampedEnd - start + 1
                        statusLine = "HTTP/1.1 206 Partial Content"
                        contentRange = "bytes $start-$clampedEnd/$totalLen"
                    }
                }
            }

            val respHeaders = buildString {
                append("$statusLine\r\n")
                append("Content-Type: $mime\r\n")
                append("Accept-Ranges: bytes\r\n")
                if (contentRange != null) {
                    append("Content-Range: $contentRange\r\n")
                }
                append("Content-Length: $lengthToSend\r\n")
                val disp = if (forceDownload) "attachment" else "inline"
                append("Content-Disposition: $disp; filename*=UTF-8''$encodedName\r\n")
                append("Last-Modified: ${formatHttpDate(info.lastModified)}\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(respHeaders.toByteArray(StandardCharsets.US_ASCII))
            if (!isHead) {
                if (start > 0) {
                    skipFully(input, start)
                }
                val buffer = ByteArray(64 * 1024)
                var remaining = lengthToSend
                while (remaining > 0) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
            out.flush()
        }
    }

    private fun handlePut(
        rawIn: BufferedInputStream,
        out: OutputStream,
        relPath: String,
        headers: Map<String, String>
    ) {
        if (!config.allowWrite || config.isSelectedItemsMode) {
            drainSmallBody(rawIn, headers)
            sendTextResponse(out, "403 Forbidden", "当前共享为只读模式")
            return
        }
        val cleanRel = relPath.trim('/')
        if (cleanRel.isEmpty()) {
            sendTextResponse(out, "400 Bad Request", "无效的文件路径")
            return
        }
        val parentRel = cleanRel.substringBeforeLast('/', "")
        val fileName = cleanRel.substringAfterLast('/')
        val parentFs = resolveFsPath(parentRel) ?: run {
            sendTextResponse(out, "403 Forbidden", "路径越界")
            return
        }
        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        val isChunked = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
        val uploadLimit = maxUploadBytesFor(parentFs)
        if (uploadLimit <= 0L) {
            sendTextResponse(out, "507 Insufficient Storage", "存储空间不足")
            return
        }
        if (contentLength > uploadLimit) {
            sendTextResponse(out, "413 Payload Too Large", "上传内容超过大小限制")
            return
        }
        val rawBody: InputStream = when {
            isChunked -> ChunkedInputStream(rawIn)
            contentLength >= 0 -> BoundedInputStream(rawIn, contentLength)
            else -> BoundedInputStream(rawIn, 0L)
        }
        val bodyStream: InputStream = CappedInputStream(rawBody, uploadLimit)

        val res = shizukuManager.writeStreamSync(parentFs, fileName, bodyStream, overwrite = true)
        if (res.isSuccess) {
            val resp = "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } else {
            val errMsg = res.exceptionOrNull()?.message ?: "写入失败"
            if (errMsg.contains("上传内容超过大小限制")) {
                sendTextResponse(out, "413 Payload Too Large", errMsg)
            } else {
                sendTextResponse(out, "500 Internal Server Error", errMsg)
            }
        }
    }

    private fun handlePost(
        rawIn: BufferedInputStream,
        out: OutputStream,
        relPath: String,
        query: String,
        headers: Map<String, String>
    ) {
        if (!config.allowWrite || config.isSelectedItemsMode) {
            drainSmallBody(rawIn, headers)
            sendTextResponse(out, "403 Forbidden", "当前共享为只读模式")
            return
        }
        val dirFs = resolveFsPath(relPath) ?: run {
            sendTextResponse(out, "403 Forbidden", "路径无效")
            return
        }
        val contentType = headers["content-type"].orEmpty()
        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
        val redirectUrl = encodeRedirectLocation(relPath)

        if (query.startsWith("mkdir=")) {
            val name = URLDecoder.decode(query.removePrefix("mkdir="), "UTF-8").trim()
            drainSmallBody(rawIn, headers)
            if (name.isNotEmpty()) {
                shizukuManager.createDirectorySync(dirFs, name)
            }
            sendRedirect(out, redirectUrl)
            return
        }

        if (!contentType.contains("multipart/form-data", ignoreCase = true)) {
            val bodyBytes = readBytesFixed(rawIn, contentLength.coerceAtMost(64 * 1024).toInt())
            val bodyStr = String(bodyBytes, StandardCharsets.UTF_8)
            if (bodyStr.startsWith("mkdir=")) {
                val folderName = URLDecoder.decode(bodyStr.removePrefix("mkdir="), "UTF-8").trim()
                if (folderName.isNotEmpty()) {
                    shizukuManager.createDirectorySync(dirFs, folderName)
                }
            }
            sendRedirect(out, redirectUrl)
            return
        }

        val boundaryToken = contentType.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("boundary=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"')
        if (boundaryToken.isNullOrBlank() || contentLength <= 0) {
            sendTextResponse(out, "400 Bad Request", "无效的上传表单")
            return
        }
        val uploadLimit = maxUploadBytesFor(dirFs)
        if (uploadLimit <= 0L) {
            sendTextResponse(out, "507 Insufficient Storage", "存储空间不足")
            return
        }
        if (contentLength > uploadLimit) {
            drainSmallBody(rawIn, headers)
            sendTextResponse(out, "413 Payload Too Large", "上传内容超过大小限制")
            return
        }

        parseMultipartUpload(BoundedInputStream(rawIn, contentLength), boundaryToken, dirFs)
        sendRedirect(out, redirectUrl)
    }

    private fun parseMultipartUpload(input: InputStream, boundary: String, destDirFs: String) {
        val boundaryBytes = "--$boundary".toByteArray(StandardCharsets.US_ASCII)
        val pushback = PushbackInputStream(BufferedInputStream(input, 64 * 1024), 65536)
        val firstLine = readLineBytes(pushback) ?: return
        if (!firstLine.startsWithAscii("--$boundary")) return

        while (true) {
            val partHeaders = linkedMapOf<String, String>()
            while (true) {
                val headerLine = readLineBytes(pushback) ?: return
                if (headerLine.isEmpty()) break
                val text = String(headerLine, StandardCharsets.UTF_8)
                val colon = text.indexOf(':')
                if (colon > 0) {
                    partHeaders[text.substring(0, colon).trim().lowercase(Locale.US)] =
                        text.substring(colon + 1).trim()
                }
            }
            val disposition = partHeaders["content-disposition"].orEmpty()
            val fileName = extractMultipartFileName(disposition)
            val partStream = MultipartPartInputStream(pushback, boundaryBytes)
            if (!fileName.isNullOrBlank()) {
                shizukuManager.writeStreamSync(destDirFs, fileName, partStream, overwrite = false)
            }
            // 确保把当前 part 消费完毕（包含边界后的归还推回），避免中断时卡在流中间
            if (!partStream.isEnded) {
                val discard = ByteArray(16 * 1024)
                while (partStream.read(discard) > 0) {
                    // drain remaining bytes until boundary
                }
            }
            if (partStream.wasFinalBoundary) break
        }
    }

    private fun extractMultipartFileName(disposition: String): String? {
        val idx = disposition.indexOf("filename=\"")
        if (idx < 0) return null
        val start = idx + 10
        val end = disposition.indexOf('"', start)
        if (end <= start) return null
        val raw = disposition.substring(start, end)
        return raw.substringAfterLast('/').substringAfterLast('\\').ifBlank { null }
    }

    private fun handleMkcol(out: OutputStream, relPath: String) {
        if (!config.allowWrite || config.isSelectedItemsMode) {
            sendTextResponse(out, "403 Forbidden", "当前共享为只读模式")
            return
        }
        val clean = relPath.trim('/')
        if (clean.isEmpty()) {
            sendTextResponse(out, "405 Method Not Allowed", "Root exists")
            return
        }
        val parentRel = clean.substringBeforeLast('/', "")
        val dirName = clean.substringAfterLast('/')
        val parentFs = resolveFsPath(parentRel) ?: run {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val res = shizukuManager.createDirectorySync(parentFs, dirName)
        if (res.isSuccess) {
            val resp = "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } else {
            sendTextResponse(out, "409 Conflict", res.exceptionOrNull()?.message ?: "创建失败")
        }
    }

    private fun handleDelete(out: OutputStream, relPath: String) {
        if (!config.allowWrite || config.isSelectedItemsMode || relPath.isEmpty()) {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val fsPath = resolveFsPath(relPath) ?: run {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val res = shizukuManager.deletePathSync(fsPath)
        if (res.isSuccess) {
            val resp = "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } else {
            sendTextResponse(out, "404 Not Found", res.exceptionOrNull()?.message ?: "删除失败")
        }
    }

    private fun handleMoveOrCopy(
        out: OutputStream,
        isMove: Boolean,
        relPath: String,
        destinationHeader: String?,
        headers: Map<String, String>
    ) {
        if (!config.allowWrite || config.isSelectedItemsMode || relPath.isEmpty() || destinationHeader.isNullOrBlank()) {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }
        val srcFsPath = resolveFsPath(relPath) ?: run {
            sendTextResponse(out, "403 Forbidden", "Forbidden")
            return
        }

        val rawDestPath = try {
            URI(destinationHeader.trim()).rawPath ?: destinationHeader
        } catch (_: Exception) {
            destinationHeader.substringAfter("://", destinationHeader).let {
                val slash = it.indexOf('/')
                if (slash >= 0) it.substring(slash) else it
            }
        }
        val destRel = decodeRelativePath(rawDestPath).trim('/')
        if (destRel.isEmpty()) {
            sendTextResponse(out, "400 Bad Request", "无效的目标路径")
            return
        }

        val destParentRel = destRel.substringBeforeLast('/', "")
        val destName = destRel.substringAfterLast('/')
        val destParentFs = resolveFsPath(destParentRel) ?: run {
            sendTextResponse(out, "403 Forbidden", "目标路径越界")
            return
        }
        val overwrite = headers["overwrite"]?.uppercase(Locale.US) != "F"
        val destFsFull = resolveFsPath(destRel)
        val existedBefore = destFsFull != null && shizukuManager.statFileSync(destFsFull) != null

        if (existedBefore && !overwrite) {
            sendTextResponse(out, "412 Precondition Failed", "目标已存在")
            return
        }

        val res = if (isMove) {
            val srcParentRel = relPath.trim('/').substringBeforeLast('/', "")
            if (srcParentRel == destParentRel && !existedBefore) {
                shizukuManager.renamePathSync(srcFsPath, destName)
            } else {
                shizukuManager.movePathToSync(srcFsPath, destParentFs, destName, overwrite)
            }
        } else {
            shizukuManager.copyPathToSync(srcFsPath, destParentFs, destName, overwrite)
        }

        if (res.isSuccess) {
            val status = if (existedBefore) "HTTP/1.1 204 No Content" else "HTTP/1.1 201 Created"
            val resp = "$status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } else {
            val msg = res.exceptionOrNull()?.message ?: if (isMove) "移动失败" else "复制失败"
            sendTextResponse(out, "500 Internal Server Error", msg)
        }
    }

    private fun resolveVirtualToFs(relPath: String): Pair<String, FileItemParcel>? {
        if (config.isSelectedItemsMode) {
            val parts = relPath.split('/').filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts.any { it == "." || it == ".." }) return null
            val topItem = selectedFilesMap[parts[0]] ?: return null
            if (parts.size == 1) {
                return topItem.path to (shizukuManager.statFileSync(topItem.path) ?: topItem)
            }
            if (!topItem.isDirectory) return null
            val subRel = parts.drop(1).joinToString("/")
            val fsPath = "${topItem.path.trimEnd('/')}/$subRel"
            // 二次 canonicalPath 越界校验，防止符号链接或路径编码逃逸
            val isWithinRoot = try {
                val rootCanon = File(topItem.path).canonicalPath
                val targetCanon = File(fsPath).canonicalPath
                targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)
            } catch (_: Exception) {
                false
            }
            if (!isWithinRoot) return null
            val info = shizukuManager.statFileSync(fsPath) ?: return null
            return fsPath to info
        }
        val fsPath = resolveFsPath(relPath) ?: return null
        val info = queryFsItemInfo(fsPath, relPath) ?: return null
        return fsPath to info
    }

    private fun resolveFsPath(relPath: String): String? {
        if (relPath.indexOf('\u0000') >= 0) return null
        val segments = relPath.split('/').filter { it.isNotEmpty() }
        if (segments.any { it == "." || it == ".." }) return null
        if (segments.isEmpty()) return rootDir
        val base = if (rootDir == "/") "" else rootDir
        val candidate = "$base/${segments.joinToString("/")}"
        if (!isWithinSharedRoot(candidate)) return null
        return candidate
    }

    /**
     * 阻止共享目录内符号链接（或路径编码）把文件访问带出共享根目录：
     * 优先比较规范路径；若受限目录无法 canonicalize（Shizuku 场景），回退到已拒绝 . / .. 的词法结果。
     */
    private fun isWithinSharedRoot(fsPath: String): Boolean {
        if (rootDir == "/") return true
        val canonical = runCatching { File(fsPath).canonicalPath }.getOrNull()
        if (canonical != null) {
            val root = rootCanonicalPath.trimEnd('/')
            return canonical == root || canonical.startsWith("$root/")
        }
        val normalizedRoot = rootDir.trimEnd('/')
        return fsPath == normalizedRoot || fsPath.startsWith("$normalizedRoot/")
    }

    /** 上传允许的最大字节数：单文件上限与当前可用空间（保留 64 MB 安全余量）取较小值 */
    private fun maxUploadBytesFor(parentFs: String): Long {
        val freeBytes = runCatching { android.os.StatFs(parentFs).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val usable = (freeBytes - MIN_FREE_SPACE_RESERVE).coerceAtLeast(0L)
        return minOf(MAX_UPLOAD_BYTES, usable)
    }

    private fun queryFsItemInfo(fsPath: String, relPath: String): FileItemParcel? {
        if (relPath.isEmpty()) {
            return FileItemParcel(
                name = config.shareName,
                path = fsPath,
                isDirectory = true,
                size = 0L,
                lastModified = System.currentTimeMillis(),
                isHidden = false
            )
        }
        return shizukuManager.statFileSync(fsPath)
    }

    private fun buildDirectoryHtml(relPath: String, items: List<FileItemParcel>): String {
        val sorted = items.sortedWith(compareBy<FileItemParcel> { !it.isDirectory }.thenBy { it.name.lowercase() })
        val cleanRel = relPath.trim('/')
        val currentUrlBase = if (cleanRel.isEmpty()) "" else "/" + cleanRel.split('/').joinToString("/") { encodeUriSegment(it) }
        val parentUrl = if (cleanRel.isEmpty()) null else {
            val p = cleanRel.substringBeforeLast('/', "")
            if (p.isEmpty() || !cleanRel.contains('/')) "/" else "/" + p.split('/').joinToString("/") { encodeUriSegment(it) }
        }
        val rows = StringBuilder()
        if (parentUrl != null) {
            rows.append("""<tr><td><a href="$parentUrl">📁 .. (返回上级)</a></td><td>文件夹</td><td>-</td><td>-</td></tr>""")
        }
        sorted.forEach { item ->
            val encoded = encodeUriSegment(item.name)
            val href = "$currentUrlBase/$encoded${if (item.isDirectory) "/" else ""}"
            val icon = if (item.isDirectory) "📁" else "📄"
            val sizeStr = if (item.isDirectory) "-" else formatFileSize(item.size)
            val dlLink = if (item.isDirectory) {
                ""
            } else {
                """<a class="dl" href="$href?download=1">下载</a>"""
            }
            rows.append(
                """<tr>
                    <td><a href="$href">$icon ${escapeHtml(item.name)}</a> $dlLink</td>
                    <td>${escapeHtml(describeFileType(item))}</td>
                    <td>$sizeStr</td>
                    <td>${escapeHtml(formatTimestamp(item.lastModified))}</td>
                </tr>"""
            )
        }

        val uploadSection = if (config.allowWrite && !config.isSelectedItemsMode) {
            """<div class="toolbar">
                <form method="post" enctype="multipart/form-data" action="${currentUrlBase.ifEmpty { "/" }}">
                    <input type="file" name="file" required />
                    <button type="submit">上传文件到此目录</button>
                </form>
                <form method="post" action="${currentUrlBase.ifEmpty { "/" }}">
                    <input type="text" name="mkdir" placeholder="新建文件夹名称" required />
                    <button type="submit">新建文件夹</button>
                </form>
            </div>"""
        } else {
            """<div class="badge">当前共享模式：${if (config.allowWrite) "读写 (部分文件选择模式)" else "只读"}</div>"""
        }

        return """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>${escapeHtml(config.shareName)} - WinExplorer 文件共享</title>
<style>
  body { font-family: "Microsoft YaHei", system-ui, sans-serif; background: #f3f3f3; color: #1f1f1f; margin: 0; padding: 20px; }
  .card { max-width: 980px; margin: 0 auto; background: #fff; border: 1px solid #e0e0e0; border-radius: 10px; padding: 20px; box-shadow: 0 2px 10px rgba(0,0,0,0.05); }
  h2 { margin: 0 0 6px; font-size: 20px; color: #005fb8; }
  .sub { font-size: 13px; color: #616161; margin-bottom: 14px; }
  .toolbar { display: flex; flex-wrap: wrap; gap: 12px; margin-bottom: 16px; padding: 12px; background: #f8f9fa; border-radius: 8px; border: 1px solid #e5e7eb; }
  .badge { display: inline-block; padding: 6px 10px; background: #eef6ff; color: #005fb8; border-radius: 6px; font-size: 12px; margin-bottom: 14px; }
  button { background: #0067c0; color: #fff; border: none; padding: 6px 12px; border-radius: 5px; cursor: pointer; font-size: 13px; }
  input[type="text"] { padding: 5px 8px; border: 1px solid #cbd5e1; border-radius: 5px; }
  table { width: 100%; border-collapse: collapse; font-size: 14px; }
  th { text-align: left; padding: 10px 8px; border-bottom: 2px solid #e5e7eb; color: #525252; font-weight: 600; }
  td { padding: 9px 8px; border-bottom: 1px solid #f0f0f0; }
  tr:hover td { background: #f5f9ff; }
  a { color: #1f1f1f; text-decoration: none; }
  a:hover { color: #0067c0; text-decoration: underline; }
  a.dl { margin-left: 10px; font-size: 12px; color: #0067c0; }
</style>
</head>
<body>
  <div class="card">
    <h2>🪟 ${escapeHtml(config.shareName)}</h2>
    <div class="sub">当前路径: /${escapeHtml(cleanRel)} &nbsp;|&nbsp; 支持 Windows 资源管理器 WebDAV 挂载与浏览器访问</div>
    $uploadSection
    <table>
      <thead><tr><th>名称</th><th>类型</th><th>大小</th><th>修改日期</th></tr></thead>
      <tbody>$rows</tbody>
    </table>
  </div>
</body>
</html>"""
    }

    private fun sendHtmlResponse(out: OutputStream, html: String, isHead: Boolean) {
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (!isHead) out.write(bytes)
        out.flush()
    }

    private fun sendTextResponse(out: OutputStream, status: String, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun sendRedirect(out: OutputStream, location: String) {
        val resp = "HTTP/1.1 303 See Other\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    private fun encodeRedirectLocation(relPath: String): String {
        val clean = relPath.trim('/')
        if (clean.isEmpty()) return "/"
        return "/" + clean.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeUriSegment(it) }
    }

    private fun decodeRelativePath(rawPath: String): String {
        // 按 HTTP 规范，URL 路径中的 '+' 为字面量加号而非空格，需在 URLDecoder 前转为 %2B
        return rawPath.split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { seg ->
                try {
                    URLDecoder.decode(seg.replace("+", "%2B"), "UTF-8")
                } catch (_: Exception) {
                    seg
                }
            }
    }

    private fun encodeUriSegment(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    private fun formatHttpDate(millis: Long): String {
        return httpDateFormat.get()?.format(Date(millis)) ?: "Thu, 01 Jan 1970 00:00:00 GMT"
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun escapeHtml(s: String): String = escapeXml(s)

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var prevCr = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("ISO-8859-1")
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val end = if (prevCr && bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                    bytes.size - 1
                } else {
                    bytes.size
                }
                return String(bytes, 0, end, StandardCharsets.ISO_8859_1)
            }
            if (baos.size() >= MAX_LINE_BYTES) return null
            prevCr = (b == '\r'.code)
            baos.write(b)
        }
    }

    private fun readLineBytes(input: InputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toByteArray()
            if (b == '\n'.code) {
                val raw = baos.toByteArray()
                return if (raw.isNotEmpty() && raw.last() == '\r'.code.toByte()) {
                    raw.copyOfRange(0, raw.size - 1)
                } else {
                    raw
                }
            }
            if (baos.size() >= MAX_LINE_BYTES) return null
            baos.write(b)
        }
    }

    private fun ByteArray.startsWithAscii(prefix: String): Boolean {
        val p = prefix.toByteArray(StandardCharsets.US_ASCII)
        if (this.size < p.size) return false
        for (i in p.indices) {
            if (this[i] != p[i]) return false
        }
        return true
    }

    private fun drainSmallBody(input: InputStream, headers: Map<String, String>) {
        val len = headers["content-length"]?.toLongOrNull() ?: 0L
        if (len in 1..65536) {
            skipFully(input, len)
        }
    }

    private fun readBytesFixed(input: InputStream, size: Int): ByteArray {
        val out = ByteArray(size)
        var off = 0
        while (off < size) {
            val r = input.read(out, off, size - off)
            if (r <= 0) break
            off += r
        }
        return if (off == size) out else out.copyOf(off)
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val buf = ByteArray(8192)
        while (remaining > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (r <= 0) break
            remaining -= r
        }
    }

    /** 读取超过上限时抛出 IOException；写路径捕获后回滚半截文件并返回 413 */
    private class CappedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long
    ) : InputStream() {
        private var count = 0L
        private var eofChecked = false

        override fun read(): Int {
            if (count >= maxBytes) {
                if (eofChecked) return -1
                eofChecked = true
                val extra = delegate.read()
                if (extra < 0) return -1
                throw IOException("上传内容超过大小限制")
            }
            val b = delegate.read()
            if (b >= 0) count++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (count >= maxBytes) {
                if (eofChecked) return -1
                eofChecked = true
                val extra = delegate.read()
                if (extra < 0) return -1
                throw IOException("上传内容超过大小限制")
            }
            eofChecked = false
            val toRead = minOf(len.toLong(), maxBytes - count).toInt()
            val r = delegate.read(b, off, toRead)
            if (r > 0) count += r
            return r
        }
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0) return -1
            val b = delegate.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val r = delegate.read(b, off, toRead)
            if (r > 0) remaining -= r
            return r
        }
    }

    private class ChunkedInputStream(private val delegate: InputStream) : InputStream() {
        private var chunkRemaining = 0L
        private var eof = false

        override fun read(): Int {
            val single = ByteArray(1)
            val r = read(single, 0, 1)
            return if (r == -1) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (eof) return -1
            if (chunkRemaining == 0L) {
                val sizeLine = readLine() ?: return -1
                val hex = sizeLine.substringBefore(';').trim()
                chunkRemaining = hex.toLongOrNull(16) ?: throw EOFException("Invalid chunk size")
                if (chunkRemaining == 0L) {
                    eof = true
                    readLine()
                    return -1
                }
            }
            val r = delegate.read(b, off, minOf(len.toLong(), chunkRemaining).toInt())
            if (r <= 0) {
                eof = true
                return -1
            }
            chunkRemaining -= r
            if (chunkRemaining == 0L) {
                readLine()
            }
            return r
        }

        private fun readLine(): String? {
            val baos = ByteArrayOutputStream()
            while (true) {
                val ch = delegate.read()
                if (ch == -1) return if (baos.size() == 0) null else baos.toString("ISO-8859-1")
                if (ch == '\n'.code) {
                    val bytes = baos.toByteArray()
                    val end = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, end, StandardCharsets.ISO_8859_1)
                }
                baos.write(ch)
            }
        }
    }

    /**
     * 基于 64KB 滑动缓冲区 + 块级边界扫描的 Multipart Part 流，
     * 消除原先单字节 mark/reset 带来的高 CPU 开销，并将边界后未消费的字节精确归还 PushbackInputStream。
     */
    private class MultipartPartInputStream(
        private val pushback: PushbackInputStream,
        boundary: ByteArray
    ) : InputStream() {
        var wasFinalBoundary = false
            private set
        var isEnded = false
            private set

        private val fullMatch = ByteArray(2 + boundary.size).apply {
            this[0] = '\r'.code.toByte()
            this[1] = '\n'.code.toByte()
            System.arraycopy(boundary, 0, this, 2, boundary.size)
        }
        private val buf = ByteArray(65536)
        private var pos = 0
        private var limit = 0
        private var eof = false

        override fun read(): Int {
            val single = ByteArray(1)
            val r = read(single, 0, 1)
            return if (r == -1) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (isEnded) return -1
            if (len == 0) return 0

            while (true) {
                if (pos >= limit) {
                    if (eof) {
                        isEnded = true
                        return -1
                    }
                    refill()
                    if (pos >= limit && eof) {
                        isEnded = true
                        return -1
                    }
                }

                val matchIdx = findPattern(buf, pos, limit, fullMatch)
                if (matchIdx >= 0) {
                    if (matchIdx > pos) {
                        val available = minOf(len, matchIdx - pos)
                        System.arraycopy(buf, pos, b, off, available)
                        pos += available
                        return available
                    }
                    // 正好到达 boundary 起点
                    consumeBoundaryAndFinish(matchIdx)
                    return -1
                }

                val safeEnd = if (eof) {
                    limit
                } else {
                    maxOf(pos, limit - (fullMatch.size - 1))
                }
                if (safeEnd > pos) {
                    val toCopy = minOf(len, safeEnd - pos)
                    System.arraycopy(buf, pos, b, off, toCopy)
                    pos += toCopy
                    return toCopy
                }

                // 剩余字节数不足 fullMatch.size - 1，需要保留尾巴并继续填充
                if (eof) {
                    isEnded = true
                    return -1
                }
                refill()
            }
        }

        private fun refill() {
            val remaining = limit - pos
            if (remaining > 0 && pos > 0) {
                System.arraycopy(buf, pos, buf, 0, remaining)
            }
            pos = 0
            limit = remaining
            while (limit < buf.size) {
                val r = pushback.read(buf, limit, buf.size - limit)
                if (r == -1) {
                    eof = true
                    break
                }
                limit += r
                // 有足够数据能判断 boundary 时即可提前返回，降低小块延迟
                if (limit >= fullMatch.size + 4) break
            }
        }

        private fun consumeBoundaryAndFinish(matchIdx: Int) {
            var cursor = matchIdx + fullMatch.size
            // 确保后续至少还有换行符（或 '--\r\n'）
            fun ensureBytes(needed: Int): Boolean {
                while (limit - cursor < needed && !eof) {
                    val remaining = limit - cursor
                    if (remaining > 0 && cursor > 0) {
                        System.arraycopy(buf, cursor, buf, 0, remaining)
                    }
                    cursor = 0
                    limit = remaining
                    val r = pushback.read(buf, limit, buf.size - limit)
                    if (r == -1) {
                        eof = true
                        break
                    }
                    limit += r
                }
                return limit - cursor >= needed
            }

            if (ensureBytes(2) && buf[cursor] == '-'.code.toByte() && buf[cursor + 1] == '-'.code.toByte()) {
                wasFinalBoundary = true
                cursor += 2
            }

            // 消费到本行 \n 结束，并把后续 part 的数据推回 pushback
            while (true) {
                if (cursor >= limit) {
                    if (eof) break
                    cursor = 0
                    limit = 0
                    val r = pushback.read(buf, 0, buf.size)
                    if (r == -1) {
                        eof = true
                        break
                    }
                    limit = r
                }
                val ch = buf[cursor++]
                if (ch == '\n'.code.toByte()) {
                    if (cursor < limit) {
                        pushback.unread(buf, cursor, limit - cursor)
                    }
                    break
                }
            }
            isEnded = true
        }

        private fun findPattern(data: ByteArray, start: Int, end: Int, pattern: ByteArray): Int {
            val maxStart = end - pattern.size
            if (maxStart < start) return -1
            val first = pattern[0]
            val pLen = pattern.size
            var i = start
            while (i <= maxStart) {
                if (data[i] == first) {
                    var j = 1
                    while (j < pLen && data[i + j] == pattern[j]) {
                        j++
                    }
                    if (j == pLen) return i
                }
                i++
            }
            return -1
        }
    }
}
