package com.wallsync.livewallpaper.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.data.model.UploadState
import com.wallsync.livewallpaper.ui.components.FirebaseNoticeCard
import com.wallsync.livewallpaper.ui.components.GlassPanel
import com.wallsync.livewallpaper.ui.components.GradientActionButton
import com.wallsync.livewallpaper.ui.components.ScreenHeader
import com.wallsync.livewallpaper.ui.components.VideoPreviewPlayer
import com.wallsync.livewallpaper.ui.theme.AmberContainer
import com.wallsync.livewallpaper.ui.theme.AmberWarn
import com.wallsync.livewallpaper.ui.theme.CoralContainer
import com.wallsync.livewallpaper.ui.theme.CoralError
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.EmeraldContainer
import com.wallsync.livewallpaper.ui.theme.EyebrowTextStyle
import com.wallsync.livewallpaper.ui.theme.ObsidianCard
import com.wallsync.livewallpaper.ui.theme.ObsidianOutline
import com.wallsync.livewallpaper.ui.theme.TabularNumberStyle
import com.wallsync.livewallpaper.ui.theme.TextMuted
import com.wallsync.livewallpaper.ui.theme.VioletPrimary
import com.wallsync.livewallpaper.ui.viewmodel.WallSyncUiState

private val MOOD_PRESETS = listOf(
    "Neon Rain",
    "Midnight Aurora",
    "Minimal Waves",
    "Cosmic Drift",
    "Nature Loop"
)

@Composable
fun UploadScreen(
    state: WallSyncUiState,
    onVideoPicked: (android.net.Uri?) -> Unit,
    onClearVideo: () -> Unit,
    onCaptionChanged: (String) -> Unit,
    onUploadClick: () -> Unit,
    onApplyLocallyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onVideoPicked
    )
    val filesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onVideoPicked
    )

    val launchGalleryPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }
    val launchFilesPicker = {
        filesPickerLauncher.launch(arrayOf("video/*"))
    }

    val isUploading = state.uploadState is UploadState.Uploading
    val isValidating = state.uploadState is UploadState.Validating
    val isBusy = isUploading || isValidating || state.isApplyingLocal

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenHeader(
            eyebrow = "Creator Studio",
            title = "Add Live Wallpaper",
            subtitle = "Any video works locally • 15s / 20MB for global broadcast"
        )

        // Cloud upload constraint strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConstraintPill(Icons.Rounded.Videocam, "Any Local", Modifier.weight(1f))
            ConstraintPill(Icons.Rounded.Timer, "≤ 15s Cloud", Modifier.weight(1f))
            ConstraintPill(Icons.Rounded.SdStorage, "≤ 20MB Cloud", Modifier.weight(1f))
        }

        if (!state.isFirebaseConfigured) {
            FirebaseNoticeCard()
        }

        // Studio stage: empty drop target or TextureView looping video preview
        AnimatedContent(
            targetState = state.selectedVideo,
            label = "uploadStage"
        ) { selected ->
            if (selected == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        VioletPrimary.copy(alpha = 0.16f),
                                        ObsidianCard.copy(alpha = 0.92f)
                                    )
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        VioletPrimary.copy(alpha = 0.65f),
                                        CyanSecondary.copy(alpha = 0.35f),
                                        Color.White.copy(alpha = 0.12f)
                                    )
                                ),
                                shape = RoundedCornerShape(28.dp)
                            )
                            .clickable(enabled = !isBusy, onClick = launchGalleryPicker),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isValidating) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = CyanSecondary, strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Opening video…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(CircleShape)
                                        .background(VioletPrimary.copy(alpha = 0.10f))
                                        .border(1.dp, VioletPrimary.copy(alpha = 0.28f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .background(VioletPrimary.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VideoFile,
                                            contentDescription = null,
                                            tint = CyanSecondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Choose from Gallery",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Supports MP4, WebM, MOV, MKV & screen recordings",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Fallback Documents/Downloads browser for videos hidden from Photo Picker
                    OutlinedButton(
                        onClick = launchFilesPicker,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Browse Files & Downloads", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .aspectRatio(0.62f)
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color.Black)
                                .border(
                                    width = 2.dp,
                                    color = EmeraldActive.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(28.dp)
                                )
                        ) {
                            VideoPreviewPlayer(videoUri = selected.uri)

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .width(56.dp)
                                    .height(14.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.58f))
                            )

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = launchGalleryPicker,
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Replace video",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onClearVideo,
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove video",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ValidatedSpecCard("DURATION", selected.formattedDuration, EmeraldActive, Modifier.weight(1f))
                        ValidatedSpecCard("SIZE", selected.formattedSize, EmeraldActive, Modifier.weight(1f))
                        ValidatedSpecCard(
                            label = "FORMAT",
                            value = selected.extension.uppercase(),
                            accent = CyanSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Friendly notice if video is local-only (does NOT block local wallpaper!)
                    selected.cloudIneligibleReason?.let { notice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AmberContainer.copy(alpha = 0.7f))
                                .border(1.dp, AmberWarn.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarn
                            )
                        }
                    }
                }
            }
        }

        // Real read error (if stream could not be opened at all)
        state.validationError?.let { error ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CoralContainer)
                    .border(1.dp, CoralError.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralError)
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralError
                )
            }
        }

        // Caption composer
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "CAPTION & MOOD",
                style = EyebrowTextStyle,
                color = VioletPrimary
            )
            OutlinedTextField(
                value = state.caption,
                onValueChange = onCaptionChanged,
                enabled = !isBusy && state.selectedVideo != null,
                placeholder = { Text("Name this wallpaper (optional)") },
                singleLine = true,
                supportingText = { Text("${state.caption.length}/120") },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ObsidianCard,
                    unfocusedContainerColor = ObsidianCard.copy(alpha = 0.72f),
                    focusedBorderColor = VioletPrimary,
                    unfocusedBorderColor = ObsidianOutline
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (state.selectedVideo != null && !isBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MOOD_PRESETS.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ObsidianCard)
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                                .clickable { onCaptionChanged(preset) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Upload progress / status card
        when (val uploadState = state.uploadState) {
            is UploadState.Uploading -> {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uploadState.statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanSecondary
                            )
                            Text(
                                text = "${(uploadState.progress.coerceIn(0f, 1f) * 100).toInt()}%",
                                style = TabularNumberStyle,
                                color = Color.White
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uploadState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = VioletPrimary,
                            trackColor = ObsidianOutline
                        )
                    }
                }
            }

            is UploadState.Success -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(EmeraldContainer)
                        .border(1.dp, EmeraldActive.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldActive)
                    Text(
                        text = "Published! Connected phones are syncing now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldActive
                    )
                }
            }

            is UploadState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CoralContainer)
                        .border(1.dp, CoralError.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralError)
                    Text(
                        text = uploadState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralError
                    )
                }
            }

            else -> Unit
        }

        // Primary CTA: ALWAYS make applying the local wallpaper effortless & prominent!
        GradientActionButton(
            text = when {
                state.isApplyingLocal -> "Applying to Live Wallpaper…"
                else -> "Set as Local Live Wallpaper"
            },
            icon = Icons.Rounded.AutoAwesome,
            enabled = state.selectedVideo != null && !isBusy,
            onClick = onApplyLocallyClick
        )

        // Secondary action: broadcast globally when Firebase is linked & video meets cloud limits
        OutlinedButton(
            onClick = onUploadClick,
            enabled = state.selectedVideo != null &&
                state.selectedVideo.isCloudEligible &&
                !isBusy &&
                state.isFirebaseConfigured,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isUploading) "Broadcasting…" else "Publish to Everyone (Cloud)",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ConstraintPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard.copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
            .padding(vertical = 9.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CyanSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ValidatedSpecCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp),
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
            color = accent
        )
    }
}
