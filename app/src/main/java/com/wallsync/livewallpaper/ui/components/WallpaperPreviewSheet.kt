package com.wallsync.livewallpaper.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.core.ValidatedVideo
import com.wallsync.livewallpaper.data.model.WallpaperItem
import com.wallsync.livewallpaper.ui.theme.CoralError
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.ObsidianCard
import com.wallsync.livewallpaper.ui.theme.ObsidianOutline
import com.wallsync.livewallpaper.ui.theme.ObsidianSurface
import com.wallsync.livewallpaper.ui.theme.TabularNumberStyle
import com.wallsync.livewallpaper.ui.theme.TextMuted
import com.wallsync.livewallpaper.ui.theme.VioletPrimary

/**
 * Interactive preview bottom sheet letting users watch the full looping Media3 video
 * inside a phone-proportioned frame before committing it as their live wallpaper.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperPreviewSheet(
    item: WallpaperItem,
    isActive: Boolean,
    isApplying: Boolean,
    onDismiss: () -> Unit,
    onApplyClick: () -> Unit,
    onReportClick: () -> Unit,
    onDeleteLocalClick: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLocal = item.status == "local"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        scrimColor = Color.Black.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered phone-frame looping video preview (TextureView-backed)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .aspectRatio(0.56f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black)
                    .border(
                        width = 2.dp,
                        color = if (isActive) EmeraldActive.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                VideoPreviewPlayer(videoUri = Uri.parse(item.videoUrl))

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .width(58.dp)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                )

                if (isActive) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(1.dp, EmeraldActive.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldActive,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Currently Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldActive
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = item.caption.ifBlank { if (isLocal) "My Local Loop" else "Community Loop" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isLocal) {
                    "Saved on this device • ${formatRelativeTime(item.timestamp)}"
                } else {
                    "Shared by @${item.shortUploaderId} • ${formatRelativeTime(item.timestamp)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isLocal) CyanSecondary else VioletPrimary
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3-column spec strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpecStatTile(
                    label = "DURATION",
                    value = if (item.durationMs > 0L) ValidatedVideo.formatDuration(item.durationMs) else "Auto",
                    modifier = Modifier.weight(1f)
                )
                SpecStatTile(
                    label = "SIZE",
                    value = if (item.fileSizeBytes > 0L) ValidatedVideo.formatFileSize(item.fileSizeBytes) else "Auto",
                    modifier = Modifier.weight(1f)
                )
                SpecStatTile(
                    label = "FORMAT",
                    value = when {
                        item.mimeType.contains("webm", true) -> "WebM"
                        item.mimeType.contains("quicktime", true) -> "MOV"
                        item.mimeType.contains("matroska", true) -> "MKV"
                        else -> "MP4"
                    },
                    valueColor = CyanSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            GradientActionButton(
                text = when {
                    isApplying -> "Downloading & Applying…"
                    isActive -> "Re-apply Live Wallpaper"
                    else -> "Set as Live Wallpaper"
                },
                icon = Icons.Rounded.AutoAwesome,
                enabled = !isApplying,
                onClick = onApplyClick
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (isLocal && onDeleteLocalClick != null) {
                TextButton(onClick = onDeleteLocalClick) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = CoralError,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Remove from device",
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralError
                    )
                }
            } else {
                TextButton(onClick = onReportClick) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Report this wallpaper",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = TabularNumberStyle,
            color = valueColor
        )
    }
}
