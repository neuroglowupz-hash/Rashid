package com.wallsync.livewallpaper.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wallsync.livewallpaper.ui.theme.AccentGradientDiagonal
import com.wallsync.livewallpaper.ui.theme.AmberContainer
import com.wallsync.livewallpaper.ui.theme.AmberWarn
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.EmeraldActive
import com.wallsync.livewallpaper.ui.theme.EyebrowTextStyle
import com.wallsync.livewallpaper.ui.theme.GlassBorderGradient
import com.wallsync.livewallpaper.ui.theme.HeroGlowGradient
import com.wallsync.livewallpaper.ui.theme.ObsidianBg
import com.wallsync.livewallpaper.ui.theme.ObsidianCard
import com.wallsync.livewallpaper.ui.theme.ObsidianOutline
import com.wallsync.livewallpaper.ui.theme.VioletPrimary

/**
 * Editorial hero card guiding users through Android's mandatory one-time Live Wallpaper
 * activation with a sleek miniature phone preview and clear 2-step micro-guide.
 */
@Composable
fun SetupBanner(
    onActivateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ObsidianCard.copy(alpha = 0.9f))
            .background(HeroGlowGradient)
            .border(1.dp, GlassBorderGradient, shape)
            .padding(18.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Miniature phone bezel silhouette showing live loop motion
                Box(
                    modifier = Modifier
                        .width(58.dp)
                        .height(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AccentGradientDiagonal)
                        .border(2.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle dynamic island notch
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .width(18.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ONE-TIME SETUP",
                        style = EyebrowTextStyle,
                        color = CyanSecondary
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "Unlock automatic wallpaper swaps",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    StepMicroRow(number = "1", text = "Tap Set Live Wallpaper below")
                    Spacer(modifier = Modifier.height(4.dp))
                    StepMicroRow(number = "2", text = "Confirm once — updates silently forever")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            GradientActionButton(
                text = "Set as Live Wallpaper",
                icon = Icons.Rounded.AutoAwesome,
                onClick = onActivateClick
            )
        }
    }
}

@Composable
private fun StepMicroRow(number: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(VioletPrimary.copy(alpha = 0.25f))
                .border(1.dp, VioletPrimary.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Hero card shown once the wallpaper engine is live, surfacing the currently playing loop
 * with a quick button to jump back into the system preview.
 */
@Composable
fun ActiveEngineHeroCard(
    caption: String?,
    hasLocalVideo: Boolean,
    onPreviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        EmeraldActive.copy(alpha = 0.14f),
                        ObsidianCard.copy(alpha = 0.94f),
                        CyanSecondary.copy(alpha = 0.08f)
                    )
                )
            )
            .border(1.dp, EmeraldActive.copy(alpha = 0.35f), shape)
            .clickable(onClick = onPreviewClick)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(EmeraldActive.copy(alpha = 0.16f))
                    .border(1.dp, EmeraldActive.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldActive,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NOW ON HOME SCREEN",
                    style = EyebrowTextStyle,
                    color = EmeraldActive
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = when {
                        !caption.isNullOrBlank() -> caption
                        hasLocalVideo -> "Active Community Loop"
                        else -> "Ambient Gradient Backdrop"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = if (hasLocalVideo) {
                        "Hot-swapping seamlessly whenever new loops drop"
                    } else {
                        "Waiting for your first video loop"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianBg.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun FirebaseNoticeCard(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AmberContainer.copy(alpha = 0.65f))
            .border(1.dp, AmberWarn.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconMedallion(
            icon = Icons.Rounded.CloudOff,
            tint = AmberWarn,
            containerColor = AmberWarn.copy(alpha = 0.12f),
            size = 38.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Local Studio Mode",
                style = MaterialTheme.typography.titleMedium,
                color = AmberWarn
            )
            Text(
                text = "Local wallpaper preview works now. Add google-services.json to unlock global sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ObsidianOutline.copy(alpha = 0.65f))
    )
}
