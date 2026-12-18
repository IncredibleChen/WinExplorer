package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.winexplorer.DisplaySettingsLogic
import com.example.winexplorer.FolderOptionsState
import com.example.winexplorer.ItemClickMode
import com.example.winexplorer.R
import com.example.winexplorer.StartLocation
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11Colors
import kotlin.math.roundToInt

private val FolderOptionsTabs = listOf("常规", "查看", "搜索", "显示")

/**
 * Windows 11「文件夹选项」风格对话框：
 * - 常规：启动位置、浏览方式、单击/双击打开方式、隐私（最近使用/常用文件夹/清除历史）
 * - 查看：应用到文件夹 / 重置文件夹 + 高级设置（导航窗格、文件和文件夹）
 * - 搜索：搜索未建立索引位置时的行为（包括系统目录、搜索文件名和内容）
 * - 显示：4K 高分屏界面缩放与 144/120/90/60/30 帧率上限
 * 底部：确定 / 取消 / 应用（仅在有改动时可用）。
 */
@Composable
fun FolderOptionsDialog(
    options: FolderOptionsState,
    onDismiss: () -> Unit,
    onApply: (FolderOptionsState) -> Unit,
    onApplyViewToFolders: () -> Unit,
    onResetFolders: () -> Unit,
    onClearHistory: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    var saved by remember { mutableStateOf(options) }
    var draft by remember { mutableStateOf(options) }
    var selectedTab by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    val hasChanges = draft != saved

    fun applyDraft() {
        onApply(draft)
        saved = draft
    }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 600.dp) 560.dp else maxWidth
            val panelHeight = (maxHeight * 0.54f).coerceIn(240.dp, 400.dp)

            Surface(
                modifier = Modifier.width(dialogWidth),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 标题栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "文件夹选项",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = win11.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11IconButton(onClick = requestClose, buttonSize = 32.dp) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // 选项卡栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        FolderOptionsTabs.forEachIndexed { index, title ->
                            FolderOptionsTab(
                                title = title,
                                selected = selectedTab == index,
                                win11 = win11,
                                onClick = { selectedTab = index }
                            )
                        }
                    }

                    // 内容面板
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(panelHeight),
                        shape = RoundedCornerShape(topStart = 0.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                        color = win11.contentSurfaceAlt,
                        border = BorderStroke(1.dp, win11.border)
                    ) {
                        when (selectedTab) {
                            0 -> FolderGeneralTab(
                                win11 = win11,
                                draft = draft,
                                onChange = { draft = it },
                                onClearHistory = {
                                    onClearHistory()
                                    message = "已清除文件资源管理器历史记录"
                                }
                            )

                            1 -> FolderViewTab(
                                win11 = win11,
                                draft = draft,
                                onChange = { draft = it },
                                onApplyToFolders = {
                                    onApplyViewToFolders()
                                    message = "已将当前视图与排序方式应用到所有文件夹"
                                },
                                onResetFolders = {
                                    onResetFolders()
                                    val reset = draft.copy(
                                        compactView = false,
                                        showItemCheckBoxes = false,
                                        hideFileExtensions = false,
                                        showHiddenFiles = false
                                    )
                                    draft = reset
                                    saved = saved.copy(
                                        compactView = false,
                                        showItemCheckBoxes = false,
                                        hideFileExtensions = false,
                                        showHiddenFiles = false
                                    )
                                    message = "已将所有文件夹的视图重置为默认值"
                                }
                            )

                            2 -> FolderSearchTab(
                                win11 = win11,
                                draft = draft,
                                onChange = { draft = it }
                            )

                            else -> FolderDisplayTab(
                                win11 = win11,
                                draft = draft,
                                onChange = { draft = it }
                            )
                        }
                    }

                    // 底部按钮栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = message,
                            fontSize = 11.sp,
                            color = win11.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Win11DialogButton("确定", win11 = win11, primary = true, onClick = {
                            applyDraft()
                            requestClose()
                        })
                        Win11DialogButton("取消", win11 = win11, onClick = requestClose)
                        Win11DialogButton("应用", win11 = win11, enabled = hasChanges, onClick = { applyDraft() })
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderOptionsTab(
    title: String,
    selected: Boolean,
    win11: Win11Colors,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
    Box(
        modifier = Modifier
            .padding(end = 2.dp)
            .height(32.dp)
            .clip(shape)
            .background(
                when {
                    selected -> win11.contentSurfaceAlt
                    hovered -> win11.hoverFill
                    else -> Color.Transparent
                }
            )
            .then(if (selected) Modifier.border(1.dp, win11.border, shape) else Modifier)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) win11.textPrimary else win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FolderGeneralTab(
    win11: Win11Colors,
    draft: FolderOptionsState,
    onChange: (FolderOptionsState) -> Unit,
    onClearHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Win11GroupBox(title = "打开文件资源管理器时显示", win11 = win11) {
            Win11RadioRow(
                label = "此电脑",
                selected = draft.startLocation == StartLocation.THIS_PC,
                win11 = win11,
                onClick = { onChange(draft.copy(startLocation = StartLocation.THIS_PC)) }
            )
            Win11RadioRow(
                label = "快速访问（内部存储）",
                selected = draft.startLocation == StartLocation.QUICK_ACCESS,
                win11 = win11,
                supportingText = "下次启动时生效",
                onClick = { onChange(draft.copy(startLocation = StartLocation.QUICK_ACCESS)) }
            )
        }

        Win11GroupBox(title = "浏览文件夹", win11 = win11) {
            Win11RadioRow(
                label = "在同一窗口中打开每个文件夹(M)",
                selected = !draft.openFoldersInNewWindows,
                win11 = win11,
                onClick = { onChange(draft.copy(openFoldersInNewWindows = false)) }
            )
            Win11RadioRow(
                label = "在不同窗口中打开不同的文件夹(W)",
                selected = draft.openFoldersInNewWindows,
                win11 = win11,
                supportingText = "打开文件夹时新建独立窗口（平板桌面/自由窗口模式显示为独立窗口）",
                onClick = { onChange(draft.copy(openFoldersInNewWindows = true)) }
            )
        }

        Win11GroupBox(title = "按如下方式单击项目", win11 = win11) {
            Win11RadioRow(
                label = "通过单击打开项目（指向时选定）(S)",
                selected = draft.clickMode == ItemClickMode.SINGLE,
                win11 = win11,
                supportingText = "单击文件或文件夹即打开；长按可多选",
                onClick = { onChange(draft.copy(clickMode = ItemClickMode.SINGLE)) }
            )
            Win11RadioRow(
                label = "通过双击打开项目（单击时选定）(D)",
                selected = draft.clickMode == ItemClickMode.DOUBLE,
                win11 = win11,
                onClick = { onChange(draft.copy(clickMode = ItemClickMode.DOUBLE)) }
            )
        }

        Win11GroupBox(title = "隐私", win11 = win11) {
            Win11CheckRow(
                label = "显示最近使用的文件(E)",
                checked = draft.showRecentFiles,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showRecentFiles = it)) }
            )
            Win11CheckRow(
                label = "显示常用文件夹(Q)",
                checked = draft.showCommonFolders,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showCommonFolders = it)) }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "清除文件资源管理器历史记录",
                    fontSize = 12.sp,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Win11DialogButton("清除", win11 = win11, onClick = onClearHistory)
            }
        }
    }
}

@Composable
private fun FolderViewTab(
    win11: Win11Colors,
    draft: FolderOptionsState,
    onChange: (FolderOptionsState) -> Unit,
    onApplyToFolders: () -> Unit,
    onResetFolders: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Win11GroupBox(title = "文件夹视图", win11 = win11) {
            Text(
                text = "你可以将此视图（如详细信息或图标）应用于所有文件夹。",
                fontSize = 11.sp,
                color = win11.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Win11DialogButton("应用到文件夹(L)", win11 = win11, onClick = onApplyToFolders)
                Win11DialogButton("重置文件夹(R)", win11 = win11, onClick = onResetFolders)
            }
        }

        Text(
            text = "高级设置：",
            fontSize = 11.sp,
            color = win11.textSecondary
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, win11.border, RoundedCornerShape(4.dp))
                .background(win11.contentSurface)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            AdvancedGroupHeader(title = "导航窗格", win11 = win11)
            Win11CheckRow(
                label = "显示此电脑",
                checked = draft.showThisPc,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showThisPc = it)) }
            )
            Win11CheckRow(
                label = "显示网络",
                checked = draft.showNetwork,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showNetwork = it)) }
            )

            AdvancedGroupHeader(title = "文件和文件夹", win11 = win11)
            Win11CheckRow(
                label = "登录时还原上一个文件夹窗口",
                checked = draft.restoreLastFolder,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(restoreLastFolder = it)) }
            )
            Win11CheckRow(
                label = "减少项目之间的空间（紧凑视图）",
                checked = draft.compactView,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(compactView = it)) }
            )
            Win11CheckRow(
                label = "使用复选框以选择项",
                checked = draft.showItemCheckBoxes,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showItemCheckBoxes = it)) }
            )
            Win11CheckRow(
                label = "隐藏已知文件类型的扩展名",
                checked = draft.hideFileExtensions,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(hideFileExtensions = it)) }
            )
            Win11CheckRow(
                label = "显示隐藏的文件、文件夹和驱动器",
                checked = draft.showHiddenFiles,
                win11 = win11,
                onCheckedChange = { onChange(draft.copy(showHiddenFiles = it)) }
            )
        }
    }
}

@Composable
private fun AdvancedGroupHeader(title: String, win11: Win11Colors) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Windows 文件夹选项分组前的文件夹图标
        Image(
            painter = painterResource(R.drawable.win11_ic_folder_documents),
            contentDescription = null,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FolderSearchTab(
    win11: Win11Colors,
    draft: FolderOptionsState,
    onChange: (FolderOptionsState) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Win11GroupBox(title = "搜索方式", win11 = win11) {
            Win11CheckRow(
                label = "在文件夹中搜索系统文件时不使用索引（此过程可能需要较长的时间）(D)",
                checked = true,
                win11 = win11,
                enabled = false,
                supportingText = "本应用始终直接扫描当前文件夹，不使用搜索索引",
                onCheckedChange = {}
            )
        }

        Win11GroupBox(title = "在搜索未建立索引的位置时", win11 = win11) {
            Win11CheckRow(
                label = "包括系统目录(Y)",
                checked = draft.searchIncludeHidden,
                win11 = win11,
                supportingText = "搜索时包含隐藏文件和隐藏目录",
                onCheckedChange = { onChange(draft.copy(searchIncludeHidden = it)) }
            )
            Win11CheckRow(
                label = "始终搜索文件名和内容（此过程可能需要几分钟）(C)",
                checked = draft.searchContent,
                win11 = win11,
                supportingText = "搜索文本/代码与 Office 文档（docx/xlsx/pptx）内容，本地 ≤32 MB、SMB ≤4 MB",
                onCheckedChange = { onChange(draft.copy(searchContent = it)) }
            )
        }

        Text(
            text = "提示：内容搜索覆盖常见文本/代码/配置类文件与 Office 文档（docx / xlsx / pptx）；本地受限目录经 Shizuku / SAF 读取，上限 32 MB；SMB 路径仅搜索 ≤4 MB 的候选文件，PDF 等二进制格式不参与内容匹配。",
            fontSize = 10.sp,
            color = win11.textSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FolderDisplayTab(
    win11: Win11Colors,
    draft: FolderOptionsState,
    onChange: (FolderOptionsState) -> Unit
) {
    val resources = LocalResources.current
    val displayMetrics = resources.displayMetrics
    val windowSize = LocalWindowInfo.current.containerSize
    val widthPx = windowSize.width
    val heightPx = windowSize.height
    val effectiveScale = DisplaySettingsLogic.computeUiScale(
        draft.uiScaleMode,
        widthPx,
        heightPx,
        displayMetrics.density
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Win11GroupBox(title = "帧率上限", win11 = win11) {
            Text(
                text = "控制窗口请求的屏幕刷新率上限，降低刷新率可减少耗电与发热。设备不支持目标刷新率时自动选择最接近的可用显示模式。",
                fontSize = 11.sp,
                color = win11.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            DisplayOptionChips(
                labels = DisplaySettingsLogic.FRAME_RATE_OPTIONS.map { DisplaySettingsLogic.frameRateLabel(it) },
                selectedIndex = DisplaySettingsLogic.FRAME_RATE_OPTIONS.indexOf(
                    DisplaySettingsLogic.normalizedFrameRate(draft.frameRateLimit)
                ),
                win11 = win11,
                onSelect = { index ->
                    onChange(draft.copy(frameRateLimit = DisplaySettingsLogic.FRAME_RATE_OPTIONS[index]))
                }
            )
        }

        Win11GroupBox(title = "界面缩放（适配 4K / 高分屏）", win11 = win11) {
            Text(
                text = "自动模式在窗口长边 ≥ 3200 px 时按屏幕像素与系统密度自动放大界面（最高 1.75×）；手动档按所选分辨率换算缩放（窗口长边 ÷ 目标分辨率长边，限制 50%～200%），同时作用于控件与文字。",
                fontSize = 11.sp,
                color = win11.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            DisplayOptionChips(
                labels = DisplaySettingsLogic.UI_SCALE_OPTIONS.map { DisplaySettingsLogic.uiScaleLabel(it) },
                selectedIndex = DisplaySettingsLogic.UI_SCALE_OPTIONS.indexOf(
                    DisplaySettingsLogic.normalizedUiScale(draft.uiScaleMode)
                ),
                win11 = win11,
                onSelect = { index ->
                    onChange(draft.copy(uiScaleMode = DisplaySettingsLogic.UI_SCALE_OPTIONS[index]))
                }
            )
            Text(
                text = "当前窗口：${widthPx} × ${heightPx} px · 系统密度 ${displayMetrics.densityDpi} dpi · 应用后缩放 ${(effectiveScale * 100).roundToInt()}%",
                fontSize = 10.sp,
                color = win11.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DisplayOptionChips(
    labels: List<String>,
    selectedIndex: Int,
    win11: Win11Colors,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.chunked(3).forEachIndexed { rowIndex, rowLabels ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowLabels.forEachIndexed { colIndex, label ->
                    val index = rowIndex * 3 + colIndex
                    Win11ChoiceChip(
                        label = label,
                        selected = selectedIndex == index,
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(1f),
                        win11 = win11
                    )
                }
                repeat(3 - rowLabels.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
