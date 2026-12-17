package com.example.winexplorer.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.ExplorerUiState
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.QuickAccessEntry
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.displayName
import com.example.winexplorer.ui.theme.LocalWin11Colors

@Composable
internal fun QuickAccessSidebar(
    entries: List<QuickAccessEntry>,
    volumes: List<StorageVolumeParcel>,
    smbConnections: List<SmbConnectionConfig>,
    lanShareStatus: LanShareStatus,
    currentPath: String,
    onSelectPath: (String) -> Unit,
    modifier: Modifier = Modifier,
    recentFolders: List<String> = emptyList(),
    showRecentFiles: Boolean = true,
    showNetwork: Boolean = true
) {
    val win11 = LocalWin11Colors.current
    val externalVolumes = volumes.filter { !it.isPrimary }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(win11.sidebarBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "快速访问",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = win11.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )

        entries.forEach { entry ->
            val selected = currentPath.trimEnd('/') == entry.path.trimEnd('/') ||
                (entry.path == "/" && currentPath == "/")
            val iconRes = when (entry.iconKey) {
                "this_pc" -> R.drawable.win11_ic_this_pc
                "home" -> R.drawable.win11_ic_drive_primary
                "android_data", "android_obb" -> R.drawable.win11_ic_folder_android
                "download" -> R.drawable.win11_ic_folder_downloads
                "pictures" -> R.drawable.win11_ic_folder_pictures
                "documents" -> R.drawable.win11_ic_folder_documents
                else -> R.drawable.win11_ic_drive_root
            }
            SidebarNavItem(
                label = entry.label,
                iconRes = iconRes,
                selected = selected,
                onClick = { onSelectPath(entry.path) }
            )
        }

        if (externalVolumes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "外置设备 (${externalVolumes.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            externalVolumes.forEach { vol ->
                val selected = currentPath.trimEnd('/') == vol.path.trimEnd('/')
                val lower = vol.label.lowercase().replace(" ", "")
                val iconRes = if ("usb" in lower || "u盘" in lower || "otg" in lower) {
                    R.drawable.win11_ic_drive_usb
                } else {
                    R.drawable.win11_ic_drive_removable
                }
                SidebarNavItem(
                    label = vol.label,
                    iconRes = iconRes,
                    selected = selected,
                    onClick = { onSelectPath(vol.path) }
                )
            }
        }

        if (showRecentFiles && recentFolders.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "最近访问",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            recentFolders.take(6).forEach { path ->
                val selected = currentPath.trimEnd('/') == path.trimEnd('/')
                val label = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
                SidebarNavItem(
                    label = label,
                    iconRes = R.drawable.win11_ic_folder_documents,
                    selected = selected,
                    onClick = { onSelectPath(path) }
                )
            }
        }

        // Windows 11 风格“网络”分支（网络首页 + 已映射 SMB 驱动器 + 本机共享状态）
        if (showNetwork) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "网络与共享",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            SidebarNavItem(
                label = if (lanShareStatus.isRunning) "网络 (共享中)" else "网络",
                iconRes = R.drawable.win11_ic_network,
                selected = currentPath == ExplorerUiState.NETWORK_PATH,
                onClick = { onSelectPath(ExplorerUiState.NETWORK_PATH) }
            )
            smbConnections.forEach { conn ->
                val selected = currentPath.startsWith("${ExplorerUiState.SMB_PREFIX}${conn.id}/")
                SidebarNavItem(
                    label = "${conn.displayName} (${conn.driveLetter})",
                    iconRes = R.drawable.win11_ic_network_drive,
                    selected = selected,
                    onClick = { onSelectPath(conn.rootSmbPath) }
                )
            }
        }
    }
}

@Composable
internal fun SidebarNavItem(
    label: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val win11 = LocalWin11Colors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> win11.selectionFill
        hovered -> win11.hoverFill
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .hoverable(interactionSource)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(win11.accent)
            )
        }
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = win11.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
