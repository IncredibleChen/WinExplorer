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
import androidx.compose.material3.Icon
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
 * - 所有命令均按当前共享地址、用户名、密码（如有）与盘符预填完毕，复制即可运行，无需用户再编辑；
 * - 首推「一键准备并映射」管理员 PowerShell 命令：启动 WebClient（WebDAV 重定向器）、
 *   必要时写入 BasicAuthLevel=2 并重启服务，再执行 net use 映射盘符；
 * - 同时给出仅映射、UNC 备用形式，以及错误 67 / 1272 等常见问题的排查说明。
 */
@Composable
fun WindowsMountHelpDialog(
    url: String,
    username: String,
    password: String,
    requirePassword: Boolean,
    onCopyText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val effectiveUser = username.ifBlank { "win" }
    val effectivePassword = if (requirePassword && password.isNotEmpty()) password else ""
    val oneShotScript = remember(url, effectiveUser, effectivePassword, requirePassword) {
        ShareHelpLogic.buildOneShotMountScript(
            url = url,
            username = effectiveUser,
            password = effectivePassword,
            requirePassword = requirePassword,
            driveLetter = "Z"
        )
    }
    val netUseCommand = remember(url, effectiveUser, effectivePassword) {
        ShareHelpLogic.buildNetUseCommand(
            url = url,
            username = effectiveUser,
            password = effectivePassword,
            driveLetter = "Z"
        )
    }
    val uncCommand = remember(url, effectiveUser, effectivePassword) {
        ShareHelpLogic.buildUncNetUseCommand(
            url = url,
            username = effectiveUser,
            password = effectivePassword,
            driveLetter = "Z"
        )
    }

    Win11DialogHost(onDismissRequest = onDismiss) { requestClose ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogWidth = if (maxWidth >= 720.dp) 660.dp else maxWidth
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
                                text = "WebDAV · 以下命令已按当前共享配置填好参数，复制即可运行",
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
                                        text = if (requirePassword) {
                                            "共享地址（访问账号：$effectiveUser，密码已填入下方命令）"
                                        } else {
                                            "共享地址（未开启密码保护）"
                                        },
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
                                        Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                        }

                        HelpStepRow(1, "确认电脑与手机连接同一局域网（同一 Wi-Fi，非访客网络），并用电脑浏览器打开上方地址，确认能看到共享页面。")
                        HelpStepRow(2, "以管理员身份打开 PowerShell，粘贴并运行下面这条「一键准备并映射」命令（会自动启动 WebDAV 重定向器服务并映射到 Z: 盘）：")
                        HelpCommandRow(
                            command = oneShotScript,
                            highlight = true,
                            onCopy = { onCopyText(oneShotScript) }
                        )
                        Text(
                            text = "若出现「系统错误 67。找不到网络名」：通常是 WebClient 未启动或未以管理员运行，请确认使用管理员 PowerShell 执行上面这条命令；若仍报错，先在浏览器确认地址可达，再执行下面的备用命令。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = win11.textSecondary
                        )
                        HelpStepRow(3, "仅映射（WebClient 已启动时使用）：")
                        HelpCommandRow(command = netUseCommand, onCopy = { onCopyText(netUseCommand) })
                        if (uncCommand != null) {
                            HelpStepRow(4, "备用 UNC 形式（部分 Windows 版本对 http:// 形式的 net use 解析异常时使用）：")
                            HelpCommandRow(command = uncCommand, onCopy = { onCopyText(uncCommand) })
                        }
                        if (requirePassword) {
                            Text(
                                text = "注意：以上命令已包含共享密码（明文），仅在本机使用，请勿截图或转发给他人。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = win11.textSecondary
                            )
                        }
                        Text(
                            text = "其他排查：失败后 Windows 会缓存约 60 秒，请稍等再试；可在「凭据管理器 → Windows 凭据」删除该 IP 的旧记录，或先执行 net use Z: /delete 清理旧映射；映射成功后即可在「此电脑」像本地磁盘一样读写。",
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
private fun HelpCommandRow(
    command: String,
    onCopy: () -> Unit,
    highlight: Boolean = false
) {
    val win11 = LocalWin11Colors.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (highlight) win11.selectionFill.copy(alpha = 0.32f) else win11.contentSurfaceAlt,
        border = BorderStroke(
            1.dp,
            if (highlight) win11.accent.copy(alpha = 0.55f) else win11.border
        ),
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
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Win11DialogButton(
                label = "复制",
                win11 = win11,
                primary = highlight,
                onClick = onCopy
            )
        }
    }
}
