package com.wallsync.livewallpaper.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.data.model.WallpaperItem
import com.wallsync.livewallpaper.ui.components.FirebaseNoticeCard
import com.wallsync.livewallpaper.ui.components.SetupBanner
import com.wallsync.livewallpaper.ui.components.WallpaperCard
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.ObsidianBg
import com.wallsync.livewallpaper.ui.theme.ObsidianCard
import com.wallsync.livewallpaper.ui.theme.ObsidianOutline
import com.wallsync.livewallpaper.ui.theme.VioletPrimary
import com.wallsync.livewallpaper.ui.viewmodel.WallSyncUiState

private val REPORT_REASONS = listOf(
    "Inappropriate or explicit content",
    "Spam or repetitive upload",
    "Copyrighted media",
    "Broken or corrupted video"
)

@Composable
fun GalleryScreen(
    state: WallSyncUiState,
    onActivateWallpaper: () -> Unit,
    onApplyWallpaper: (WallpaperItem) -> Unit,
    onReportWallpaper: (WallpaperItem, String) -> Unit,
    onGoToUpload: () -> Unit,
    onRetryFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    var itemToReport by remember { mutableStateOf<WallpaperItem?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "WallSync",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Shared live wallpaper feed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live status pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (state.isServiceActive) EmeraldActive.copy(alpha = 0.14f)
                            else ObsidianCard
                        )
                        .border(
                            1.dp,
                            if (state.isServiceActive) EmeraldActive.copy(alpha = 0.5f)
                            else ObsidianOutline,
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (state.isServiceActive) EmeraldActive else CyanSecondary)
                    )
                    Text(
                        text = if (state.isServiceActive) "Live Active" else "Setup Needed",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isServiceActive) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // One-time setup banner when DynamicLiveWallpaperService is not yet active
        if (!state.isServiceActive) {
            item(span = { GridItemSpan(2) }) {
                SetupBanner(onActivateClick = onActivateWallpaper)
            }
        } else if (!state.activeCaption.isNullOrBlank()) {
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianCard)
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldActive,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Now playing: ${state.activeCaption}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Friendly notice when google-services.json isn't bundled yet
        if (!state.isFirebaseConfigured) {
            item(span = { GridItemSpan(2) }) {
                FirebaseNoticeCard()
            }
        }

        // Section title
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Community History",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (state.autoUpdateEnabled) "Auto-sync ON" else "Manual",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.autoUpdateEnabled) CyanSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Feed states
        when {
            !state.isFirebaseConfigured -> {
                item(span = { GridItemSpan(2) }) {
                    EmptyFeedCard(
                        title = "Test locally right away",
                        subtitle = "Open the Upload tab to pick any 15s MP4/WebM video from your gallery and preview it on your live wallpaper.",
                        ctaLabel = "Pick a Local Video",
                        onCtaClick = onGoToUpload
                    )
                }
            }

            state.isFeedLoading -> {
                item(span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = VioletPrimary)
                    }
                }
            }

            state.feedError != null -> {
                item(span = { GridItemSpan(2) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(ObsidianCard)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Could not load feed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.feedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = onRetryFeed) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }

            state.feed.isEmpty() -> {
                item(span = { GridItemSpan(2) }) {
                    EmptyFeedCard(
                        title = "No wallpapers yet",
                        subtitle = "Be the first to share a live wallpaper! Every connected device will update automatically.",
                        ctaLabel = "Upload First Wallpaper",
                        onCtaClick = onGoToUpload
                    )
                }
            }

            else -> {
                items(state.feed, key = { it.id }) { item ->
                    WallpaperCard(
                        item = item,
                        isActive = item.id == state.activeWallpaperId,
                        isApplying = item.id == state.applyingWallpaperId,
                        onApplyClick = { onApplyWallpaper(item) },
                        onReportClick = { itemToReport = item }
                    )
                }
            }
        }
    }

    itemToReport?.let { target ->
        ReportWallpaperDialog(
            caption = target.caption.ifBlank { "Community Loop" },
            onDismiss = { itemToReport = null },
            onSubmit = { reason ->
                onReportWallpaper(target, reason)
                itemToReport = null
            }
        )
    }
}

@Composable
private fun EmptyFeedCard(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCtaClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianOutline.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(VioletPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = VioletPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onCtaClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = VioletPrimary,
                contentColor = ObsidianBg
            )
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = ctaLabel, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ReportWallpaperDialog(
    caption: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var selectedReason by remember { mutableStateOf(REPORT_REASONS.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = {
            Text(text = "Report \"$caption\"?")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "This item will be hidden from your feed immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                REPORT_REASONS.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
