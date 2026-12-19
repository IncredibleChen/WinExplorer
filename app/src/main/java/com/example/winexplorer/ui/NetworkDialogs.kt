package com.example.winexplorer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.ShareHelpLogic
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import kotlinx.coroutines.launch
import java.util.UUID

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
                    Win11TextField(
                        value = driveLetter,
                        onValueChange = { if (it.length <= 4) driveLetter = it },
                        label = "驱动器号",
                        win11 = win11,
                        modifier = Modifier.width(96.dp)
                    )
                    Win11TextField(
                        value = host,
                        onValueChange = {
                            host = it
                            testResultMsg = null
                        },
                        label = "服务器 IP / 主机名",
                        placeholder = "192.168.1.10",
                        win11 = win11,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Win11TextField(
                        value = shareName,
                        onValueChange = {
                            shareName = it
                            testResultMsg = null
                        },
                        label = "共享文件夹名称",
                        placeholder = "例如 Shared / Users",
                        win11 = win11,
                        modifier = Modifier.weight(1f)
                    )
                    Win11TextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = "端口",
                        win11 = win11,
                        modifier = Modifier.width(86.dp)
                    )
                }
                Win11TextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = "显示别名（可选）",
                    placeholder = "例如 客厅电脑 / 办公 NAS",
                    win11 = win11,
                    modifier = Modifier.fillMaxWidth()
                )

                Win11CheckRow(
                    label = "使用来宾 / 匿名凭据（无需账号密码）",
                    checked = isGuest,
                    win11 = win11,
                    onCheckedChange = { isGuest = it }
                )

                AnimatedVisibility(
                    visible = !isGuest,
                    enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(110)) + shrinkVertically(tween(140))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Win11TextField(
                            value = username,
                            onValueChange = { username = it },
                            label = "Windows 用户名",
                            win11 = win11,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Win11TextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "密码",
                            isPassword = !passwordVisible,
                            win11 = win11,
                            trailingIcon = {
                                Win11IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    buttonSize = 28.dp
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Win11TextField(
                            value = domain,
                            onValueChange = { domain = it },
                            label = "域 / 工作组（可选）",
                            win11 = win11,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                val feedback = testResultMsg
                AnimatedVisibility(
                    visible = feedback != null,
                    enter = fadeIn(tween(160)) + expandVertically(tween(170)),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(130))
                ) {
                    if (feedback != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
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
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Win11DialogButton(
                    label = "测试连接",
                    win11 = win11,
                    enabled = !testing,
                    loading = testing,
                    onClick = {
                        val cfg = buildConfig()
                        if (cfg.host.isBlank() || cfg.shareName.isBlank()) {
                            testResultMsg = false to "请先填写服务器地址与共享文件夹名称"
                            return@Win11DialogButton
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
                )
                Win11DialogButton(
                    label = "完成并连接",
                    win11 = win11,
                    primary = true,
                    onClick = {
                        val cfg = buildConfig()
                        if (cfg.host.isBlank() || cfg.shareName.isBlank()) {
                            testResultMsg = false to "请先填写服务器地址与共享文件夹名称"
                            return@Win11DialogButton
                        }
                        onSaveConnection(cfg)
                        dismissAnimated()
                    }
                )
            }
        },
        dismissButton = {
            Win11DialogButton(
                label = "取消",
                win11 = win11,
                onClick = dismissAnimated
            )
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
            when {
                clean.isEmpty() || clean == "/" -> "根目录"
                clean == "/storage/emulated/0" -> "内部存储"
                else -> clean.substringAfterLast('/').ifBlank { "手机共享" }
            }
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
                                    Win11IconButton(onClick = { onCopyText(url) }, buttonSize = 28.dp) {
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
                    Win11TextField(
                        value = shareName,
                        onValueChange = { shareName = it },
                        label = "共享名称",
                        win11 = win11,
                        modifier = Modifier.weight(1f)
                    )
                    Win11TextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = "端口",
                        win11 = win11,
                        modifier = Modifier.width(88.dp)
                    )
                }

                // 权限级别（对应 Windows 读取 / 读取和写入）
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("共享权限级别", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = win11.textPrimary)
                    Win11RadioRow(
                        label = "读取（电脑仅可浏览与下载）",
                        selected = !allowWrite,
                        win11 = win11,
                        onClick = { allowWrite = false }
                    )
                    Win11RadioRow(
                        label = if (isSelectedFilesMode) "读取和写入（仅共享整个文件夹时可用）" else "读取和写入（允许电脑上传、新建文件夹、删除）",
                        selected = allowWrite,
                        win11 = win11,
                        enabled = !isSelectedFilesMode,
                        onClick = { if (!isSelectedFilesMode) allowWrite = true }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("受密码保护的共享", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Win11Switch(
                        checked = requirePassword,
                        onCheckedChange = { checked ->
                            requirePassword = checked
                            // 开启密码保护时自动生成一个可读随机密码，用户无需手动填写（仍可修改）
                            if (checked && password.isBlank()) {
                                password = ShareHelpLogic.generateSharePassword()
                            }
                        },
                        win11 = win11
                    )
                }

                AnimatedVisibility(
                    visible = requirePassword,
                    enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(110)) + shrinkVertically(tween(140))
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Win11TextField(
                            value = username,
                            onValueChange = { username = it },
                            label = "用户名",
                            win11 = win11,
                            modifier = Modifier.weight(1f)
                        )
                        Win11TextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "访问密码",
                            win11 = win11,
                            isPassword = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (shareableFiles.isNotEmpty()) {
                    HorizontalDivider(color = win11.border)
                    Win11DialogButton(
                        label = "通过 Android 系统分享 / 附近分享发送 (${shareableFiles.size} 个文件)",
                        win11 = win11,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        onClick = {
                            onSystemShare(shareableFiles)
                            dismissAnimated()
                        }
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lanShareStatus.isRunning) {
                    Win11DialogButton(
                        label = "停止共享",
                        win11 = win11,
                        danger = true,
                        onClick = onStopLanShare
                    )
                }
                Win11DialogButton(
                    label = if (lanShareStatus.isRunning) "重启并应用设置" else "启动局域网共享",
                    win11 = win11,
                    primary = true,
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
                )
            }
        },
        dismissButton = {
            Win11DialogButton(
                label = "关闭",
                win11 = win11,
                onClick = dismissAnimated
            )
        }
    )
}
