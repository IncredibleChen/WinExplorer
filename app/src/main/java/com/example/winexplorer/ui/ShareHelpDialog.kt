package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ShareHelpLogic
import com.example.winexplorer.ui.theme.LocalWin11Colors

/**
 * 「在 Windows 中挂载此共享」帮助对话框：
 * - 展示本机共享 URL 与可复制的 net use 命令行映射命令；
 * - 给出 Windows 11 报「输入的文件夹似乎无效」时最关键的 WebClient 服务启动命令，
 *   以及开启共享密码时需要的 BasicAuthLevel 明文 HTTP 放行命令（含安全提示）；
 * - 保持 Win11 8dp 浮层圆角 / 1dp 细边 / 无涟漪按钮风格。
 */
@Composable
fun WindowsMountHelpDialog(
    url: String,
    username: String,
    requirePassword: Boolean,
    onCopyText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val netUseCommand = remember(url, username, requirePassword) {
        ShareHelpLogic.buildNetUseCommand(
            url = url,
            username = username.ifBlank { "win" },
            password = if (requirePassword) "<密码>" else ""
        )
    }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 700.dp) 620.dp else maxWidth
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .heightIn(max = (maxHeight * 0.9f).coerceAtLeast(320.dp)),
                shape = RoundedCornerShape(8.dp),
                color = win11.contentSurface,
                border = BorderStroke(1.dp, win11.border),
                shadowElevation = 16.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "在 Windows 中挂载此共享",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = win11.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "WebDAV · 资源管理器「添加一个网络位置」或「映射网络驱动器」",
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

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = win11.contentSurfaceAlt,
                            border = BorderStroke(1.dp, win11.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "共享地址",
                                        fontSize = 10.sp,
                                        color = win11.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = url,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        color = win11.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Win11DialogButton(
                                    label = "复制地址",
                                    win11 = win11,
                                    onClick = { onCopyText(url) },
                                    leadingIcon = {
                                        androidx.compose.material3.Icon(
                                            AppIcons.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }

                        HelpStepRow(1, "确认电脑与手机连接同一局域网（同一 Wi-Fi，非访客网络），Windows 网络配置文件设为「专用网络」。")
                        HelpStepRow(2, "在「此电脑」右键选择「添加一个网络位置」，粘贴上方地址；也可以管理员命令行直接映射（出错时会给出具体错误码）：")
                        HelpCommandRow(command = netUseCommand, onCopy = { onCopyText(netUseCommand) })
                        HelpStepRow(3, "若提示「输入的文件夹似乎无效」，多为 Windows 默认未启动 WebDAV 重定向器服务（WebClient）。在管理员 PowerShell 执行：")
                        HelpCommandRow(
                            command = ShareHelpLogic.PS_START_WEB_CLIENT,
                            onCopy = { onCopyText(ShareHelpLogic.PS_START_WEB_CLIENT) }
                        )
                        if (requirePassword) {
                            HelpStepRow(4, "当前共享开启了密码保护。Windows 默认禁止通过明文 http:// 发送 Basic 凭据；在可信局域网内可执行以下命令放行并重启服务（凭据会明文传输，公网请改用 HTTPS）：")
                            HelpCommandRow(
                                command = ShareHelpLogic.CMD_ALLOW_BASIC_HTTP,
                                onCopy = { onCopyText(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP) }
                            )
                            HelpCommandRow(
                                command = ShareHelpLogic.PS_RESTART_WEB_CLIENT,
                                onCopy = { onCopyText(ShareHelpLogic.PS_RESTART_WEB_CLIENT) }
                            )
                        }
                        Text(
                            text = "仍失败时：用电脑浏览器打开共享地址确认可访问（排除防火墙 / 路由器隔离）；失败后 Windows 会缓存约 60 秒，稍等再试；也可删除「凭据管理器」里该 IP 的旧凭据后重试。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = win11.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpStepRow(index: Int, text: String) {
    val win11 = LocalWin11Colors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(win11.selectionFill.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = index.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.accent,
                maxLines = 1
            )
        }
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = win11.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HelpCommandRow(command: String, onCopy: () -> Unit) {
    val win11 = LocalWin11Colors.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = win11.contentSurfaceAlt,
        border = BorderStroke(1.dp, win11.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = command,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
                color = win11.textPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Win11DialogButton(
                label = "复制",
                win11 = win11,
                onClick = onCopy
            )
        }
    }
}
