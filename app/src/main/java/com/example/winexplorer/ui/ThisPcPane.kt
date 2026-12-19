package com.example.winexplorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.winexplorer.R
import com.example.winexplorer.SmbConnectionConfig
import com.example.winexplorer.StorageVolumeParcel
import com.example.winexplorer.formatFileSize
import com.example.winexplorer.ui.theme.LocalWin11Colors
import com.example.winexplorer.ui.theme.Win11DangerRed

@Composable
fun ThisPcDrivesPane(
    volumes: List<StorageVolumeParcel>,
    onOpenVolume: (StorageVolumeParcel) -> Unit,
    onRefreshVolumes: () -> Unit,
    modifier: Modifier = Modifier,
    smbConnections: List<SmbConnectionConfig> = emptyList(),
    onEjectVolume: (StorageVolumeParcel) -> Unit = {},
    onOpenSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onEditSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onDisconnectSmbConnection: (SmbConnectionConfig) -> Unit = {},
    onOpenMapNetworkDrive: () -> Unit = {},
    onBlankContextMenu: (Offset) -> Unit = {}
) {
    val win11 = LocalWin11Colors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(win11.contentSurface)
            .blankAreaPointerHandling(
                key = "this_pc",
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
            Text(
                text = "设备和驱动器 (${volumes.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = win11.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Win11DialogButton(
                    label = "映射网络驱动器",
                    win11 = win11,
                    onClick = onOpenMapNetworkDrive,
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.AddLink,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                Win11DialogButton(
                    label = "扫描设备",
                    win11 = win11,
                    onClick = onRefreshVolumes,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 236.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                items = volumes,
                key = { it.path },
                contentType = { "drive_tile" }
            ) { volume ->
                DriveTileCard(
                    volume = volume,
                    onClick = { onOpenVolume(volume) },
                    onEject = if (!volume.isPrimary && volume.isRemovable) {
                        { onEjectVolume(volume) }
                    } else {
                        null
                    }
                )
            }
            if (smbConnections.isNotEmpty()) {
                item(
                    key = "__network_locations_header__",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "section_header"
                ) {
                    Text(
                        text = "网络位置 (${smbConnections.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = win11.textPrimary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(
                    items = smbConnections,
                    key = { "this_pc_smb_${it.id}" },
                    contentType = { "smb_drive_tile" }
                ) { conn ->
                    SmbDriveTileCard(
                        connection = conn,
                        onOpen = { onOpenSmbConnection(conn) },
                        onEdit = { onEditSmbConnection(conn) },
                        onDisconnect = { onDisconnectSmbConnection(conn) }
                    )
                }
            }
            item(
                key = "__this_pc_blank_tail__",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "blank_tail"
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
            }
        }
    }
}

@Composable
internal fun DriveTileCard(
    volume: StorageVolumeParcel,
    onClick: () -> Unit,
    onEject: (() -> Unit)? = null
) {
    val win11 = LocalWin11Colors.current
    val lowerLabel = volume.label.lowercase().replace(" ", "")
    val iconRes = when {
        volume.isPrimary -> R.drawable.win11_ic_drive_primary
        "usb" in lowerLabel || "u盘" in lowerLabel || "otg" in lowerLabel -> R.drawable.win11_ic_drive_usb
        volume.isRemovable -> R.drawable.win11_ic_drive_removable
        else -> R.drawable.win11_ic_drive_root
    }
    val barColor = if (volume.usedFraction > 0.9f) Win11DangerRed else Color(0xFF26A0DA)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = win11.contentSurfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, win11.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = volume.label,
                modifier = Modifier.size(40.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = volume.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = win11.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Windows 11 风格蓝色容量进度条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (win11.isDark) Color(0xFF3C3C3C) else Color(0xFFE0E0E0))
                        .border(0.5.dp, win11.border, RoundedCornerShape(2.dp))
                ) {
                    if (volume.totalBytes > 0L) {
                        val barFraction = if (volume.usedBytes <= 0L) {
                            0f
                        } else {
                            volume.usedFraction.coerceIn(0.01f, 1f)
                        }
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barFraction)
                                    .background(barColor)
                            )
                        }
                    }
                }
                Text(
                    text = if (volume.totalBytes > 0L) {
                        // 用与进度条同一份口径（total - used）显示可用容量，保证文字与比例一致
                        val safeAvailable = (volume.totalBytes - volume.usedBytes).coerceAtLeast(0L)
                        "${formatFileSize(safeAvailable)} 可用，共 ${formatFileSize(volume.totalBytes)}"
                    } else {
                        "容量信息不可用"
                    },
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = win11.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onEject != null) {
                Win11DialogButton(
                    label = "弹出",
                    win11 = win11,
                    onClick = onEject
                )
            }
        }
    }
}
