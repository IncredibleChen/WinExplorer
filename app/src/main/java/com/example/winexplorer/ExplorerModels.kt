package com.example.winexplorer

import android.webkit.MimeTypeMap
import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SortColumn(val label: String) {
    NAME("名称"),
    DATE_MODIFIED("修改日期"),
    TYPE("类型"),
    SIZE("大小"),
    DATE_CREATED("创建日期"),
    AUTHOR("作者")
}

enum class SortOrder {
    ASCENDING,
    DESCENDING
}

enum class GroupByColumn(val label: String) {
    NONE("(无)"),
    NAME("名称"),
    DATE_MODIFIED("修改日期"),
    TYPE("类型"),
    SIZE("大小")
}

enum class ViewMode(val label: String) {
    EXTRA_LARGE_ICONS("超大图标"),
    LARGE_ICONS("大图标"),
    MEDIUM_ICONS("中图标"),
    SMALL_ICONS("小图标"),
    LIST("列表"),
    DETAILS("详细信息"),
    TILES("平铺"),
    CONTENT("内容")
}

enum class RightPaneMode {
    NONE,
    DETAILS,
    PREVIEW
}

/** 主界面标签页的轻量展示信息（完整状态由 ExplorerViewModel 持有） */
data class ExplorerTabUi(
    val id: String,
    val title: String,
    val path: String
)

enum class ClipboardMode {
    COPY,
    CUT
}

@Immutable
data class ClipboardState(
    val items: List<FileItemParcel> = emptyList(),
    val mode: ClipboardMode = ClipboardMode.COPY
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

enum class ShizukuConnectionState {
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    BINDING,
    CONNECTED
}

@Immutable
data class QuickAccessEntry(
    val label: String,
    val path: String,
    val iconKey: String
)

@Immutable
data class SmbConnectionConfig(
    val id: String,
    val displayName: String,
    val host: String,
    val port: Int = 445,
    val shareName: String,
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val isGuest: Boolean = false,
    val driveLetter: String = "Z:"
) {
    val rootSmbPath: String
        get() = "${ExplorerUiState.SMB_PREFIX}$id/${shareName.trim('/')}"

    val uncDisplay: String
        get() = "\\\\$host\\${shareName.trim('/')}"
}

@Immutable
data class WebDavConnectionConfig(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val username: String = "",
    val password: String = ""
) {
    /** 该连接对应的 WebDAV 路径命名空间根 */
    val rootPath: String
        get() = "${ExplorerUiState.WEBDAV_PREFIX}$id"
}

@Immutable
data class DiscoveredNetworkHost(
    val ip: String,
    val hostname: String,
    val smbOpen: Boolean,
    val httpSharePort: Int? = null
)

@Immutable
data class LanShareStatus(
    val isRunning: Boolean = false,
    val shareName: String = "手机共享",
    val sharedPath: String = "",
    val selectedItemPaths: List<String> = emptyList(),
    val port: Int = 5280,
    val allowWrite: Boolean = false,
    val requirePassword: Boolean = false,
    val username: String = "win",
    val password: String = "",
    val urls: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val isSelectedItemsMode: Boolean
        get() = selectedItemPaths.isNotEmpty()
}

@Immutable
data class ExplorerUiState(
    val currentPath: String = DEFAULT_ROOT_PATH,
    val items: List<FileItemParcel> = emptyList(),
    val storageVolumes: List<StorageVolumeParcel> = emptyList(),
    val smbConnections: List<SmbConnectionConfig> = emptyList(),
    val discoveredHosts: List<DiscoveredNetworkHost> = emptyList(),
    val isScanningNetwork: Boolean = false,
    val lanShareStatus: LanShareStatus = LanShareStatus(),
    val selectedPaths: Set<String> = emptySet(),
    val lastSelectedAnchorPath: String? = null,
    val sortColumn: SortColumn = SortColumn.NAME,
    val sortOrder: SortOrder = SortOrder.ASCENDING,
    val groupBy: GroupByColumn = GroupByColumn.NONE,
    val viewMode: ViewMode = ViewMode.DETAILS,
    val rightPaneMode: RightPaneMode = RightPaneMode.NONE,
    val isSidebarVisible: Boolean = true,
    val isCompactView: Boolean = false,
    val showItemCheckBoxes: Boolean = false,
    val showFileExtensions: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val folderOptions: FolderOptionsState = FolderOptionsState(),
    val contentMatches: Set<String> = emptySet(),
    val recentFolders: List<String> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val clipboard: ClipboardState = ClipboardState(),
    val shizukuState: ShizukuConnectionState = ShizukuConnectionState.NOT_RUNNING,
    val hasAllFilesAccess: Boolean = false,
    val serverUid: Int = -1,
    val backStack: List<String> = emptyList(),
    val forwardStack: List<String> = emptyList(),
    val webDavConnections: List<WebDavConnectionConfig> = emptyList()
) {
    companion object {
        const val THIS_PC_PATH = "winexplorer://this_pc"
        const val NETWORK_PATH = "winexplorer://network"
        const val SMB_PREFIX = "smb://"
        const val WEBDAV_PREFIX = "webdav://"
        const val DEFAULT_ROOT_PATH = "/storage/emulated/0"

        val defaultQuickAccess = listOf(
            QuickAccessEntry("此电脑", THIS_PC_PATH, "this_pc"),
            QuickAccessEntry("内部存储", "/storage/emulated/0", "home"),
            QuickAccessEntry("Android/data", "/storage/emulated/0/Android/data", "android_data"),
            QuickAccessEntry("Android/obb", "/storage/emulated/0/Android/obb", "android_obb"),
            QuickAccessEntry("下载", "/storage/emulated/0/Download", "download"),
            QuickAccessEntry("图片", "/storage/emulated/0/Pictures", "pictures"),
            QuickAccessEntry("文档", "/storage/emulated/0/Documents", "documents"),
            QuickAccessEntry("根目录 (/)", "/", "root")
        )
    }

    val isThisPc: Boolean
        get() = currentPath == THIS_PC_PATH

    val isNetwork: Boolean
        get() = currentPath == NETWORK_PATH

    val isSmbPath: Boolean
        get() = currentPath.startsWith(SMB_PREFIX)

    val isWebDavPath: Boolean
        get() = currentPath.startsWith(WEBDAV_PREFIX)

    /** 所有网络/远程路径（SMB 与 WebDAV），用于禁止本地文件操作与隐藏共享等 */
    val isRemotePath: Boolean
        get() = isSmbPath || isWebDavPath

    val isVirtualRoot: Boolean
        get() = isThisPc || isNetwork

    /**
     * 当前目录的可见项目（过滤 + 排序）。
     * 每个 UiState 实例只计算一次并缓存，避免点击 / 快捷键 / 选中计算时反复 O(n log n) 排序。
     */
    private val visibleItemsCache: Lazy<List<FileItemParcel>> = lazy(LazyThreadSafetyMode.NONE) {
        computeVisibleItems()
    }

    val visibleItems: List<FileItemParcel>
        get() = visibleItemsCache.value

    val selectedItems: List<FileItemParcel>
        get() = visibleItems.filter { it.path in selectedPaths }

    private fun computeVisibleItems(): List<FileItemParcel> {
        val trimmedQuery = searchQuery.trim()
        val hasQuery = trimmedQuery.isNotEmpty()
        val filtered = if (!hasQuery) {
            if (showHiddenFiles) items else items.filter { !it.isHidden }
        } else {
            val includeHidden = showHiddenFiles || folderOptions.searchIncludeHidden
            items.filter { item ->
                if (item.isHidden && !includeHidden) return@filter false
                val nameMatch = item.name.contains(trimmedQuery, ignoreCase = true)
                val contentMatch = contentMatches.isNotEmpty() && item.path in contentMatches
                nameMatch || contentMatch
            }
        }
        return sortFileItems(filtered, sortColumn, sortOrder)
    }
}

fun FileItemParcel.displayName(showExtensions: Boolean): String {
    if (isDirectory || showExtensions) return name
    val dotIdx = name.lastIndexOf('.')
    return if (dotIdx > 0) name.substring(0, dotIdx) else name
}

fun sortFileItems(
    items: List<FileItemParcel>,
    column: SortColumn,
    order: SortOrder
): List<FileItemParcel> {
    if (items.size <= 1) return items
    if (column == SortColumn.TYPE) {
        val sign = if (order == SortOrder.ASCENDING) 1 else -1
        return items
            .map { it to describeFileType(it) }
            .sortedWith { (a, typeA), (b, typeB) ->
                if (a.isDirectory != b.isDirectory) {
                    return@sortedWith if (a.isDirectory) -1 else 1
                }
                val raw = typeA.compareTo(typeB, ignoreCase = true) * sign
                if (raw != 0) raw else a.name.compareTo(b.name, ignoreCase = true)
            }
            .map { it.first }
    }
    val comparator = Comparator<FileItemParcel> { a, b ->
        if (a.isDirectory != b.isDirectory) {
            return@Comparator if (a.isDirectory) -1 else 1
        }
        val raw = when (column) {
            SortColumn.NAME -> a.name.compareTo(b.name, ignoreCase = true)
            SortColumn.DATE_MODIFIED -> a.lastModified.compareTo(b.lastModified)
            SortColumn.SIZE -> a.size.compareTo(b.size)
            SortColumn.DATE_CREATED -> a.createdDate.compareTo(b.createdDate)
            SortColumn.AUTHOR -> a.author.compareTo(b.author, ignoreCase = true)
            SortColumn.TYPE -> 0
        }
        val ordered = if (order == SortOrder.ASCENDING) raw else -raw
        if (ordered != 0) ordered else a.name.compareTo(b.name, ignoreCase = true)
    }
    return items.sortedWith(comparator)
}

fun groupFileItems(
    items: List<FileItemParcel>,
    groupBy: GroupByColumn
): List<Pair<String, List<FileItemParcel>>> {
    if (groupBy == GroupByColumn.NONE) return listOf("" to items)
    val now = System.currentTimeMillis()
    val dayMillis = 24L * 60 * 60 * 1000
    val grouped = items.groupBy { item ->
        when (groupBy) {
            GroupByColumn.NAME -> {
                val ch = item.name.firstOrNull()?.uppercaseChar() ?: '#'
                when (ch) {
                    in '0'..'9' -> "0 - 9"
                    in 'A'..'H' -> "A - H"
                    in 'I'..'P' -> "I - P"
                    in 'Q'..'Z' -> "Q - Z"
                    else -> "其他"
                }
            }
            GroupByColumn.DATE_MODIFIED -> {
                val diff = now - item.lastModified
                when {
                    item.lastModified <= 0L -> "未知日期"
                    diff < dayMillis -> "今天"
                    diff < 7 * dayMillis -> "本周"
                    diff < 30 * dayMillis -> "本月"
                    else -> "更早"
                }
            }
            GroupByColumn.TYPE -> describeFileType(item)
            GroupByColumn.SIZE -> {
                if (item.isDirectory) "文件夹"
                else when {
                    item.size == 0L -> "空 (0 KB)"
                    item.size < 1024 * 1024 -> "小 (< 1 MB)"
                    item.size < 50 * 1024 * 1024 -> "中 (1 - 50 MB)"
                    else -> "大 (> 50 MB)"
                }
            }
            else -> ""
        }
    }
    return grouped.entries.map { it.key to it.value }
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 0) return "-"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.1f GB", gb)
}

private val dateFormatThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
}

fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return "-"
    return dateFormatThreadLocal.get()?.format(Date(millis)) ?: "-"
}

fun describeFileType(item: FileItemParcel): String {
    if (item.isDirectory) return "文件夹"
    return when (item.extension) {
        "" -> "文件"
        "apk" -> "APK 安装包"
        "doc", "docx", "docm", "dot", "dotx", "rtf" -> "Microsoft Word 文档"
        "xls", "xlsx", "xlsm", "xlt", "xltx", "csv" -> "Microsoft Excel 工作表"
        "ppt", "pptx", "pptm", "pps", "ppsx", "potx" -> "Microsoft PowerPoint 演示文稿"
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "${item.extension.uppercase()} 图像"
        "mp4", "mkv", "mov", "avi", "webm" -> "${item.extension.uppercase()} 视频"
        "mp3", "flac", "wav", "ogg", "m4a", "aac" -> "${item.extension.uppercase()} 音频"
        "zip", "rar", "7z", "tar", "gz", "xz" -> "${item.extension.uppercase()} 压缩包"
        "txt", "log", "md", "ini", "cfg", "conf" -> "文本文档"
        "json", "xml", "yaml", "yml", "kt", "java", "py", "js", "html", "css" -> "${item.extension.uppercase()} 文件"
        "pdf" -> "PDF 文档"
        else -> "${item.extension.uppercase()} 文件"
    }
}

fun guessMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty()) return "*/*"
    return when (ext) {
        "apk" -> "application/vnd.android.package-archive"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "json" -> "application/json"
        "md", "log", "ini", "cfg", "conf", "kt", "java", "py", "yaml", "yml" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}
