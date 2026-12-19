package com.example.winexplorer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.GroupByColumn
import com.example.winexplorer.OfficeDocType
import com.example.winexplorer.R
import com.example.winexplorer.RightPaneMode
import com.example.winexplorer.ShizukuConnectionState
import com.example.winexplorer.SortColumn
import com.example.winexplorer.SortOrder
import com.example.winexplorer.ViewMode
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11DocBlue
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import com.example.winexplorer.ui.theme.Win11WarningAmber
import kotlin.math.roundToInt

@Composable
internal fun ShizukuStatusBanner(
    shizukuState: ShizukuConnectionState,
    hasAllFilesAccess: Boolean,
    onRequestPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val (bg, accent, message, primaryLabel, primaryAction) = when (shizukuState) {
        ShizukuConnectionState.NOT_RUNNING -> {
            if (hasAllFilesAccess) return
            BannerSpec(
                bg = Win11WarningAmber.copy(alpha = 0.12f),
                accent = Win11WarningAmber,
                message = "未授予「所有文件访问权限」且 Shizuku 服务未运行，部分目录无法浏览。",
                primaryLabel = "打开 Shizuku",
                primaryAction = onOpenShizuku
            )
        }

        ShizukuConnectionState.PERMISSION_REQUIRED -> BannerSpec(
            bg = Win11DocBlue.copy(alpha = 0.12f),
            accent = Win11DocBlue,
            message = "需要 Shizuku 授权以读写 /Android/data、/Android/obb 及外置存储卷。",
            primaryLabel = "立即授权",
            primaryAction = onRequestPermission
        )

        ShizukuConnectionState.BINDING,
        ShizukuConnectionState.CONNECTED -> return
    }

    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = AppIcons.Shield,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = LocalWin11Colors.current.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (shizukuState == ShizukuConnectionState.NOT_RUNNING) {
            Win11DialogButton(
                label = "授予所有文件访问权限",
                win11 = win11,
                onClick = onRequestAllFilesAccess
            )
        }
        Win11DialogButton(
            label = "检测",
            win11 = win11,
            onClick = onRefresh
        )
        Win11DialogButton(
            label = primaryLabel,
            win11 = win11,
            onClick = primaryAction,
            primary = true
        )
    }
}

internal data class BannerSpec(
    val bg: Color,
    val accent: Color,
    val message: String,
    val primaryLabel: String,
    val primaryAction: () -> Unit
)

@Composable
internal fun CommandToolbar(
    state: ExplorerUiState,
    hasSelection: Boolean,
    hasSingleSelection: Boolean,
    canPaste: Boolean,
    isCompact: Boolean,
    onToggleSidebar: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onCompress: () -> Unit,
    onSelectAll: () -> Unit,
    onRefresh: () -> Unit,
    onShowProperties: () -> Unit,
    onOpenMapNetworkDrive: () -> Unit,
    onOpenFontSettings: () -> Unit,
    onOpenFolderOptions: () -> Unit,
    actions: WinExplorerActions
) {
    val win11 = LocalWin11Colors.current
    var newMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var groupBySubMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var showSubMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.toolbarBackground)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ToolbarIconButton(
            icon = Icons.Default.Menu,
            label = if (isCompact) "导航" else null,
            tooltip = "切换导航窗格",
            enabled = true,
            onClick = onToggleSidebar
        )

        ToolbarDivider()

        Box {
            ToolbarIconButton(
                icon = Icons.Default.Add,
                label = "新建",
                tooltip = "新建文件夹或文件",
                enabled = !state.isVirtualRoot,
                tint = if (!state.isVirtualRoot) win11.accent else null,
                trailingChevron = true,
                onClick = { newMenuExpanded = true }
            )
            DropdownMenu(
                expanded = newMenuExpanded,
                onDismissRequest = { newMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("新建文件夹") },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_folder),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        onNewFolder()
                    }
                )
                DropdownMenuItem(
                    text = { Text("新建空白文件") },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_text),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        onNewFile()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                DropdownMenuItem(
                    text = { Text(OfficeDocType.WORD.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_word),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.WORD)
                    }
                )
                DropdownMenuItem(
                    text = { Text(OfficeDocType.PPT.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_ppt),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.PPT)
                    }
                )
                DropdownMenuItem(
                    text = { Text(OfficeDocType.EXCEL.menuTitle) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_file_excel),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        newMenuExpanded = false
                        actions.createOfficeDocumentAndOpenWps(OfficeDocType.EXCEL)
                    }
                )
            }
        }

        ToolbarDivider()

        ToolbarIconButton(
            icon = AppIcons.ContentCut,
            label = null,
            tooltip = "剪切 (Ctrl+X)",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCut
        )
        ToolbarIconButton(
            icon = AppIcons.ContentCopy,
            label = null,
            tooltip = "复制 (Ctrl+C)",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCopy
        )
        ToolbarIconButton(
            icon = AppIcons.ContentPaste,
            label = null,
            tooltip = "粘贴 (Ctrl+V)",
            enabled = canPaste,
            onClick = onPaste
        )
        ToolbarIconButton(
            icon = AppIcons.DriveFileRenameOutline,
            label = null,
            tooltip = "重命名 (F2)",
            enabled = hasSingleSelection && !state.isVirtualRoot,
            onClick = onRename
        )
        ToolbarIconButton(
            icon = Icons.Default.Share,
            label = if (state.lanShareStatus.isRunning && !isCompact) "共享中" else null,
            tooltip = "文件共享（局域网 / Windows 挂载 / 系统分享）",
            enabled = true,
            tint = if (state.lanShareStatus.isRunning) Win11SuccessGreen else null,
            onClick = onShare
        )
        ToolbarIconButton(
            icon = AppIcons.DeleteOutline,
            label = null,
            tooltip = "删除 (Delete)",
            enabled = hasSelection && !state.isVirtualRoot,
            tint = if (hasSelection && !state.isVirtualRoot) Win11DangerRed else null,
            onClick = onDelete
        )
        ToolbarIconButton(
            icon = AppIcons.Archive,
            label = null,
            tooltip = "压缩为 ZIP",
            enabled = hasSelection && !state.isVirtualRoot,
            onClick = onCompress
        )
        ToolbarIconButton(
            icon = AppIcons.Terminal,
            label = if (isCompact) null else "终端",
            tooltip = "在终端中打开（当前目录）",
            enabled = true,
            onClick = { actions.openTerminal() }
        )

        ToolbarDivider()

        // 排序菜单（Windows 11 风格，含分组依据子菜单）
        Box {
            ToolbarIconButton(
                icon = AppIcons.Sort,
                label = "排序",
                tooltip = "排序与分组方式",
                enabled = !state.isVirtualRoot,
                trailingChevron = true,
                onClick = {
                    groupBySubMenuExpanded = false
                    sortMenuExpanded = true
                }
            )
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = {
                    groupBySubMenuExpanded = false
                    sortMenuExpanded = false
                }
            ) {
                SortColumn.entries.forEach { col ->
                    val selected = state.sortColumn == col
                    DropdownMenuItem(
                        text = { Text(col.label) },
                        leadingIcon = { ActiveDotIcon(selected) },
                        onClick = {
                            sortMenuExpanded = false
                            actions.setSort(col, state.sortOrder)
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("递增") },
                    leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.ASCENDING) },
                    onClick = {
                        sortMenuExpanded = false
                        actions.setSort(state.sortColumn, SortOrder.ASCENDING)
                    }
                )
                DropdownMenuItem(
                    text = { Text("递减") },
                    leadingIcon = { ActiveDotIcon(state.sortOrder == SortOrder.DESCENDING) },
                    onClick = {
                        sortMenuExpanded = false
                        actions.setSort(state.sortColumn, SortOrder.DESCENDING)
                    }
                )
                HorizontalDivider()
                Box {
                    DropdownMenuItem(
                        text = { Text("分组依据") },
                        trailingIcon = {
                            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = { groupBySubMenuExpanded = !groupBySubMenuExpanded }
                    )
                    DropdownMenu(
                        expanded = groupBySubMenuExpanded,
                        onDismissRequest = { groupBySubMenuExpanded = false },
                        submenu = true
                    ) {
                        GroupByColumn.entries.forEach { col ->
                            DropdownMenuItem(
                                text = { Text(col.label) },
                                leadingIcon = { ActiveDotIcon(state.groupBy == col) },
                                onClick = {
                                    actions.setGroupBy(col)
                                    groupBySubMenuExpanded = false
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // 查看菜单（1:1 复刻 Windows 11 查看 + 窗格 + 显示二级菜单）
        Box {
            ToolbarIconButton(
                icon = AppIcons.ViewList,
                label = "查看",
                tooltip = "查看方式与显示选项",
                enabled = true,
                trailingChevron = true,
                onClick = {
                    showSubMenuExpanded = false
                    viewMenuExpanded = true
                }
            )
            DropdownMenu(
                expanded = viewMenuExpanded,
                onDismissRequest = {
                    showSubMenuExpanded = false
                    viewMenuExpanded = false
                }
            ) {
                ViewMode.entries.forEach { mode ->
                    val isCurrent = state.viewMode == mode
                    DropdownMenuItem(
                        text = { Text(mode.label, fontSize = 13.sp) },
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActiveDotIcon(isCurrent)
                                Icon(
                                    imageVector = viewModeIcon(mode),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            actions.setViewMode(mode)
                            viewMenuExpanded = false
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                DropdownMenuItem(
                    text = { Text("详细信息窗格", fontSize = 13.sp) },
                    leadingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActiveDotIcon(state.rightPaneMode == RightPaneMode.DETAILS)
                            Icon(AppIcons.ViewSidebar, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        val next = if (state.rightPaneMode == RightPaneMode.DETAILS) RightPaneMode.NONE else RightPaneMode.DETAILS
                        actions.setRightPaneMode(next)
                        viewMenuExpanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("预览窗格", fontSize = 13.sp) },
                    leadingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActiveDotIcon(state.rightPaneMode == RightPaneMode.PREVIEW)
                            Icon(AppIcons.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        val next = if (state.rightPaneMode == RightPaneMode.PREVIEW) RightPaneMode.NONE else RightPaneMode.PREVIEW
                        actions.setRightPaneMode(next)
                        viewMenuExpanded = false
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                // “显示 >” 项 + 级联子菜单
                Box {
                    DropdownMenuItem(
                        text = { Text("显示", fontSize = 13.sp) },
                        trailingIcon = {
                            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = { showSubMenuExpanded = !showSubMenuExpanded }
                    )
                    DropdownMenu(
                        expanded = showSubMenuExpanded,
                        onDismissRequest = { showSubMenuExpanded = false },
                        submenu = true
                    ) {
                        ShowSubMenuItem(
                            label = "导航窗格",
                            checked = state.isSidebarVisible,
                            icon = AppIcons.ViewSidebar,
                            onClick = {
                                actions.toggleSidebar()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "紧凑视图",
                            checked = state.isCompactView,
                            icon = AppIcons.ViewCompact,
                            onClick = {
                                actions.toggleCompactView()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "项目复选框",
                            checked = state.showItemCheckBoxes,
                            icon = AppIcons.CheckBox,
                            onClick = {
                                actions.toggleItemCheckBoxes()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "文件扩展名",
                            checked = state.showFileExtensions,
                            icon = AppIcons.Description,
                            onClick = {
                                actions.toggleFileExtensions()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                        ShowSubMenuItem(
                            label = "隐藏的项目",
                            checked = state.showHiddenFiles,
                            icon = AppIcons.Visibility,
                            onClick = {
                                actions.toggleHiddenFiles()
                                showSubMenuExpanded = false
                                viewMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // “...” 更多菜单（Windows 风格向下滑出浮层）
        var moreAnchorBounds by remember { mutableStateOf<androidx.compose.ui.unit.IntRect?>(null) }
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                moreAnchorBounds = androidx.compose.ui.unit.IntRect(
                    left = rect.left.roundToInt(),
                    top = rect.top.roundToInt(),
                    right = rect.right.roundToInt(),
                    bottom = rect.bottom.roundToInt()
                )
            }
        ) {
            ToolbarIconButton(
                icon = AppIcons.MoreHoriz,
                label = null,
                tooltip = "更多操作",
                enabled = true,
                onClick = { moreMenuExpanded = true }
            )
            Win11FlyoutMenu(
                expanded = moreMenuExpanded,
                onDismissRequest = { moreMenuExpanded = false },
                anchorBounds = moreAnchorBounds
            ) {
                Win11FlyoutMenuItem(
                    text = "映射网络驱动器...",
                    leadingIcon = {
                        Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenMapNetworkDrive()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "打开“网络”视图",
                    leadingIcon = {
                        Image(
                            painter = painterResource(R.drawable.win11_ic_network),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        moreMenuExpanded = false
                        actions.navigateTo(ExplorerUiState.NETWORK_PATH)
                    }
                )
                Win11FlyoutDivider()
                Win11FlyoutMenuItem(
                    text = "全选 (Ctrl+A)",
                    enabled = !state.isVirtualRoot,
                    leadingIcon = {
                        Icon(AppIcons.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onSelectAll()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "刷新 (F5)",
                    leadingIcon = {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onRefresh()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "属性",
                    enabled = hasSingleSelection && !state.isVirtualRoot,
                    leadingIcon = {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onShowProperties()
                    }
                )
                Win11FlyoutDivider()
                Win11FlyoutMenuItem(
                    text = "空间分析...",
                    leadingIcon = {
                        Icon(AppIcons.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        actions.openSpaceAnalysis()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "在终端中打开",
                    leadingIcon = {
                        Icon(AppIcons.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        actions.openTerminal()
                    }
                )
                Win11FlyoutDivider()
                Win11FlyoutMenuItem(
                    text = "字体设置...",
                    leadingIcon = {
                        Icon(AppIcons.TextFormat, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenFontSettings()
                    }
                )
                Win11FlyoutMenuItem(
                    text = "文件夹选项...",
                    leadingIcon = {
                        Icon(AppIcons.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenFolderOptions()
                    }
                )
            }
        }
    }
}

@Composable
internal fun ActiveDotIcon(active: Boolean) {
    Box(
        modifier = Modifier.size(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(LocalWin11Colors.current.textPrimary)
            )
        }
    }
}

@Composable
internal fun ShowSubMenuItem(
    label: String,
    checked: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 13.sp) },
        leadingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
        onClick = onClick
    )
}

internal fun viewModeIcon(mode: ViewMode): ImageVector = when (mode) {
    ViewMode.EXTRA_LARGE_ICONS, ViewMode.LARGE_ICONS -> AppIcons.GridView
    ViewMode.MEDIUM_ICONS -> AppIcons.ViewModule
    ViewMode.SMALL_ICONS -> AppIcons.Apps
    ViewMode.LIST -> Icons.AutoMirrored.Filled.List
    ViewMode.DETAILS -> AppIcons.TableRows
    ViewMode.TILES -> AppIcons.ViewAgenda
    ViewMode.CONTENT -> AppIcons.ViewList
}

@Composable
internal fun ToolbarDivider() {
    VerticalDivider(
        modifier = Modifier
            .height(20.dp)
            .padding(horizontal = 2.dp),
        color = LocalWin11Colors.current.border
    )
}

@Composable
internal fun ToolbarIconButton(
    icon: ImageVector,
    label: String?,
    tooltip: String,
    enabled: Boolean,
    tint: Color? = null,
    trailingChevron: Boolean = false,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bgColor = if (hovered && enabled) win11.hoverFill else Color.Transparent
    val contentColor = when {
        !enabled -> win11.textSecondary.copy(alpha = 0.4f)
        tint != null -> tint
        else -> win11.textPrimary
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .hoverable(interactionSource)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tooltip,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        if (!label.isNullOrEmpty()) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = contentColor,
                maxLines = 1
            )
        }
        if (trailingChevron) {
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
