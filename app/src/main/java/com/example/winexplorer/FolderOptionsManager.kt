package com.example.winexplorer

import android.content.Context
import androidx.core.content.edit

enum class StartLocation(val label: String) {
    THIS_PC("此电脑"),
    QUICK_ACCESS("快速访问（内部存储）")
}

enum class ItemClickMode {
    DOUBLE,
    SINGLE
}

/**
 * Windows「文件夹选项」对应设置。
 */
data class FolderOptionsState(
    // 常规
    val startLocation: StartLocation = StartLocation.THIS_PC,
    val clickMode: ItemClickMode = ItemClickMode.DOUBLE,
    /** 浏览文件夹：true = 在不同窗口中打开不同的文件夹；false = 在同一窗口中打开每个文件夹 */
    val openFoldersInNewWindows: Boolean = false,
    val showRecentFiles: Boolean = true,
    val showCommonFolders: Boolean = true,
    // 查看
    val restoreLastFolder: Boolean = false,
    val compactView: Boolean = false,
    val showItemCheckBoxes: Boolean = false,
    val hideFileExtensions: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val showThisPc: Boolean = true,
    val showNetwork: Boolean = true,
    // 搜索
    val searchIncludeHidden: Boolean = true,
    val searchContent: Boolean = false,
    // 显示（4K 高分屏缩放 / 帧率上限）
    /** 帧率上限：0 = 跟随系统，30 / 60 / 90 / 120 / 144 Hz */
    val frameRateLimit: Int = 0,
    /** 界面缩放：0 = 自动（4K 优化），其余为手动目标分辨率档位（360 / 720 / 1080 / 1440(2K) / 2160(4K)） */
    val uiScaleMode: Int = 0
)

data class FolderViewDefaults(
    val viewMode: ViewMode = ViewMode.DETAILS,
    val sortColumn: SortColumn = SortColumn.NAME,
    val sortOrder: SortOrder = SortOrder.ASCENDING,
    val groupBy: GroupByColumn = GroupByColumn.NONE
)

/**
 * 「文件夹选项」与列布局的持久化存储。
 * SharedPreferences 文件名：winexplorer_folder_options / winexplorer_columns
 */
class FolderOptionsManager(context: Context) {

    private val prefs = context.getSharedPreferences("winexplorer_folder_options", Context.MODE_PRIVATE)

    fun load(): FolderOptionsState {
        val defaults = FolderOptionsState()
        return FolderOptionsState(
            startLocation = runCatching {
                StartLocation.valueOf(prefs.getString(KEY_START_LOCATION, defaults.startLocation.name)!!)
            }.getOrDefault(defaults.startLocation),
            clickMode = runCatching {
                ItemClickMode.valueOf(prefs.getString(KEY_CLICK_MODE, defaults.clickMode.name)!!)
            }.getOrDefault(defaults.clickMode),
            openFoldersInNewWindows = prefs.getBoolean(KEY_OPEN_FOLDERS_IN_NEW_WINDOWS, defaults.openFoldersInNewWindows),
            showRecentFiles = prefs.getBoolean(KEY_SHOW_RECENT_FILES, defaults.showRecentFiles),
            showCommonFolders = prefs.getBoolean(KEY_SHOW_COMMON_FOLDERS, defaults.showCommonFolders),
            restoreLastFolder = prefs.getBoolean(KEY_RESTORE_LAST_FOLDER, defaults.restoreLastFolder),
            compactView = prefs.getBoolean(KEY_COMPACT_VIEW, defaults.compactView),
            showItemCheckBoxes = prefs.getBoolean(KEY_SHOW_ITEM_CHECKBOXES, defaults.showItemCheckBoxes),
            hideFileExtensions = prefs.getBoolean(KEY_HIDE_FILE_EXTENSIONS, defaults.hideFileExtensions),
            showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN_FILES, defaults.showHiddenFiles),
            showThisPc = prefs.getBoolean(KEY_SHOW_THIS_PC, defaults.showThisPc),
            showNetwork = prefs.getBoolean(KEY_SHOW_NETWORK, defaults.showNetwork),
            searchIncludeHidden = prefs.getBoolean(KEY_SEARCH_INCLUDE_HIDDEN, defaults.searchIncludeHidden),
            searchContent = prefs.getBoolean(KEY_SEARCH_CONTENT, defaults.searchContent),
            frameRateLimit = DisplaySettingsLogic.normalizedFrameRate(
                prefs.getInt(KEY_FRAME_RATE_LIMIT, defaults.frameRateLimit)
            ),
            uiScaleMode = DisplaySettingsLogic.normalizedUiScale(
                prefs.getInt(KEY_UI_SCALE_MODE, defaults.uiScaleMode)
            )
        )
    }

    fun save(state: FolderOptionsState) {
        prefs.edit {
            putString(KEY_START_LOCATION, state.startLocation.name)
            putString(KEY_CLICK_MODE, state.clickMode.name)
            putBoolean(KEY_OPEN_FOLDERS_IN_NEW_WINDOWS, state.openFoldersInNewWindows)
            putBoolean(KEY_SHOW_RECENT_FILES, state.showRecentFiles)
            putBoolean(KEY_SHOW_COMMON_FOLDERS, state.showCommonFolders)
            putBoolean(KEY_RESTORE_LAST_FOLDER, state.restoreLastFolder)
            putBoolean(KEY_COMPACT_VIEW, state.compactView)
            putBoolean(KEY_SHOW_ITEM_CHECKBOXES, state.showItemCheckBoxes)
            putBoolean(KEY_HIDE_FILE_EXTENSIONS, state.hideFileExtensions)
            putBoolean(KEY_SHOW_HIDDEN_FILES, state.showHiddenFiles)
            putBoolean(KEY_SHOW_THIS_PC, state.showThisPc)
            putBoolean(KEY_SHOW_NETWORK, state.showNetwork)
            putBoolean(KEY_SEARCH_INCLUDE_HIDDEN, state.searchIncludeHidden)
            putBoolean(KEY_SEARCH_CONTENT, state.searchContent)
            putInt(KEY_FRAME_RATE_LIMIT, state.frameRateLimit)
            putInt(KEY_UI_SCALE_MODE, state.uiScaleMode)
        }
    }

    /** 「应用到文件夹」保存的文件夹视图默认值；未应用过时返回 null。 */
    fun loadViewDefaults(): FolderViewDefaults? {
        if (!prefs.getBoolean(KEY_VIEW_APPLIED, false)) return null
        val defaults = FolderViewDefaults()
        return FolderViewDefaults(
            viewMode = runCatching {
                ViewMode.valueOf(prefs.getString(KEY_VIEW_MODE, defaults.viewMode.name)!!)
            }.getOrDefault(defaults.viewMode),
            sortColumn = runCatching {
                SortColumn.valueOf(prefs.getString(KEY_SORT_COLUMN, defaults.sortColumn.name)!!)
            }.getOrDefault(defaults.sortColumn),
            sortOrder = runCatching {
                SortOrder.valueOf(prefs.getString(KEY_SORT_ORDER, defaults.sortOrder.name)!!)
            }.getOrDefault(defaults.sortOrder),
            groupBy = runCatching {
                GroupByColumn.valueOf(prefs.getString(KEY_GROUP_BY, defaults.groupBy.name)!!)
            }.getOrDefault(defaults.groupBy)
        )
    }

    fun saveViewDefaults(defaults: FolderViewDefaults) {
        prefs.edit {
            putBoolean(KEY_VIEW_APPLIED, true)
            putString(KEY_VIEW_MODE, defaults.viewMode.name)
            putString(KEY_SORT_COLUMN, defaults.sortColumn.name)
            putString(KEY_SORT_ORDER, defaults.sortOrder.name)
            putString(KEY_GROUP_BY, defaults.groupBy.name)
        }
    }

    fun clearViewDefaults() {
        prefs.edit {
            remove(KEY_VIEW_APPLIED)
            remove(KEY_VIEW_MODE)
            remove(KEY_SORT_COLUMN)
            remove(KEY_SORT_ORDER)
            remove(KEY_GROUP_BY)
        }
    }

    fun lastPath(): String? = prefs.getString(KEY_LAST_PATH, null)

    fun saveLastPath(path: String) {
        prefs.edit { putString(KEY_LAST_PATH, path) }
    }

    /** 最近访问过的文件夹（最新在前，最多 8 个）。 */
    fun recentFolders(): List<String> {
        val raw = prefs.getString(KEY_RECENT_FOLDERS, null) ?: return emptyList()
        return raw.split('\n').filter { it.isNotBlank() }
    }

    fun addRecentFolder(path: String) {
        val trimmed = path.trimEnd('/').ifEmpty { "/" }
        val next = (listOf(trimmed) + recentFolders().filter { it != trimmed }).take(MAX_RECENT)
        prefs.edit { putString(KEY_RECENT_FOLDERS, next.joinToString("\n")) }
    }

    /** 清除历史记录：最近访问列表与上次停留的文件夹。 */
    fun clearHistory() {
        prefs.edit {
            remove(KEY_RECENT_FOLDERS)
            remove(KEY_LAST_PATH)
        }
    }

    companion object {
        const val MAX_RECENT = 8
        private const val KEY_START_LOCATION = "start_location"
        private const val KEY_CLICK_MODE = "click_mode"
        private const val KEY_OPEN_FOLDERS_IN_NEW_WINDOWS = "open_folders_in_new_windows"
        private const val KEY_SHOW_RECENT_FILES = "show_recent_files"
        private const val KEY_SHOW_COMMON_FOLDERS = "show_common_folders"
        private const val KEY_RESTORE_LAST_FOLDER = "restore_last_folder"
        private const val KEY_COMPACT_VIEW = "compact_view"
        private const val KEY_SHOW_ITEM_CHECKBOXES = "show_item_checkboxes"
        private const val KEY_HIDE_FILE_EXTENSIONS = "hide_file_extensions"
        private const val KEY_SHOW_HIDDEN_FILES = "show_hidden_files"
        private const val KEY_SHOW_THIS_PC = "show_this_pc"
        private const val KEY_SHOW_NETWORK = "show_network"
        private const val KEY_SEARCH_INCLUDE_HIDDEN = "search_include_hidden"
        private const val KEY_SEARCH_CONTENT = "search_content"
        private const val KEY_FRAME_RATE_LIMIT = "frame_rate_limit"
        private const val KEY_UI_SCALE_MODE = "ui_scale_mode"
        private const val KEY_VIEW_APPLIED = "view_applied"
        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_SORT_COLUMN = "sort_column"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_GROUP_BY = "group_by"
        private const val KEY_LAST_PATH = "last_path"
        private const val KEY_RECENT_FOLDERS = "recent_folders"
    }
}

/**
 * 详细信息视图列宽与列可见性持久化：
 * - 列宽以「比例」存储（所有列之和归一化），旋转屏幕/不同宽度平板都能自适应
 * - 可见列集合（名称列始终显示，不可隐藏）
 */
class DetailsColumnStore(context: Context) {

    private val prefs = context.getSharedPreferences("winexplorer_columns", Context.MODE_PRIVATE)

    fun loadFractions(): Map<SortColumn, Float> {
        val result = mutableMapOf<SortColumn, Float>()
        SortColumn.entries.forEach { col ->
            val v = prefs.getFloat(KEY_FRACTION_PREFIX + col.name, 0f)
            if (v > 0f) result[col] = v
        }
        return result
    }

    fun saveFractions(fractions: Map<SortColumn, Float>) {
        prefs.edit {
            SortColumn.entries.forEach { col ->
                val v = fractions[col]
                if (v != null && v > 0f) putFloat(KEY_FRACTION_PREFIX + col.name, v)
                else remove(KEY_FRACTION_PREFIX + col.name)
            }
        }
    }

    fun loadVisibleColumns(): Set<SortColumn> {
        val raw = prefs.getString(KEY_VISIBLE_COLUMNS, null) ?: return DEFAULT_VISIBLE
        val parsed = raw.split(',').mapNotNull { name ->
            SortColumn.entries.firstOrNull { it.name == name }
        }.toSet()
        val base = if (SortColumn.NAME in parsed) parsed else parsed + SortColumn.NAME
        if (prefs.getBoolean(KEY_MIGRATED_EXTRA_COLUMNS, false)) return base
        // 从旧版本升级：首次自动展示新增的「创建日期」「作者」列
        val migrated = base + SortColumn.DATE_CREATED + SortColumn.AUTHOR
        val encoded = SortColumn.entries.filter { it in migrated }.joinToString(",") { it.name }
        prefs.edit {
            putBoolean(KEY_MIGRATED_EXTRA_COLUMNS, true)
            putString(KEY_VISIBLE_COLUMNS, encoded)
        }
        return migrated
    }

    fun saveVisibleColumns(columns: Set<SortColumn>) {
        val encoded = SortColumn.entries.filter { it in columns }.joinToString(",") { it.name }
        prefs.edit {
            putBoolean(KEY_MIGRATED_EXTRA_COLUMNS, true)
            putString(KEY_VISIBLE_COLUMNS, encoded)
        }
    }

    companion object {
        val DEFAULT_VISIBLE: Set<SortColumn> = SortColumn.entries.toSet()
        private const val KEY_VISIBLE_COLUMNS = "visible_columns"
        private const val KEY_MIGRATED_EXTRA_COLUMNS = "migrated_v22_extra_columns"
        private const val KEY_FRACTION_PREFIX = "fraction_"

        /** 默认列宽比例（名称 / 修改日期 / 类型 / 大小 / 创建日期 / 作者） */
        val DEFAULT_FRACTIONS: Map<SortColumn, Float> = mapOf(
            SortColumn.NAME to 0.28f,
            SortColumn.DATE_MODIFIED to 0.17f,
            SortColumn.TYPE to 0.13f,
            SortColumn.SIZE to 0.11f,
            SortColumn.DATE_CREATED to 0.17f,
            SortColumn.AUTHOR to 0.14f
        )
    }
}
