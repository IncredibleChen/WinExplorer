package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.DiscoveredNetworkHost
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.WebDavConnectionConfig
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen

@Composable
fun NetworkPane(
    smbConnections: List<SmbConnectionConfig>,
    discoveredHosts: List<DiscoveredNetworkHost>,
    isScanning: Boolean,
    lanShareStatus: LanShareStatus,
    onScanNetwork: () -> Unit,
    onOpenMapNetworkDrive: (prefillHost: String?) -> Unit,
    onEditSmbConnection: (SmbConnectionConfig) -> Unit,
    onDeleteSmbConnection: (SmbConnectionConfig) -> Unit,
    onOpenSmbConnection: (SmbConnectionConfig) -> Unit,
    onOpenLanShareDialog: () -> Unit,
    onStopLanShare: () -> Unit,
    onCopyUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBlankContextMenu: (Offset) -> Unit = {},
    webDavConnections: List<WebDavConnectionConfig> = emptyList(),
    onOpenWebDavConnection: (WebDavConnectionConfig) -> Unit = {},
    onEditWebDavConnection: (WebDavConnectionConfig) -> Unit = {},
    onDeleteWebDavConnection: (WebDavConnectionConfig) -> Unit = {},
    onOpenRemoteConnections: () -> Unit = {},
    onOpenShareHelp: (String) -> Unit = {}
) {
    val win11 = LocalWin11Colors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(win11.contentSurface)
            .blankAreaPointerHandling(
                key = "network_pane",
                onBlankTap = {},
                onBlankContextMenu = onBlankContextMenu
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(R.drawable.win11_ic_network),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp)
                )
                Column {
                    Text(
                        text = "网络与文件共享",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = win11.textPrimary
                    )
                    Text(
                        text = "访问 Windows SMB 局域网共享，或向电脑共享手机文件夹",
                        fontSize = 11.sp,
                        color = win11.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val scanIcon: (@Composable () -> Unit)? = if (!isScanning) {
                    {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                }
                Win11DialogButton(
                    label = "连接管理",
                    win11 = win11,
                    onClick = onOpenRemoteConnections,
                    leadingIcon = {
                        Icon(AppIcons.AppSettingsAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Win11DialogButton(
                    label = if (isScanning) "扫描中..." else "扫描局域网",
                    win11 = win11,
                    onClick = onScanNetwork,
                    enabled = !isScanning,
                    loading = isScanning,
                    leadingIcon = scanIcon
                )
                Win11DialogButton(
                    label = "映射网络驱动器",
                    win11 = win11,
                    onClick = { onOpenMapNetworkDrive(null) },
                    primary = true,
                    leadingIcon = {
                        Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 260.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. 本机共享状态横幅卡片
            item(
                key = "__local_share_card__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "local_share_card"
            ) {
                LocalShareStatusCard(
                    status = lanShareStatus,
                    onOpenShareDialog = onOpenLanShareDialog,
                    onStopShare = onStopLanShare,
                    onCopyUrl = onCopyUrl,
                    onOpenShareHelp = onOpenShareHelp
                )
            }

            // 2. 已映射的网络驱动器 / 网络位置
            item(
                key = "__header_mapped__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "section_header"
            ) {
                Text(
                    text = "网络位置 / 已映射驱动器 (${smbConnections.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = win11.textPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (smbConnections.isEmpty()) {
                item(
                    key = "__empty_mapped__",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty_hint"
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = win11.contentSurfaceAlt,
                        border = BorderStroke(1.dp, win11.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "尚未映射任何 SMB 网络驱动器，可点击右上角“映射网络驱动器”连接 Windows 共享文件夹。",
                                fontSize = 12.sp,
                                color = win11.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Win11DialogButton(
                                label = "立即添加",
                                win11 = win11,
                                onClick = { onOpenMapNetworkDrive(null) }
                            )
                        }
                    }
                }
            } else {
                items(
                    items = smbConnections,
                    key = { "smb_${it.id}" },
                    contentType = { "smb_drive_tile" }
                ) { conn ->
                    SmbDriveTileCard(
                        connection = conn,
                        onOpen = { onOpenSmbConnection(conn) },
                        onEdit = { onEditSmbConnection(conn) },
                        onDisconnect = { onDeleteSmbConnection(conn) }
                    )
                }
            }

            // 2.5 WebDAV 远程连接
            if (webDavConnections.isNotEmpty()) {
                item(
                    key = "__header_webdav__",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "section_header"
                ) {
                    Text(
                        text = "WebDAV 远程连接 (${webDavConnections.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = win11.textPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(
                    items = webDavConnections,
                    key = { "dav_${it.id}" },
                    contentType = { "webdav_tile" }
                ) { conn ->
                    WebDavTileCard(
                        connection = conn,
                        onOpen = { onOpenWebDavConnection(conn) },
                        onEdit = { onEditWebDavConnection(conn) },
                        onDelete = { onDeleteWebDavConnection(conn) }
                    )
                }
            }

            // 3. 局域网发现的计算机
            item(
                key = "__header_hosts__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "section_header"
            ) {
                Text(
                    text = "局域网计算机与共享 (${discoveredHosts.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = win11.textPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (discoveredHosts.isEmpty()) {
                item(
                    key = "__empty_hosts__",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty_hint"
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = win11.contentSurfaceAlt,
                        border = BorderStroke(1.dp, win11.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isScanning) {
                                "正在扫描局域网内开放 SMB (445) 或 WinExplorer 共享的设备..."
                            } else {
                                "暂未发现局域网设备，请确保设备连接同一 Wi-Fi 后点击“扫描局域网”。"
                            },
                            fontSize = 12.sp,
                            color = win11.textSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(
                    items = discoveredHosts,
                    key = { "host_${it.ip}" },
                    contentType = { "discovered_host" }
                ) { host ->
                    DiscoveredHostCard(
                        host = host,
                        onConnectSmb = { onOpenMapNetworkDrive(host.ip) },
                        onCopyHttpUrl = { port -> onCopyUrl("http://${host.ip}:$port/") }
                    )
                }
            }

            item(
                key = "__network_blank_tail__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "blank_tail"
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                )
            }
        }
    }
}

@Composable
internal fun LocalShareStatusCard(
    status: LanShareStatus,
    onOpenShareDialog: () -> Unit,
    onStopShare: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenShareHelp: (String) -> Unit = {}
) {
    val win11 = LocalWin11Colors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (status.isRunning) Win11SuccessGreen.copy(alpha = 0.08f) else win11.contentSurfaceAlt,
        border = BorderStroke(1.dp, if (status.isRunning) Win11SuccessGreen.copy(alpha = 0.45f) else win11.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = if (status.isRunning) Win11SuccessGreen else win11.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (status.isRunning) {
                                "本机共享运行中：${status.shareName} (${if (status.allowWrite) "读写" else "只读"})"
                            } else {
                                "本机文件共享（未启动）"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = win11.textPrimary
                        )
                        Text(
                            text = if (status.isRunning) {
                                if (status.isSelectedItemsMode) {
                                    "已共享 ${status.selectedItemPaths.size} 个选中项目"
                                } else {
                                    "共享目录: ${status.sharedPath}"
                                }
                            } else {
                                "可一键将手机目录通过 HTTP / WebDAV 共享给 Windows 资源管理器或浏览器"
                            },
                            fontSize = 11.sp,
                            color = win11.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Win11DialogButton(
                        label = if (status.isRunning) "共享设置" else "开启共享",
                        win11 = win11,
                        onClick = onOpenShareDialog
                    )
                    if (status.isRunning) {
                        Win11DialogButton(
                            label = "停止共享",
                            win11 = win11,
                            onClick = onStopShare,
                            primary = true,
                            danger = true,
                            leadingIcon = {
                                Icon(AppIcons.StopCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                }
            }

            val lanUrls = status.urls.filterNot { it.startsWith("http://127.0.0.1") }
            if (status.isRunning && status.urls.isNotEmpty() && lanUrls.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Win11DangerRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Win11DangerRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "未检测到局域网地址：请将手机连接到与电脑相同的 Wi-Fi。当前共享仅在手机本机可用（http://127.0.0.1:${status.port}/）。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = Win11DangerRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            } else if (status.isRunning && lanUrls.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val primaryUrl = lanUrls.first()
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = win11.contentSurface,
                        border = BorderStroke(1.dp, win11.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "访问地址: $primaryUrl",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = win11.accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Win11DialogButton(
                        label = "复制地址",
                        win11 = win11,
                        onClick = { onCopyUrl(primaryUrl) },
                        leadingIcon = {
                            Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    )
                    Win11DialogButton(
                        label = "Windows 挂载",
                        win11 = win11,
                        primary = true,
                        onClick = { onOpenShareHelp(primaryUrl) }
                    )
                }
            }
        }
    }
}

@Composable
fun SmbDriveTileCard(
    connection: SmbConnectionConfig,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDisconnect: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(8.dp),
        color = win11.contentSurfaceAlt,
        border = BorderStroke(1.dp, win11.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.win11_ic_network_drive),
                contentDescription = null,
                modifier = Modifier.size(40.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${connection.displayName} (${connection.driveLetter})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = connection.uncDisplay,
                    fontSize = 11.sp,
                    color = win11.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (connection.isGuest || connection.username.isBlank()) "来宾/匿名凭据" else "用户: ${connection.username}",
                    fontSize = 11.sp,
                    color = win11.textSecondary,
                    maxLines = 1
                )
            }
            Win11IconButton(onClick = onEdit, buttonSize = 28.dp) {
                Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = win11.textSecondary)
            }
            Win11IconButton(onClick = onDisconnect, buttonSize = 28.dp) {
                Icon(AppIcons.LinkOff, contentDescription = "断开映射", modifier = Modifier.size(16.dp), tint = Win11DangerRed)
            }
        }
    }
}

@Composable
internal fun DiscoveredHostCard(
    host: DiscoveredNetworkHost,
    onConnectSmb: () -> Unit,
    onCopyHttpUrl: (Int) -> Unit
) {
    val win11 = LocalWin11Colors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                if (host.smbOpen) onConnectSmb()
                else host.httpSharePort?.let(onCopyHttpUrl)
            },
        shape = RoundedCornerShape(8.dp),
        color = win11.contentSurfaceAlt,
        border = BorderStroke(1.dp, win11.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.win11_ic_network_pc),
                contentDescription = null,
                modifier = Modifier.size(38.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = host.hostname,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = host.ip,
                    fontSize = 11.sp,
                    color = win11.textSecondary
                )
                val caps = buildList {
                    if (host.smbOpen) add("SMB 文件共享")
                    if (host.httpSharePort != null) add("HTTP/WebDAV :${host.httpSharePort}")
                }.joinToString(" · ")
                Text(
                    text = caps,
                    fontSize = 11.sp,
                    color = win11.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (host.smbOpen) {
                Win11DialogButton(
                    label = "连接",
                    win11 = win11,
                    onClick = onConnectSmb
                )
            } else if (host.httpSharePort != null) {
                Win11DialogButton(
                    label = "复制地址",
                    win11 = win11,
                    onClick = { onCopyHttpUrl(host.httpSharePort) }
                )
            }
        }
    }
}

@Composable
internal fun WebDavTileCard(
    connection: WebDavConnectionConfig,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = win11.contentSurfaceAlt,
        border = BorderStroke(1.dp, win11.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.win11_ic_network_drive),
                contentDescription = null,
                modifier = Modifier.size(36.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = connection.displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = connection.baseUrl,
                    fontSize = 11.sp,
                    color = win11.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "WebDAV" + if (connection.username.isNotBlank()) " · ${connection.username}" else "",
                    fontSize = 10.sp,
                    color = win11.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Win11DialogButton(label = "打开", win11 = win11, onClick = onOpen)
                Win11DialogButton(label = "编辑", win11 = win11, onClick = onEdit)
                Win11DialogButton(label = "删除", win11 = win11, danger = true, onClick = onDelete)
            }
        }
    }
}
