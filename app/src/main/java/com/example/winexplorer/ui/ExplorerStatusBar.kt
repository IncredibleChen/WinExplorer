package com.example.winexplorer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ClipboardMode
import com.example.winexplorer.ClipboardState
import com.example.winexplorer.FileItemParcel
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.ShizukuConnectionState
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DocBlue
import com.example.winexplorer.ui.theme.Win11SuccessGreen
import com.example.winexplorer.ui.theme.Win11WarningAmber

@Composable
internal fun ExplorerStatusBar(
    totalCount: Int,
    selectedItems: List<FileItemParcel>,
    isThisPc: Boolean,
    isNetwork: Boolean,
    lanShareStatus: LanShareStatus,
    clipboard: ClipboardState,
    shizukuState: ShizukuConnectionState,
    serverUid: Int,
    isCompact: Boolean
) {
    val win11 = LocalWin11Colors.current
    val unitLabel = when {
        isThisPc -> "个驱动器"
        isNetwork -> "个网络项目"
        else -> "个项目"
    }
    val selectedFilesSize = selectedItems.filter { !it.isDirectory }.sumOf { it.size }
    val selectedText = when {
        isThisPc || isNetwork || selectedItems.isEmpty() -> ""
        selectedItems.any { !it.isDirectory } ->
            "  |  已选择 ${selectedItems.size} 个项目 (${formatFileSize(selectedFilesSize)})"
        else -> "  |  已选择 ${selectedItems.size} 个文件夹"
    }
    val clipboardText = if (!clipboard.isEmpty && !isCompact) {
        val op = if (clipboard.mode == ClipboardMode.CUT) "剪切" else "复制"
        "  |  剪贴板: 已$op ${clipboard.items.size} 项"
    } else {
        ""
    }

    val shizukuBadge: Pair<Color, String>? = when (shizukuState) {
        ShizukuConnectionState.CONNECTED -> {
            val uidLabel = when (serverUid) {
                0 -> "Root UID 0"
                2000 -> "Shell UID 2000"
                else -> "UID $serverUid"
            }
            Win11SuccessGreen to "Shizuku 已连接 ($uidLabel)"
        }
        ShizukuConnectionState.PERMISSION_REQUIRED -> Win11DocBlue to "Shizuku 待授权"
        ShizukuConnectionState.BINDING -> null
        ShizukuConnectionState.NOT_RUNNING -> Win11WarningAmber to "Shizuku 未运行"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(win11.toolbarBackground)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$totalCount $unitLabel$selectedText$clipboardText",
            fontSize = 11.sp,
            color = win11.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (lanShareStatus.isRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Win11SuccessGreen)
                    )
                    Text(
                        text = if (isCompact) "共享 :${lanShareStatus.port}" else "共享中 :${lanShareStatus.port}",
                        fontSize = 11.sp,
                        color = Win11SuccessGreen,
                        maxLines = 1
                    )
                }
            }
            if (shizukuBadge != null) {
                val (badgeColor, badgeText) = shizukuBadge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeText,
                        fontSize = 11.sp,
                        color = win11.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
