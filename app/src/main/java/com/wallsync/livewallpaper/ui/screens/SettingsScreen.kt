package com.wallsync.livewallpaper.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.ValidatedVideo
import com.wallsync.livewallpaper.ui.components.GlassPanel
import com.wallsync.livewallpaper.ui.components.GradientActionButton
import com.wallsync.livewallpaper.ui.components.IconMedallion
import com.wallsync.livewallpaper.ui.components.PulsingDot
import com.wallsync.livewallpaper.ui.components.ScreenHeader
import com.wallsync.livewallpaper.ui.components.SectionDivider
import com.wallsync.livewallpaper.ui.theme.AmberContainer
import com.wallsync.livewallpaper.ui.theme.AmberWarn
import com.wallsync.livewallpaper.ui.theme.CyanContainer
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.EmeraldContainer
import com.wallsync.livewallpaper.ui.theme.EyebrowTextStyle
import com.wallsync.livewallpaper.ui.theme.ObsidianBg
import com.wallsync.livewallpaper.ui.theme.ObsidianCard
import com.wallsync.livewallpaper.ui.theme.ObsidianOutline
import com.wallsync.livewallpaper.ui.theme.TabularNumberStyle
import com.wallsync.livewallpaper.ui.theme.TextMuted
import com.wallsync.livewallpaper.ui.theme.VioletContainer
import com.wallsync.livewallpaper.ui.theme.VioletPrimary
import com.wallsync.livewallpaper.ui.viewmodel.WallSyncUiState

private const val CACHE_BUDGET_BYTES = 40f * 1024f * 1024f

@Composable
fun SettingsScreen(
    state: WallSyncUiState,
    onActivateWallpaper: () -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cacheRatio = (state.cacheSizeBytes.toFloat() / CACHE_BUDGET_BYTES).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ScreenHeader(
            eyebrow = "Control Center",
            title = "Sync & Engine",
            subtitle = "Fine-tune background updates and ExoPlayer cache"
        )

        // Engine Hero Status Card
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 26.dp,
            contentPadding = 18.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconMedallion(
                        icon = Icons.Rounded.AutoAwesome,
                        tint = if (state.isServiceActive) EmeraldActive else CyanSecondary,
                        containerColor = if (state.isServiceActive) EmeraldContainer else CyanContainer,
                        size = 46.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            PulsingDot(
                                color = if (state.isServiceActive) EmeraldActive else AmberWarn,
                                isPulsing = state.isServiceActive,
                                size = 6.dp
                            )
                            Text(
                                text = if (state.isServiceActive) "ENGINE ACTIVE" else "ENGINE INACTIVE",
                                style = EyebrowTextStyle,
                                color = if (state.isServiceActive) EmeraldActive else AmberWarn
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (state.isServiceActive) {
                                "DynamicLiveWallpaperService is running"
                            } else {
                                "Activation required once"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.isServiceActive) {
                                "Hot-swaps local video automatically on each new upload."
                            } else {
                                "Confirm once in Android's wallpaper picker to enable auto-sync."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                GradientActionButton(
                    text = if (state.isServiceActive) "Preview Live Wallpaper" else "Activate Live Wallpaper",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = onActivateWallpaper
                )
            }
        }

        // Sync Preferences
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "SYNC PREFERENCES",
                style = EyebrowTextStyle,
                color = VioletPrimary
            )
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = 4.dp
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                    TogglePreferenceRow(
                        icon = Icons.Rounded.Sync,
                        tint = VioletPrimary,
                        container = VioletContainer,
                        title = "Auto-Update Wallpaper",
                        subtitle = "Download & apply new uploads silently",
                        checked = state.autoUpdateEnabled,
                        onCheckedChange = onToggleAutoUpdate
                    )
                    SectionDivider()
                    TogglePreferenceRow(
                        icon = Icons.Rounded.Wifi,
                        tint = CyanSecondary,
                        container = CyanContainer,
                        title = "Wi-Fi Only Downloads",
                        subtitle = "Save mobile data on metered networks",
                        checked = state.wifiOnlyDownloads,
                        onCheckedChange = onToggleWifiOnly
                    )
                }
            }
        }

        // Storage meter card
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "LOCAL STORAGE",
                style = EyebrowTextStyle,
                color = VioletPrimary
            )
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Video Cache",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Auto-pruned to latest ${Constants.MAX_RETAINED_VIDEOS} loops",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${ValidatedVideo.formatFileSize(state.cacheSizeBytes)} / 40 MB",
                            style = TabularNumberStyle,
                            color = CyanSecondary
                        )
                    }

                    LinearProgressIndicator(
                        progress = { cacheRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = CyanSecondary,
                        trackColor = ObsidianOutline
                    )

                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clean Unused Cache", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 2x2 Diagnostics grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "SYSTEM STATUS",
                style = EyebrowTextStyle,
                color = VioletPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryTile(
                    icon = if (state.isFirebaseConfigured) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    label = "CLOUD SYNC",
                    value = if (state.isFirebaseConfigured) "Connected" else "Local Mode",
                    accent = if (state.isFirebaseConfigured) EmeraldActive else AmberWarn,
                    container = if (state.isFirebaseConfigured) EmeraldContainer else AmberContainer,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = Icons.Rounded.Memory,
                    label = "RENDERER",
                    value = "Media3 Exo",
                    accent = VioletPrimary,
                    container = VioletContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryTile(
                    icon = Icons.Rounded.NotificationsActive,
                    label = "FCM TOPIC",
                    value = Constants.FCM_TOPIC_GLOBAL,
                    accent = CyanSecondary,
                    container = CyanContainer,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = Icons.Rounded.Sync,
                    label = "RETENTION",
                    value = "${Constants.MAX_RETAINED_VIDEOS} loops max",
                    accent = VioletPrimary,
                    container = VioletContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TogglePreferenceRow(
    icon: ImageVector,
    tint: Color,
    container: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconMedallion(icon = icon, tint = tint, containerColor = container, size = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = VioletPrimary,
                uncheckedBorderColor = ObsidianOutline
            )
        )
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianCard.copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconMedallion(icon = icon, tint = accent, containerColor = container, size = 34.dp)
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
