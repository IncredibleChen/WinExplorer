package com.example.winexplorer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.system.Os
import android.webkit.MimeTypeMap
import androidx.core.content.edit
import androidx.core.net.toUri
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * 通过 Android Storage Access Framework (SAF / ExternalStorageProvider) 读写外置 USB / TF 存储卷。
 * 用于在 Shell (UID 2000) 无法访问 /mnt/media_rw 或系统未暴露可读 FUSE 挂载点时作为统一兜底。
 */
class SafVolumeManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "winexplorer_saf_grants"
        private const val KEY_VOLUME_GRANTS = "volume_tree_uris"
        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val pathToDocIdCache = ConcurrentHashMap<String, String>()
    private val volumePrefixToId = ConcurrentHashMap<String, String>()

    fun registerKnownVolumes(volumes: List<StorageVolumeParcel>) {
        volumes.forEach { vol ->
            if (!vol.isPrimary && vol.id.isNotBlank() && vol.path.isNotBlank()) {
                volumePrefixToId[vol.path.trimEnd('/')] = vol.id
            }
        }
    }

    fun extractVolumeId(path: String): String? {
        return parseVolumeAndRelative(path)?.first
    }

    fun hasGrantForPath(path: String): Boolean {
        val parsed = parseVolumeAndRelative(path) ?: return false
        return getValidTreeUri(parsed.first) != null
    }

    fun hasGrantForVolume(volumeId: String): Boolean {
        return getValidTreeUri(volumeId) != null
    }

    fun saveGrantedTreeUri(treeUri: Uri, preferredVolumeId: String? = null): String? {
        val resolver = context.contentResolver
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, rwFlags)
        } catch (_: Exception) {
            try {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }

        val treeDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            null
        }
        val docVolumeId = treeDocId?.substringBefore(':')?.takeIf { it.isNotBlank() }
        val volumeId = docVolumeId ?: preferredVolumeId?.takeIf { it.isNotBlank() } ?: return null

        val map = loadGrantsMap().toMutableMap()
        map[volumeId] = treeUri.toString()
        if (!preferredVolumeId.isNullOrBlank() && preferredVolumeId != volumeId) {
            map[preferredVolumeId] = treeUri.toString()
        }
        saveGrantsMap(map)
        pathToDocIdCache.clear()
        return volumeId
    }

    fun buildOpenDocumentTreeIntent(pathOrVolumeId: String): Intent {
        val volumeId = extractVolumeId(pathOrVolumeId) ?: pathOrVolumeId.takeIf { !it.contains('/') }
        val sm = context.getSystemService(StorageManager::class.java)
        val matchedVolume = sm?.storageVolumes?.firstOrNull { vol ->
            if (vol.isPrimary) return@firstOrNull false
            val volDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                vol.directory?.absolutePath?.trimEnd('/')
            } else {
                null
            }
            val normInput = pathOrVolumeId.trimEnd('/')
            (volumeId != null && vol.uuid.equals(volumeId, ignoreCase = true)) ||
                (volDir != null && (normInput == volDir || normInput.startsWith("$volDir/")))
        }

        if (matchedVolume != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return matchedVolume.createOpenDocumentTreeIntent()
        }

        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            if (!volumeId.isNullOrBlank()) {
                val initialUri = DocumentsContract.buildDocumentUri(
                    EXTERNAL_STORAGE_AUTHORITY,
                    "$volumeId:"
                )
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            }
        }
    }

    fun resolveRootCapacity(volumeId: String): Pair<Long, Long>? {
        if (volumeId.isBlank()) return null
        val treeUri = getValidTreeUri(volumeId) ?: return null
        val authority = treeUri.authority ?: EXTERNAL_STORAGE_AUTHORITY
        try {
            val rootsUri = DocumentsContract.buildRootsUri(authority)
            context.contentResolver.query(
                rootsUri,
                arrayOf(
                    DocumentsContract.Root.COLUMN_ROOT_ID,
                    DocumentsContract.Root.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Root.COLUMN_CAPACITY_BYTES,
                    DocumentsContract.Root.COLUMN_AVAILABLE_BYTES
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_ROOT_ID)
                val docIdx = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_DOCUMENT_ID)
                val capIdx = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_CAPACITY_BYTES)
                val availIdx = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_AVAILABLE_BYTES)
                while (cursor.moveToNext()) {
                    val rootId = if (idIdx >= 0) cursor.getString(idIdx) else null
                    val docId = if (docIdx >= 0) cursor.getString(docIdx) else null
                    val rootMatched = rootId?.trimEnd(':').equals(volumeId, ignoreCase = true)
                    val docMatched = docId?.substringBefore(':')?.trim().equals(volumeId, ignoreCase = true)
                    if (rootMatched || docMatched) {
                        val cap = if (capIdx >= 0 && !cursor.isNull(capIdx)) cursor.getLong(capIdx) else -1L
                        val avail = if (availIdx >= 0 && !cursor.isNull(availIdx)) cursor.getLong(availIdx) else -1L
                        if (cap > 0L && avail in 0L..cap) {
                            return cap to avail
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return queryStatVfsViaTree(treeUri)
    }

    /**
     * ExternalStorageProvider 未在 roots 中提供容量列时的兜底：对树内任意可打开的描述符做 fstatvfs。
     * 目录本身通常不可 open；依次尝试树根、子目录（部分 provider 允许）与普通文件，
     * 保证根目录只有文件夹（无文件）的 U 盘也能测出容量。
     */
    private fun queryStatVfsViaTree(treeUri: Uri): Pair<Long, Long>? {
        val treeDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return null
        }
        statVfsOfDocument(treeUri, treeDocId)?.let { return it }

        val queue = ArrayDeque<String>()
        queue.add(treeDocId)
        var scannedDirs = 0
        while (queue.isNotEmpty() && scannedDirs < 24) {
            val dirId = queue.removeFirst()
            scannedDirs++
            val children = try {
                listChildrenRaw(treeUri, dirId)
            } catch (_: Exception) {
                emptyList()
            }
            for (child in children) {
                if (!child.isDir) {
                    statVfsOfDocument(treeUri, child.docId)?.let { return it }
                } else if (queue.size < 64) {
                    statVfsOfDocument(treeUri, child.docId)?.let { return it }
                    queue.add(child.docId)
                }
            }
        }
        return null
    }

    private fun statVfsOfDocument(treeUri: Uri, docId: String): Pair<Long, Long>? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            context.contentResolver.openFileDescriptor(docUri, "r")?.use { pfd ->
                val st = Os.fstatvfs(pfd.fileDescriptor)
                val frSize = if (st.f_frsize > 0L) st.f_frsize else st.f_bsize
                val total = st.f_blocks * frSize
                val avail = st.f_bavail * frSize
                if (total > 0L && avail in 0L..total) total to avail else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun listDirectory(path: String): Result<List<FileItemParcel>> {
        val (volumeId, relSegments) = parseVolumeAndRelative(path)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val dirDocId = resolveDocId(treeUri, path, relSegments)
            ?: return Result.failure(IllegalStateException("目录不存在或无权访问: $path"))

        val basePath = path.trimEnd('/')
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        return try {
            val result = ArrayList<FileItemParcel>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val childDocId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (!isDir && sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        cursor.getLong(sizeIdx)
                    } else {
                        0L
                    }
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                        cursor.getLong(modIdx)
                    } else {
                        0L
                    }
                    val childPath = "$basePath/$name"
                    pathToDocIdCache[childPath] = childDocId
                    result.add(
                        FileItemParcel(
                            name = name,
                            path = childPath,
                            isDirectory = isDir,
                            size = size,
                            lastModified = modified,
                            isHidden = name.startsWith(".")
                        )
                    )
                }
            } ?: return Result.failure(IllegalStateException("无法查询 SAF 目录: $path"))
            Result.success(result)
        } catch (se: SecurityException) {
            removeGrant(volumeId)
            Result.failure(se)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun statFile(path: String): FileItemParcel? {
        val (volumeId, relSegments) = parseVolumeAndRelative(path) ?: return null
        val treeUri = getValidTreeUri(volumeId) ?: return null
        val docId = resolveDocId(treeUri, path, relSegments) ?: return null
        return statDocument(treeUri, docId, path.trimEnd('/'))
    }

    fun getDocumentUriForPath(path: String): Uri? {
        val (volumeId, relSegments) = parseVolumeAndRelative(path) ?: return null
        val treeUri = getValidTreeUri(volumeId) ?: return null
        val docId = resolveDocId(treeUri, path, relSegments) ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    }

    fun openReadStream(path: String): Result<InputStream> {
        val (volumeId, relSegments) = parseVolumeAndRelative(path)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val docId = resolveDocId(treeUri, path, relSegments)
            ?: return Result.failure(IllegalStateException("文件不存在: $path"))
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            val stream = context.contentResolver.openInputStream(docUri)
                ?: return Result.failure(IllegalStateException("无法打开读取流: $path"))
            Result.success(stream)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun writeStream(
        destDirPath: String,
        fileName: String,
        input: InputStream,
        overwrite: Boolean
    ): Result<FileItemParcel> {
        val cleanName = fileName.trim().replace('/', '_')
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("文件名非法"))
        }
        val (volumeId, relSegments) = parseVolumeAndRelative(destDirPath)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val parentDocId = resolveDocId(treeUri, destDirPath, relSegments)
            ?: return Result.failure(IllegalStateException("目标目录不存在: $destDirPath"))

        return try {
            val existingChildren = listChildrenRaw(treeUri, parentDocId)
            val existing = existingChildren.firstOrNull { it.name == cleanName }
            val targetName: String
            val targetDocUri: Uri

            if (existing != null && overwrite) {
                targetName = cleanName
                targetDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.docId)
            } else {
                targetName = if (existing == null) {
                    cleanName
                } else {
                    val names = existingChildren.map { it.name }.toSet()
                    val dot = cleanName.lastIndexOf('.')
                    val stem = if (dot > 0) cleanName.substring(0, dot) else cleanName
                    val ext = if (dot > 0) cleanName.substring(dot) else ""
                    var idx = 1
                    var candidate = "$stem ($idx)$ext"
                    while (candidate in names) {
                        idx++
                        candidate = "$stem ($idx)$ext"
                    }
                    candidate
                }
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val mime = guessMimeType(targetName)
                targetDocUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    mime,
                    targetName
                ) ?: return Result.failure(IllegalStateException("无法在 SAF 卷创建文件: $targetName"))
            }

            context.contentResolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                input.copyTo(out, bufferSize = 64 * 1024)
                out.flush()
            } ?: return Result.failure(IllegalStateException("无法打开写入流: $targetName"))

            val targetDocId = DocumentsContract.getDocumentId(targetDocUri)
            val targetPath = "${destDirPath.trimEnd('/')}/$targetName"
            pathToDocIdCache[targetPath] = targetDocId
            val stat = statDocument(treeUri, targetDocId, targetPath) ?: FileItemParcel(
                name = targetName,
                path = targetPath,
                isDirectory = false,
                size = 0L,
                lastModified = System.currentTimeMillis(),
                isHidden = targetName.startsWith("."),
                createdDate = System.currentTimeMillis()
            )
            Result.success(stat)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun createDirectory(parentPath: String, name: String): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("文件夹名称非法"))
        }
        val (volumeId, relSegments) = parseVolumeAndRelative(parentPath)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val parentDocId = resolveDocId(treeUri, parentPath, relSegments)
            ?: return Result.failure(IllegalStateException("父目录不存在: $parentPath"))

        return try {
            val existing = listChildrenRaw(treeUri, parentDocId).any { it.name == cleanName }
            if (existing) {
                return Result.failure(IllegalStateException("文件夹 \"$cleanName\" 已存在"))
            }
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                cleanName
            ) ?: return Result.failure(IllegalStateException("创建文件夹失败"))
            pathToDocIdCache["${parentPath.trimEnd('/')}/$cleanName"] = DocumentsContract.getDocumentId(created)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun createFile(parentPath: String, name: String): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("文件名非法"))
        }
        val (volumeId, relSegments) = parseVolumeAndRelative(parentPath)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val parentDocId = resolveDocId(treeUri, parentPath, relSegments)
            ?: return Result.failure(IllegalStateException("父目录不存在: $parentPath"))

        return try {
            val existing = listChildrenRaw(treeUri, parentDocId).any { it.name == cleanName }
            if (existing) {
                return Result.failure(IllegalStateException("文件 \"$cleanName\" 已存在"))
            }
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                guessMimeType(cleanName),
                cleanName
            ) ?: return Result.failure(IllegalStateException("创建文件失败"))
            pathToDocIdCache["${parentPath.trimEnd('/')}/$cleanName"] = DocumentsContract.getDocumentId(created)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renameFile(path: String, newName: String): Result<Unit> {
        val cleanName = newName.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("文件名非法"))
        }
        val (volumeId, relSegments) = parseVolumeAndRelative(path)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val docId = resolveDocId(treeUri, path, relSegments)
            ?: return Result.failure(IllegalStateException("文件不存在: $path"))

        return try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val renamedUri = DocumentsContract.renameDocument(context.contentResolver, docUri, cleanName)
                ?: return Result.failure(IllegalStateException("重命名失败"))
            invalidatePrefix(path)
            val parent = path.trimEnd('/').substringBeforeLast('/', "")
            if (parent.isNotEmpty()) {
                pathToDocIdCache["$parent/$cleanName"] = DocumentsContract.getDocumentId(renamedUri)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteFile(path: String): Result<Unit> {
        val (volumeId, relSegments) = parseVolumeAndRelative(path)
            ?: return Result.failure(IllegalArgumentException("非外置存储卷路径"))
        val treeUri = getValidTreeUri(volumeId)
            ?: return Result.failure(IllegalStateException("未授权 SAF 访问此存储卷"))
        val docId = resolveDocId(treeUri, path, relSegments)
            ?: return Result.failure(IllegalStateException("目标不存在: $path"))

        return try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val ok = DocumentsContract.deleteDocument(context.contentResolver, docUri)
            invalidatePrefix(path)
            if (ok) Result.success(Unit)
            else Result.failure(IllegalStateException("删除失败"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class RawDocChild(val docId: String, val name: String, val isDir: Boolean)

    private fun listChildrenRaw(treeUri: Uri, parentDocId: String): List<RawDocChild> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val out = ArrayList<RawDocChild>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                val isDir = cursor.getString(mimeIdx) == DocumentsContract.Document.MIME_TYPE_DIR
                out.add(RawDocChild(id, name, isDir))
            }
        }
        return out
    }

    private fun statDocument(treeUri: Uri, docId: String, path: String): FileItemParcel? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            context.contentResolver.query(
                docUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val name = cursor.getString(0) ?: path.substringAfterLast('/')
                val mime = cursor.getString(1) ?: ""
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val size = if (!isDir && !cursor.isNull(2)) cursor.getLong(2) else 0L
                val modified = if (!cursor.isNull(3)) cursor.getLong(3) else 0L
                FileItemParcel(
                    name = name,
                    path = path,
                    isDirectory = isDir,
                    size = size,
                    lastModified = modified,
                    isHidden = name.startsWith(".")
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveDocId(
        treeUri: Uri,
        fullPath: String,
        relSegments: List<String>
    ): String? {
        val normPath = fullPath.trimEnd('/')
        pathToDocIdCache[normPath]?.let { cached ->
            if (documentExists(treeUri, cached)) return cached
            pathToDocIdCache.remove(normPath)
        }

        val treeDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return null
        }

        if (relSegments.isEmpty()) {
            pathToDocIdCache[normPath] = treeDocId
            return treeDocId
        }

        // 快速路径：ExternalStorageProvider 默认 docId 格式为 "<uuid>:<relPath>"
        if (treeUri.authority == EXTERNAL_STORAGE_AUTHORITY && treeDocId.endsWith(':')) {
            val directDocId = "$treeDocId${relSegments.joinToString("/")}"
            if (documentExists(treeUri, directDocId)) {
                pathToDocIdCache[normPath] = directDocId
                return directDocId
            }
        }

        // 通用路径：逐级遍历子目录按名称定位
        var currentDocId = treeDocId
        for (segment in relSegments) {
            val child = listChildrenRaw(treeUri, currentDocId).firstOrNull { it.name == segment }
                ?: return null
            currentDocId = child.docId
        }
        pathToDocIdCache[normPath] = currentDocId
        return currentDocId
    }

    private fun documentExists(treeUri: Uri, docId: String): Boolean {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor -> cursor.moveToFirst() } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun parseVolumeAndRelative(path: String): Pair<String, List<String>>? {
        val norm = path.trimEnd('/')
        if (norm.isEmpty()) return null

        // 1. 先匹配已注册的 StorageVolumeParcel 根路径
        var matchedPrefix: String? = null
        var matchedId: String? = null
        for ((prefix, id) in volumePrefixToId) {
            if ((norm == prefix || norm.startsWith("$prefix/")) &&
                (matchedPrefix == null || prefix.length > matchedPrefix.length)
            ) {
                matchedPrefix = prefix
                matchedId = id
            }
        }
        if (matchedPrefix != null && matchedId != null) {
            val rel = norm.removePrefix(matchedPrefix).trim('/').split('/').filter { it.isNotEmpty() }
            return matchedId to rel
        }

        // 2. 标准 Android 外置存储挂载前缀解析
        val prefixes = listOf("/mnt/media_rw/", "/storage/", "/mnt/pass_through/0/", "/mnt/user/0/")
        for (prefix in prefixes) {
            if (norm.startsWith(prefix)) {
                val rest = norm.removePrefix(prefix)
                val parts = rest.split('/').filter { it.isNotEmpty() }
                val volId = parts.firstOrNull() ?: return null
                if (volId == "emulated" || volId == "self") return null
                return volId to parts.drop(1)
            }
        }
        return null
    }

    private fun getValidTreeUri(volumeId: String): Uri? {
        val map = loadGrantsMap()
        val raw = map.entries.firstOrNull { it.key.equals(volumeId, ignoreCase = true) }?.value
            ?: return null
        val uri = raw.toUri()
        val stillPersisted = try {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        } catch (_: Exception) {
            false
        }
        return if (stillPersisted) uri else null
    }

    private fun loadGrantsMap(): Map<String, String> {
        val raw = prefs.getString(KEY_VOLUME_GRANTS, null) ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        raw.lines().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx)
                val v = line.substring(idx + 1)
                if (k.isNotBlank() && v.isNotBlank()) {
                    result[k] = v
                }
            }
        }
        return result
    }

    private fun removeGrant(volumeId: String) {
        val map = loadGrantsMap().toMutableMap()
        val removed = map.keys.filter { it.equals(volumeId, ignoreCase = true) }
        if (removed.isNotEmpty()) {
            removed.forEach { map.remove(it) }
            saveGrantsMap(map)
        }
        pathToDocIdCache.clear()
    }

    private fun saveGrantsMap(map: Map<String, String>) {
        val encoded = map.entries.joinToString("\n") { "${it.key}=${it.value}" }
        prefs.edit { putString(KEY_VOLUME_GRANTS, encoded) }
    }

    private fun invalidatePrefix(path: String) {
        val norm = path.trimEnd('/')
        pathToDocIdCache.keys.removeIf { key ->
            key == norm || key.startsWith("$norm/")
        }
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
