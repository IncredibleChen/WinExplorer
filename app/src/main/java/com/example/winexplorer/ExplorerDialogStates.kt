package com.example.winexplorer

import android.net.Uri

/** 「打开方式」弹窗状态（由 ExplorerViewModel 持有，跨配置变更保留） */
data class OpenWithDialogState(
    val item: FileItemParcel,
    val apps: List<ResolvedAppOption>,
    val isDefaultPickerMode: Boolean,
    val currentDefaultLabel: String?
)

/** 「Office 文档已创建」弹窗状态（由 ExplorerViewModel 持有，跨配置变更保留） */
data class OfficeCreatedDialogState(
    val item: FileItemParcel,
    val parentDir: String,
    val mimeType: String,
    val fallbackUri: Uri?,
    val hint: String
)
