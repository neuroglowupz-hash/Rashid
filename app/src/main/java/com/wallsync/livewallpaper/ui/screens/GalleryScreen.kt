package com.wallsync.livewallpaper.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.data.model.WallpaperItem
import com.wallsync.livewallpaper.ui.components.ActiveEngineHeroCard
import com.wallsync.livewallpaper.ui.components.FirebaseNoticeCard
import com.wallsync.livewallpaper.ui.components.GlassPanel
import com.wallsync.livewallpaper.ui.components.GradientActionButton
import com.wallsync.livewallpaper.ui.components.PulsingDot
import com.wallsync.livewallpaper.ui.components.ScreenHeader
import com.wallsync.livewallpaper.ui.components.SetupBanner
import com.wallsync.livewallpaper.ui.components.WallpaperCard
import com.wallsync.livewallpaper.ui.components.WallpaperPreviewSheet
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.EyebrowTextStyle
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

private enum class FeedFilter(val label: String) {
    ALL("All Loops"),
    SHORT("Quick ≤ 8s"),
    MP4("MP4"),
    WEBM("WebM")
}

@Composable
fun GalleryScreen(
    state: WallSyncUiState,
    onActivateWallpaper: () -> Unit,
    onQuickPickLocalVideo: (android.net.Uri?) -> Unit,
    onApplyWallpaper: (WallpaperItem) -> Unit,
    onDeleteLocalWallpaper: (WallpaperItem) -> Unit,
    onReportWallpaper: (WallpaperItem, String) -> Unit,
    onGoToUpload: () -> Unit,
    onRetryFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var selectedFilter by rememberSaveable { mutableStateOf(FeedFilter.ALL) }
    var itemToPreview by remember { mutableStateOf<WallpaperItem?>(null) }
    var itemToReport by remember { mutableStateOf<WallpaperItem?>(null) }

    // One-tap gallery picker & fallback document picker right on the home screen
    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onQuickPickLocalVideo
    )
    val filesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onQuickPickLocalVideo
    )

    val filteredFeed = remember(state.feed, selectedFilter) {
        when (selectedFilter) {
            FeedFilter.ALL -> state.feed
            FeedFilter.SHORT -> state.feed.filter { it.durationMs in 1..8_000L }
            FeedFilter.MP4 -> state.feed.filter { !it.mimeType.contains("webm", ignoreCase = true) }
            FeedFilter.WEBM -> state.feed.filter { it.mimeType.contains("webm", ignoreCase = true) }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial header + live pulsing status chip
        item(span = { GridItemSpan(2) }) {
            ScreenHeader(
                eyebrow = "Live Studio",
                title = "WallSync",
                subtitle = "Local & community video loops",
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (state.isServiceActive) EmeraldActive.copy(alpha = 0.14f)
                                else ObsidianCard.copy(alpha = 0.9f)
                            )
                            .border(
                                1.dp,
                                if (state.isServiceActive) EmeraldActive.copy(alpha = 0.5f)
                                else Color.White.copy(alpha = 0.14f),
                                RoundedCornerShape(50)
                            )
                            .clickable(onClick = onActivateWallpaper)
                            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PulsingDot(
                            color = if (state.isServiceActive) EmeraldActive else CyanSecondary,
                            isPulsing = state.isServiceActive,
                            size = 6.dp
                        )
                        Text(
                            text = if (state.isServiceActive) "Live" else "Setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isServiceActive) EmeraldActive else Color.White
                        )
                    }
                }
            )
        }

        // Featured Hero Banner: Setup guide or Now Playing engine card
        item(span = { GridItemSpan(2) }) {
            if (!state.isServiceActive) {
                SetupBanner(onActivateClick = onActivateWallpaper)
            } else {
                ActiveEngineHeroCard(
                    caption = state.activeCaption,
                    hasLocalVideo = !state.activeVideoPath.isNullOrBlank(),
                    onPreviewClick = onActivateWallpaper
                )
            }
        }

        // One-tap Local Video Action Bar (always visible & works with ANY video!)
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    enabled = !state.isApplyingLocal,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ObsidianCard,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(48.dp)
                        .border(1.dp, CyanSecondary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                ) {
                    if (state.isApplyingLocal) {
                        CircularProgressIndicator(
                            color = CyanSecondary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = CyanSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Local Video", fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedButton(
                    onClick = { filesPicker.launch(arrayOf("video/*")) },
                    enabled = !state.isApplyingLocal,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Files", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // My Local Wallpapers Library Section
        if (state.localWallpapers.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        text = "ON THIS DEVICE",
                        style = EyebrowTextStyle,
                        color = CyanSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "My Local Wallpapers (${state.localWallpapers.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            items(state.localWallpapers, key = { "local_${it.id}" }) { localItem ->
                WallpaperCard(
                    item = localItem,
                    isActive = localItem.id == state.activeWallpaperId,
                    isApplying = localItem.id == state.applyingWallpaperId,
                    onPreviewClick = { itemToPreview = localItem },
                    onReportClick = {},
                    onDeleteClick = { onDeleteLocalWallpaper(localItem) }
                )
            }
        }

        // Compact notice when Firebase isn't configured yet
        if (!state.isFirebaseConfigured) {
            item(span = { GridItemSpan(2) }) {
                FirebaseNoticeCard()
            }
        }

        // Section heading + sync indicator (Community Feed)
        if (state.isFirebaseConfigured) {
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "RECENT DROPS",
                                style = EyebrowTextStyle,
                                color = VioletPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Community Gallery",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (state.autoUpdateEnabled) CyanSecondary.copy(alpha = 0.14f)
                                    else ObsidianCard
                                )
                                .border(
                                    1.dp,
                                    if (state.autoUpdateEnabled) CyanSecondary.copy(alpha = 0.4f)
                                    else ObsidianOutline,
                                    RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (state.autoUpdateEnabled) "Auto-Sync ON" else "Manual Mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.autoUpdateEnabled) CyanSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (state.feed.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FeedFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) VioletPrimary.copy(alpha = 0.22f)
                                            else ObsidianCard.copy(alpha = 0.78f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) VioletPrimary.copy(alpha = 0.75f)
                                            else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(50)
                                        )
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedFilter = filter
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when {
                state.isFeedLoading -> {
                    item(span = { GridItemSpan(2) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = VioletPrimary, strokeWidth = 2.5.dp)
                        }
                    }
                }

                state.feedError != null -> {
                    item(span = { GridItemSpan(2) }) {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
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
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(onClick = onRetryFeed, shape = RoundedCornerShape(12.dp)) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Try Again")
                                }
                            }
                        }
                    }
                }

                filteredFeed.isEmpty() -> {
                    item(span = { GridItemSpan(2) }) {
                        EmptyFeedCard(
                            title = if (state.feed.isEmpty()) "Drop the first loop" else "No matches for filter",
                            subtitle = if (state.feed.isEmpty()) {
                                "Every phone running WallSync will update silently the moment you publish."
                            } else {
                                "Try switching back to All Loops or share a new wallpaper."
                            },
                            ctaLabel = "Upload Wallpaper",
                            onCtaClick = onGoToUpload
                        )
                    }
                }

                else -> {
                    items(filteredFeed, key = { it.id }) { item ->
                        WallpaperCard(
                            item = item,
                            isActive = item.id == state.activeWallpaperId,
                            isApplying = item.id == state.applyingWallpaperId,
                            onPreviewClick = { itemToPreview = item },
                            onReportClick = { itemToReport = item }
                        )
                    }
                }
            }
        } else if (state.localWallpapers.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                EmptyFeedCard(
                    title = "Add your first live wallpaper",
                    subtitle = "Tap Add Local Video above to pick any MP4, WebM, MOV, or screen recording from your phone — no size or duration limit!",
                    ctaLabel = "Pick Local Video",
                    onCtaClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            }
        }
    }

    itemToPreview?.let { previewTarget ->
        WallpaperPreviewSheet(
            item = previewTarget,
            isActive = previewTarget.id == state.activeWallpaperId,
            isApplying = previewTarget.id == state.applyingWallpaperId,
            onDismiss = { itemToPreview = null },
            onApplyClick = {
                onApplyWallpaper(previewTarget)
                itemToPreview = null
            },
            onReportClick = {
                val target = previewTarget
                itemToPreview = null
                itemToReport = target
            },
            onDeleteLocalClick = if (previewTarget.status == "local") {
                {
                    onDeleteLocalWallpaper(previewTarget)
                    itemToPreview = null
                }
            } else {
                null
            }
        )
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
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        contentPadding = 24.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(VioletPrimary.copy(alpha = 0.16f))
                    .border(1.dp, VioletPrimary.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = CyanSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            GradientActionButton(
                text = ctaLabel,
                icon = Icons.Rounded.Add,
                onClick = onCtaClick
            )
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
            Text(
                text = "Report \"$caption\"?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "This wallpaper is hidden from your device immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                REPORT_REASONS.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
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
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Submit Report", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
