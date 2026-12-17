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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.DiscoveredNetworkHost
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import kotlinx.coroutines.launch
import java.util.UUID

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
    onBlankContextMenu: (Offset) -> Unit = {}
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
                OutlinedButton(
                    onClick = onScanNetwork,
                    enabled = !isScanning,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("扫描中...", fontSize = 12.sp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("扫描局域网", fontSize = 12.sp)
                    }
                }
                Button(
                    onClick = { onOpenMapNetworkDrive(null) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(AppIcons.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("映射网络驱动器", fontSize = 12.sp)
                }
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
                    onCopyUrl = onCopyUrl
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
                            TextButton(onClick = { onOpenMapNetworkDrive(null) }) {
                                Text("立即添加", fontSize = 12.sp)
                            }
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
private fun LocalShareStatusCard(
    status: LanShareStatus,
    onOpenShareDialog: () -> Unit,
    onStopShare: () -> Unit,
    onCopyUrl: (String) -> Unit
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
                    OutlinedButton(
                        onClick = onOpenShareDialog,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (status.isRunning) "共享设置" else "开启共享", fontSize = 12.sp)
                    }
                    if (status.isRunning) {
                        Button(
                            onClick = onStopShare,
                            colors = ButtonDefaults.buttonColors(containerColor = Win11DangerRed),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(AppIcons.StopCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("停止共享", fontSize = 12.sp)
                        }
                    }
                }
            }

            if (status.isRunning && status.urls.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val primaryUrl = status.urls.first()
                    Surface(
                        shape = RoundedCornerShape(6.dp),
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
                    OutlinedButton(
                        onClick = { onCopyUrl(primaryUrl) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制地址", fontSize = 12.sp)
                    }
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
            IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = win11.textSecondary)
            }
            IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                Icon(AppIcons.LinkOff, contentDescription = "断开映射", modifier = Modifier.size(16.dp), tint = Win11DangerRed)
            }
        }
    }
}

@Composable
private fun DiscoveredHostCard(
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
                TextButton(onClick = onConnectSmb) {
                    Text("连接", fontSize = 12.sp)
                }
            } else if (host.httpSharePort != null) {
                TextButton(onClick = { onCopyHttpUrl(host.httpSharePort) }) {
                    Text("复制地址", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun MapNetworkDriveDialog(
    initialConnection: SmbConnectionConfig? = null,
    prefillHost: String? = null,
    onDismiss: () -> Unit,
    onTestConnection: suspend (SmbConnectionConfig) -> Result<Unit>,
    onSaveConnection: (SmbConnectionConfig) -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    val scope = rememberCoroutineScope()

    var driveLetter by remember { mutableStateOf(initialConnection?.driveLetter ?: "Z:") }
    var host by remember { mutableStateOf(initialConnection?.host ?: prefillHost.orEmpty()) }
    var shareName by remember { mutableStateOf(initialConnection?.shareName ?: "") }
    var displayName by remember { mutableStateOf(initialConnection?.displayName ?: "") }
    var portText by remember { mutableStateOf((initialConnection?.port ?: 445).toString()) }
    var isGuest by remember { mutableStateOf(initialConnection?.isGuest ?: false) }
    var username by remember { mutableStateOf(initialConnection?.username ?: "") }
    var password by remember { mutableStateOf(initialConnection?.password ?: "") }
    var domain by remember { mutableStateOf(initialConnection?.domain ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }

    var testing by remember { mutableStateOf(false) }
    var testResultMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun buildConfig(): SmbConnectionConfig {
        // 支持直接输入 \\192.168.1.10\SharedFolder 自动拆分
        var cleanHost = host.trim()
        var cleanShare = shareName.trim().trim('\\', '/')
        if (cleanHost.startsWith("\\\\") || cleanHost.startsWith("smb://", ignoreCase = true)) {
            val stripped = cleanHost.removePrefix("\\\\").removePrefix("smb://").removePrefix("SMB://")
            val parts = stripped.replace('\\', '/').split('/').filter { it.isNotEmpty() }
            if (parts.isNotEmpty()) cleanHost = parts[0]
            if (parts.size >= 2 && cleanShare.isEmpty()) cleanShare = parts[1]
        }
        val finalName = displayName.trim().ifBlank {
            if (cleanShare.isNotEmpty()) "$cleanHost ($cleanShare)" else cleanHost
        }
        return SmbConnectionConfig(
            id = initialConnection?.id ?: UUID.randomUUID().toString().take(8),
            displayName = finalName,
            host = cleanHost,
            port = portText.toIntOrNull() ?: 445,
            shareName = cleanShare,
            username = if (isGuest) "" else username.trim(),
            password = if (isGuest) "" else password,
            domain = domain.trim(),
            isGuest = isGuest,
            driveLetter = driveLetter.trim().ifBlank { "Z:" }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.win11_ic_network_drive),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = if (initialConnection != null) "编辑网络驱动器" else "映射网络驱动器 (SMB)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "输入 Windows 共享文件夹地址（如 192.168.1.10 与共享名，或直接填写 \\\\192.168.1.10\\Share）。",
                    fontSize = 11.sp,
                    color = win11.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = driveLetter,
                        onValueChange = { if (it.length <= 4) driveLetter = it },
                        label = { Text("驱动器号") },
                        singleLine = true,
                        modifier = Modifier.width(96.dp)
                    )
                    OutlinedTextField(
                        value = host,
                        onValueChange = {
                            host = it
                            testResultMsg = null
                        },
                        label = { Text("服务器 IP / 主机名") },
                        placeholder = { Text("192.168.1.10") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shareName,
                        onValueChange = {
                            shareName = it
                            testResultMsg = null
                        },
                        label = { Text("共享文件夹名称") },
                        placeholder = { Text("例如 Shared / Users") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("端口") },
                        singleLine = true,
                        modifier = Modifier.width(86.dp)
                    )
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("显示别名（可选）") },
                    placeholder = { Text("例如 客厅电脑 / 办公 NAS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isGuest = !isGuest }
                ) {
                    Checkbox(checked = isGuest, onCheckedChange = { isGuest = it })
                    Text("使用来宾 / 匿名凭据（无需账号密码）", fontSize = 12.sp)
                }

                if (!isGuest) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Windows 用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text("域 / 工作组（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val feedback = testResultMsg
                if (feedback != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (feedback.first) Win11SuccessGreen.copy(alpha = 0.12f)
                                else Win11DangerRed.copy(alpha = 0.12f)
                            )
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = if (feedback.first) Icons.Default.CheckCircle else AppIcons.ErrorOutline,
                            contentDescription = null,
                            tint = if (feedback.first) Win11SuccessGreen else Win11DangerRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = feedback.second,
                            fontSize = 11.sp,
                            color = if (feedback.first) Win11SuccessGreen else Win11DangerRed
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        val cfg = buildConfig()
                        if (cfg.host.isBlank() || cfg.shareName.isBlank()) {
                            testResultMsg = false to "请先填写服务器地址与共享文件夹名称"
                            return@OutlinedButton
                        }
                        testing = true
                        testResultMsg = null
                        scope.launch {
                            val res = onTestConnection(cfg)
                            testing = false
                            testResultMsg = if (res.isSuccess) {
                                true to "SMB 连接验证成功！"
                            } else {
                                false to (res.exceptionOrNull()?.message ?: "连接失败")
                            }
                        }
                    }
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text("测试连接")
                }
                Button(
                    onClick = {
                        val cfg = buildConfig()
                        if (cfg.host.isBlank() || cfg.shareName.isBlank()) {
                            testResultMsg = false to "请先填写服务器地址与共享文件夹名称"
                            return@Button
                        }
                        onSaveConnection(cfg)
                        dismissAnimated()
                    }
                ) {
                    Text("完成并连接")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = dismissAnimated) { Text("取消") }
        }
    )
}

@Composable
fun FileSharingDialog(
    targetPath: String,
    selectedItems: List<FileItemParcel>,
    lanShareStatus: LanShareStatus,
    onDismiss: () -> Unit,
    onStartLanShare: (LanShareStatus) -> Unit,
    onStopLanShare: () -> Unit,
    onSystemShare: (List<FileItemParcel>) -> Unit,
    onCopyText: (String) -> Unit
) {
    val dialogController = remember { Win11DialogController() }
    val dismissAnimated: () -> Unit = { dialogController.dismiss() }

    val win11 = LocalWin11Colors.current
    val isSelectedFilesMode = selectedItems.isNotEmpty()
    val defaultShareName = remember(targetPath, selectedItems) {
        if (isSelectedFilesMode) {
            if (selectedItems.size == 1) selectedItems.first().name else "${selectedItems.first().name} 等 ${selectedItems.size} 项"
        } else {
            val clean = targetPath.trimEnd('/')
            if (clean.isEmpty() || clean == "/") "根目录" else clean.substringAfterLast('/')
        }
    }

    var shareName by remember {
        mutableStateOf(if (lanShareStatus.isRunning) lanShareStatus.shareName else defaultShareName)
    }
    var portText by remember {
        mutableStateOf((if (lanShareStatus.isRunning) lanShareStatus.port else 5280).toString())
    }
    var allowWrite by remember {
        mutableStateOf(if (isSelectedFilesMode) false else lanShareStatus.allowWrite)
    }
    var requirePassword by remember { mutableStateOf(lanShareStatus.requirePassword) }
    var username by remember { mutableStateOf(lanShareStatus.username.ifBlank { "win" }) }
    var password by remember { mutableStateOf(lanShareStatus.password) }

    val shareableFiles = remember(selectedItems) {
        selectedItems.filter { !it.isDirectory }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        controller = dialogController,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = win11.accent)
                Text("文件共享（对标 Windows 共享）", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = win11.contentSurfaceAlt,
                    border = BorderStroke(1.dp, win11.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isSelectedFilesMode) "共享对象：已选中的 ${selectedItems.size} 个项目" else "共享文件夹：$targetPath",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = win11.textPrimary
                        )
                        Text(
                            text = "支持 Windows 资源管理器 WebDAV 挂载，或直接在电脑浏览器下载/上传文件。",
                            fontSize = 11.sp,
                            color = win11.textSecondary
                        )
                    }
                }

                // 如果正在共享，展示访问地址卡片
                if (lanShareStatus.isRunning && lanShareStatus.urls.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Win11SuccessGreen.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Win11SuccessGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "局域网共享已开启",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Win11SuccessGreen
                            )
                            lanShareStatus.urls.forEach { url ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = url,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = win11.accent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onCopyText(url) }, modifier = Modifier.size(28.dp)) {
                                        Icon(AppIcons.ContentCopy, contentDescription = "复制", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Text(
                                text = "Windows 挂载提示：打开电脑“此电脑”→ 右键空白处“添加一个网络位置”或“映射网络驱动器”→ 粘贴上述 http:// 地址即可像本地磁盘一样读写。",
                                fontSize = 11.sp,
                                color = win11.textSecondary
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shareName,
                        onValueChange = { shareName = it },
                        label = { Text("共享名称") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("端口") },
                        singleLine = true,
                        modifier = Modifier.width(88.dp)
                    )
                }

                // 权限级别（对应 Windows 读取 / 读取和写入）
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("共享权限级别", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = win11.textPrimary)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { allowWrite = false }
                    ) {
                        RadioButton(selected = !allowWrite, onClick = { allowWrite = false })
                        Text("读取（电脑仅可浏览与下载）", fontSize = 12.sp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSelectedFilesMode) { allowWrite = true }
                    ) {
                        RadioButton(
                            selected = allowWrite,
                            enabled = !isSelectedFilesMode,
                            onClick = { if (!isSelectedFilesMode) allowWrite = true }
                        )
                        Text(
                            text = if (isSelectedFilesMode) "读取和写入（仅共享整个文件夹时可用）" else "读取和写入（允许电脑上传、新建文件夹、删除）",
                            fontSize = 12.sp,
                            color = if (isSelectedFilesMode) win11.textSecondary else win11.textPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("受密码保护的共享", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(checked = requirePassword, onCheckedChange = { requirePassword = it })
                }

                if (requirePassword) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("用户名") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("访问密码") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (shareableFiles.isNotEmpty()) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = {
                            onSystemShare(shareableFiles)
                            dismissAnimated()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("通过 Android 系统分享 / 附近分享发送 (${shareableFiles.size} 个文件)", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lanShareStatus.isRunning) {
                    OutlinedButton(
                        onClick = onStopLanShare,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Win11DangerRed)
                    ) {
                        Text("停止共享")
                    }
                }
                Button(
                    onClick = {
                        val port = (portText.toIntOrNull() ?: 5280).coerceIn(1024, 65535)
                        onStartLanShare(
                            LanShareStatus(
                                isRunning = false,
                                shareName = shareName.trim().ifBlank { "手机共享" },
                                sharedPath = targetPath,
                                selectedItemPaths = selectedItems.map { it.path },
                                port = port,
                                allowWrite = allowWrite && !isSelectedFilesMode,
                                requirePassword = requirePassword && password.isNotEmpty(),
                                username = username.trim().ifBlank { "win" },
                                password = password
                            )
                        )
                    }
                ) {
                    Text(if (lanShareStatus.isRunning) "重启并应用设置" else "启动局域网共享")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = dismissAnimated) { Text("关闭") }
        }
    )
}
