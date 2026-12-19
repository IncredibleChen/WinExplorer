package com.example.winexplorer

/** 空间分析的占用类别（按扩展名归类） */
enum class SpaceCategory(val label: String) {
    IMAGES("图片"),
    VIDEO("视频"),
    AUDIO("音频"),
    DOCUMENTS("文档"),
    ARCHIVES("压缩包"),
    APPS("安装包"),
    CODE("代码 / 文本"),
    OTHER("其他")
}

/** 扫描到的一个文件条目（仅保留空间分析需要的字段，降低内存占用） */
data class SpaceFile(
    val path: String,
    val name: String,
    val size: Long,
    val category: SpaceCategory
) {
    val extension: String get() = name.substringAfterLast('.', "").lowercase()
}

data class SpaceCategoryUsage(
    val category: SpaceCategory,
    val bytes: Long,
    val count: Int,
    val fraction: Float
)

data class SpaceScanResult(
    val rootPath: String,
    val totalBytes: Long,
    val totalFiles: Int,
    val totalDirs: Int,
    val categories: List<SpaceCategoryUsage>,
    /** 占用最大的前 [MAX_LARGEST_FILES] 个文件 */
    val largestFiles: List<SpaceFile>,
    /** 全部文件（用于筛选/定位；已限制在扫描条目上限以内） */
    val allFiles: List<SpaceFile>
)

data class DuplicateGroup(
    val size: Long,
    val hash: String,
    val files: List<SpaceFile>
) {
    /** 每组保留一份后可释放的空间 */
    val reclaimableBytes: Long get() = size * (files.size - 1).coerceAtLeast(0)
    val totalBytes: Long get() = size * files.size
}

/**
 * 空间分析与重复文件查找的纯逻辑（不依赖 Android / 协程，可 JVM 单测）。
 */
object SpaceAnalysisLogic {

    const val MAX_LARGEST_FILES = 30

    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "raw", "dng", "tif", "tiff", "svg", "ico")
    private val VIDEO_EXT = setOf("mp4", "mkv", "mov", "avi", "3gp", "webm", "flv", "ts", "m4v", "wmv", "rmvb", "mpg", "mpeg")
    private val AUDIO_EXT = setOf("mp3", "flac", "wav", "aac", "ogg", "m4a", "wma", "amr", "ape", "opus", "mid", "midi")
    private val DOC_EXT = setOf("pdf", "doc", "docx", "docm", "xls", "xlsx", "xlsm", "ppt", "pptx", "pptm", "txt", "md", "rtf", "odt", "ods", "odp", "csv", "epub", "mobi", "azw3")
    private val ARCHIVE_EXT = setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz", "iso", "img", "zst", "lz4", "tgz", "tbz2")
    private val APP_EXT = setOf("apk", "apks", "xapk", "apkm", "exe", "msi", "dmg", "deb", "rpm", "ipa")
    private val CODE_EXT = setOf(
        "kt", "kts", "java", "js", "jsx", "ts", "tsx", "py", "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs",
        "swift", "dart", "php", "rb", "lua", "sh", "bash", "zsh", "bat", "cmd", "ps1", "xml", "html", "htm",
        "css", "scss", "json", "jsonc", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "sql",
        "gradle", "pro", "log", "vue", "svelte"
    )

    fun categoryFor(fileName: String): SpaceCategory {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext in IMAGE_EXT -> SpaceCategory.IMAGES
            ext in VIDEO_EXT -> SpaceCategory.VIDEO
            ext in AUDIO_EXT -> SpaceCategory.AUDIO
            ext in DOC_EXT -> SpaceCategory.DOCUMENTS
            ext in ARCHIVE_EXT -> SpaceCategory.ARCHIVES
            ext in APP_EXT -> SpaceCategory.APPS
            ext in CODE_EXT -> SpaceCategory.CODE
            else -> SpaceCategory.OTHER
        }
    }

    fun toSpaceFile(path: String, name: String, size: Long): SpaceFile =
        SpaceFile(path = path, name = name, size = size.coerceAtLeast(0L), category = categoryFor(name))

    /** 聚合分类占用、Top N 最大文件与总量 */
    fun buildResult(
        rootPath: String,
        files: List<SpaceFile>,
        dirCount: Int
    ): SpaceScanResult {
        val totalBytes = files.sumOf { it.size }
        val byCategory = files.groupBy { it.category }
        val categories = byCategory.map { (category, list) ->
            val bytes = list.sumOf { it.size }
            SpaceCategoryUsage(
                category = category,
                bytes = bytes,
                count = list.size,
                fraction = if (totalBytes > 0L) (bytes.toDouble() / totalBytes.toDouble()).toFloat() else 0f
            )
        }.sortedWith(compareByDescending<SpaceCategoryUsage> { it.bytes }.thenBy { it.category.ordinal })
        val largest = files.sortedWith(compareByDescending<SpaceFile> { it.size }.thenBy { it.path }).take(MAX_LARGEST_FILES)
        return SpaceScanResult(
            rootPath = rootPath,
            totalBytes = totalBytes,
            totalFiles = files.size,
            totalDirs = dirCount,
            categories = categories,
            largestFiles = largest,
            allFiles = files
        )
    }

    /** 按关键字（文件名 / 路径 / 扩展名 / 类别名）筛选文件 */
    fun filterFiles(files: List<SpaceFile>, query: String): List<SpaceFile> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return files
        return files.filter { f ->
            f.name.lowercase().contains(q) ||
                f.path.lowercase().contains(q) ||
                f.extension == q.removePrefix(".") ||
                f.category.label.lowercase().contains(q)
        }
    }

    /**
     * 重复文件候选：仅对大小相同（> 0）且数量 ≥ 2 的文件分组，后续再计算内容哈希确认，
     * 避免对所有文件做无意义的哈希计算。
     */
    fun duplicateCandidates(files: List<SpaceFile>): List<List<SpaceFile>> =
        files.filter { it.size > 0L }
            .groupBy { it.size }
            .values
            .filter { it.size >= 2 }
            .sortedByDescending { it.size * (it.size - 1) }

    /**
     * 结合哈希结果构建真正的重复文件组：大小 + 内容哈希均相同、数量 ≥ 2；
     * 组内按路径排序，结果按可释放空间从大到小。
     */
    fun buildDuplicateGroups(files: List<SpaceFile>, hashByPath: Map<String, String>): List<DuplicateGroup> {
        val grouped = LinkedHashMap<String, MutableList<SpaceFile>>()
        for (f in files) {
            val hash = hashByPath[f.path] ?: continue
            if (f.size <= 0L) continue
            grouped.getOrPut("${f.size}|$hash") { mutableListOf() }.add(f)
        }
        return grouped.values
            .filter { it.size >= 2 }
            .map { list ->
                val sorted = list.sortedBy { it.path }
                DuplicateGroup(size = sorted.first().size, hash = "", files = sorted)
            }
            .sortedWith(compareByDescending<DuplicateGroup> { it.reclaimableBytes }.thenBy { it.files.first().path })
    }

    /** 默认选择除每组第一个（保留项）之外的所有副本用于清理 */
    fun defaultSelectedDuplicatePaths(groups: List<DuplicateGroup>): Set<String> =
        groups.flatMapTo(LinkedHashSet()) { group -> group.files.drop(1).map { it.path } }

    fun formatPercent(fraction: Float): String {
        val pct = (fraction * 1000f).toInt() / 10f
        return if (pct % 1f == 0f) "${pct.toInt()}%" else "$pct%"
    }
}
