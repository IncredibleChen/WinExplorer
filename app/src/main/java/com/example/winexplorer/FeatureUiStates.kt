package com.example.winexplorer

/** 内置文本/代码编辑器状态（由 ViewModel 持有，跨配置变更保留） */
data class TextEditorState(
    val item: FileItemParcel,
    val language: SyntaxLanguage,
    val encoding: TextEncoding,
    val text: String,
    val savedText: String,
    val byteSize: Long,
    val readOnly: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val highlightEnabled: Boolean = true,
    val message: String? = null,
    val error: String? = null
) {
    val isDirty: Boolean get() = text != savedText
}

/** 压缩包浏览弹窗状态 */
data class ArchiveBrowserState(
    val archive: FileItemParcel,
    val format: ArchiveFormat,
    val isLoading: Boolean = true,
    val entries: List<ArchiveTreeNode> = emptyList(),
    val query: String = "",
    val selected: Set<String> = emptySet(),
    val previewEntry: String? = null,
    val previewText: String? = null,
    val previewBinary: Boolean = false,
    val previewTruncated: Boolean = false,
    val previewLoading: Boolean = false,
    val isExtracting: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val message: String? = null,
    val error: String? = null,
    val localArchivePath: String? = null
)

/** 终端输出行类型 */
enum class TerminalLineKind { COMMAND, OUTPUT, ERROR, INFO }

data class TerminalLine(val text: String, val kind: TerminalLineKind = TerminalLineKind.OUTPUT)

/** 内置终端 / ADB Shell 状态 */
data class TerminalUiState(
    val isOpen: Boolean = false,
    val cwd: String = ExplorerUiState.DEFAULT_ROOT_PATH,
    val lines: List<TerminalLine> = emptyList(),
    val input: String = "",
    val isRunning: Boolean = false,
    val history: List<String> = emptyList()
)

/** 空间分析与重复文件查找状态 */
data class SpaceAnalysisState(
    val isOpen: Boolean = false,
    val rootPath: String = "",
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val scannedPath: String = "",
    val result: SpaceScanResult? = null,
    val error: String? = null,
    val filter: String = "",
    val isHashing: Boolean = false,
    val hashedCount: Int = 0,
    val hashTotal: Int = 0,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val selectedForDeletion: Set<String> = emptySet(),
    val isDeleting: Boolean = false,
    val message: String? = null
)
