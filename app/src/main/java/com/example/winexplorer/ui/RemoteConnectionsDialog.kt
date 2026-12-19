package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ShareHelpLogic
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.WebDavConnectionConfig
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import kotlinx.coroutines.launch

/**
 * 远程连接统一管理对话框：
 * - 一个窗口集中管理 SMB 与 WebDAV 两类远程连接（查看 / 打开 / 编辑 / 删除）；
 * - SMB 的添加与编辑复用既有「映射网络驱动器」表单；
 * - WebDAV 在对话框内嵌表单中添加/编辑，支持保存前「测试连接」。
 */
@Composable
fun RemoteConnectionsDialog(
    smbConnections: List<SmbConnectionConfig>,
    webDavConnections: List<WebDavConnectionConfig>,
    actions: WinExplorerActions,
    initialEditWebDav: WebDavConnectionConfig? = null,
    onAddSmb: () -> Unit,
    onEditSmb: (SmbConnectionConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val scope = rememberCoroutineScope()

    var showDavForm by remember { mutableStateOf(initialEditWebDav != null) }
    var davId by remember { mutableStateOf(initialEditWebDav?.id ?: "") }
    var davName by remember { mutableStateOf(initialEditWebDav?.displayName ?: "") }
    var davUrl by remember { mutableStateOf(initialEditWebDav?.baseUrl ?: "") }
    var davUser by remember { mutableStateOf(initialEditWebDav?.username ?: "") }
    var davPass by remember { mutableStateOf(initialEditWebDav?.password ?: "") }
    var davNameAutoFilled by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    fun resetDavForm() {
        davId = ""
        davName = ""
        davUrl = ""
        davUser = ""
        davPass = ""
        davNameAutoFilled = false
        message = null
        messageIsError = false
        showDavForm = false
    }

    fun buildDavConfig(): WebDavConnectionConfig {
        val url = davUrl.trim().let {
            if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "http://$it"
        }.trimEnd('/') + "/"
        return WebDavConnectionConfig(
            id = davId,
            displayName = davName.trim().ifBlank { url.removePrefix("http://").removePrefix("https://").trimEnd('/') },
            baseUrl = url,
            username = davUser.trim(),
            password = davPass
        )
    }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 700.dp) 680.dp else maxWidth
            val dialogHeight = (maxHeight * 0.88f).coerceAtLeast(320.dp)
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .height(dialogHeight),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (showDavForm) {
                                    if (davId.isBlank()) "添加 WebDAV 连接" else "编辑 WebDAV 连接"
                                } else {
                                    "远程连接管理"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = win11.textPrimary
                            )
                            Text(
                                text = "统一管理 SMB 共享与 WebDAV 服务器连接",
                                fontSize = 11.sp,
                                color = win11.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Win11DialogButton(
                            label = "关闭",
                            win11 = win11,
                            onClick = requestClose
                        )
                    }

                    val msg = message
                    if (msg != null) {
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = if (messageIsError) Win11DangerRed else win11.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (showDavForm) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Win11TextField(
                                value = davName,
                                onValueChange = {
                                    davName = it.take(80)
                                    davNameAutoFilled = false
                                },
                                label = "显示名称（可自动生成）",
                                placeholder = "例如：家庭 NAS",
                                modifier = Modifier.fillMaxWidth(),
                                win11 = win11
                            )
                            Win11TextField(
                                value = davUrl,
                                onValueChange = { input ->
                                    davUrl = input.take(400)
                                    // 显示名称留空或仍为自动推导值时，随手填地址自动补全，不要求用户输入
                                    if (davName.isBlank() || davNameAutoFilled) {
                                        davName = ShareHelpLogic.deriveConnectionName(davUrl)
                                        davNameAutoFilled = davName.isNotEmpty()
                                    }
                                },
                                label = "服务器地址",
                                placeholder = "http://192.168.1.10:5280/ 或 https://dav.example.com/dav/",
                                modifier = Modifier.fillMaxWidth(),
                                win11 = win11
                            )
                            Win11TextField(
                                value = davUser,
                                onValueChange = { davUser = it.take(80) },
                                label = "用户名（可选）",
                                modifier = Modifier.fillMaxWidth(),
                                win11 = win11
                            )
                            Win11TextField(
                                value = davPass,
                                onValueChange = { davPass = it.take(200) },
                                label = "密码（可选）",
                                isPassword = true,
                                modifier = Modifier.fillMaxWidth(),
                                win11 = win11
                            )
                            Text(
                                text = "凭据使用 Android Keystore AES-GCM 加密保存；地址协议自动补全为 http://。",
                                fontSize = 11.sp,
                                color = win11.textSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Win11DialogButton(
                                label = if (testing) "测试中..." else "测试连接",
                                win11 = win11,
                                enabled = davUrl.isNotBlank() && !testing,
                                loading = testing,
                                onClick = {
                                    if (davUrl.isBlank()) {
                                        messageIsError = true
                                        message = "请填写服务器地址"
                                    } else {
                                        scope.launch {
                                            testing = true
                                            messageIsError = false
                                            message = "正在连接服务器..."
                                            val res = actions.testWebDavConnection(buildDavConfig())
                                            testing = false
                                            res.onSuccess {
                                                messageIsError = false
                                                message = "连接成功，可保存该 WebDAV 连接"
                                            }.onFailure { err ->
                                                messageIsError = true
                                                message = err.message ?: "连接失败"
                                            }
                                        }
                                    }
                                }
                            )
                            Box(modifier = Modifier.weight(1f))
                            Win11DialogButton(
                                label = "取消",
                                win11 = win11,
                                enabled = !testing,
                                onClick = { resetDavForm() }
                            )
                            Win11DialogButton(
                                label = if (davId.isBlank()) "保存连接" else "保存修改",
                                win11 = win11,
                                primary = true,
                                enabled = davUrl.isNotBlank() && !testing,
                                onClick = {
                                    if (davUrl.isBlank()) {
                                        messageIsError = true
                                        message = "请填写服务器地址"
                                    } else {
                                        actions.saveWebDavConnection(buildDavConfig())
                                        messageIsError = false
                                        message = "已保存 WebDAV 连接"
                                        showDavForm = false
                                        davId = ""
                                        davName = ""
                                        davUrl = ""
                                        davUser = ""
                                        davPass = ""
                                        davNameAutoFilled = false
                                    }
                                }
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "smb_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SMB / 映射网络驱动器 (${smbConnections.size})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = win11.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Win11DialogButton(
                                        label = "添加 SMB 连接",
                                        win11 = win11,
                                        onClick = onAddSmb
                                    )
                                }
                            }
                            if (smbConnections.isEmpty()) {
                                item(key = "smb_empty") {
                                    Text("尚未配置 SMB 连接", fontSize = 12.sp, color = win11.textSecondary)
                                }
                            } else {
                                items(
                                    items = smbConnections,
                                    key = { "rc_smb_${it.id}" },
                                    contentType = { "rc_smb" }
                                ) { conn ->
                                    RemoteConnectionRow(
                                        title = "${conn.displayName} (${conn.driveLetter})",
                                        subtitle = conn.uncDisplay,
                                        badge = "SMB",
                                        onOpen = {
                                            requestClose()
                                            actions.navigateTo(conn.rootSmbPath)
                                        },
                                        onEdit = { onEditSmb(conn) },
                                        onDelete = { actions.removeSmbConnection(conn.id) }
                                    )
                                }
                            }

                            item(key = "dav_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "WebDAV (${webDavConnections.size})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = win11.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Win11DialogButton(
                                        label = "添加 WebDAV 连接",
                                        win11 = win11,
                                        primary = true,
                                        onClick = {
                                            davId = ""
                                            davName = ""
                                            davUrl = ""
                                            davUser = ""
                                            davPass = ""
                                            davNameAutoFilled = false
                                            message = null
                                            showDavForm = true
                                        }
                                    )
                                }
                            }
                            if (webDavConnections.isEmpty()) {
                                item(key = "dav_empty") {
                                    Text(
                                        "尚未配置 WebDAV 连接。可连接 NAS、Nextcloud、Alist、WinExplorer 本机共享（WebDAV）等。",
                                        fontSize = 12.sp,
                                        color = win11.textSecondary
                                    )
                                }
                            } else {
                                items(
                                    items = webDavConnections,
                                    key = { "rc_dav_${it.id}" },
                                    contentType = { "rc_dav" }
                                ) { conn ->
                                    RemoteConnectionRow(
                                        title = conn.displayName,
                                        subtitle = conn.baseUrl,
                                        badge = "WebDAV",
                                        onOpen = {
                                            requestClose()
                                            actions.navigateTo(conn.rootPath)
                                        },
                                        onEdit = {
                                            davId = conn.id
                                            davName = conn.displayName
                                            davUrl = conn.baseUrl
                                            davUser = conn.username
                                            davPass = conn.password
                                            davNameAutoFilled = false
                                            message = null
                                            showDavForm = true
                                        },
                                        onDelete = { actions.removeWebDavConnection(conn.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteConnectionRow(
    title: String,
    subtitle: String,
    badge: String,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.contentSurfaceAlt, RoundedCornerShape(4.dp))
            .border(1.dp, win11.border, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = badge,
                fontSize = 10.sp,
                color = win11.accent,
                modifier = Modifier
                    .background(win11.selectionFill.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = win11.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Win11DialogButton(label = "打开", win11 = win11, onClick = onOpen)
            Win11DialogButton(label = "编辑", win11 = win11, onClick = onEdit)
            Win11DialogButton(label = "删除", win11 = win11, danger = true, onClick = onDelete)
        }
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
