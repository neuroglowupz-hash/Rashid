package com.wallsync.livewallpaper.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val WallSyncDarkColors = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = VioletContainer,
    onPrimaryContainer = TextPrimary,
    secondary = CyanSecondary,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianOutline,
    outlineVariant = ObsidianHairline,
    error = CoralError,
    onError = ObsidianBg,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError
)

@Composable
fun WallSyncTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WallSyncDarkColors,
        typography = WallSyncTypography,
        content = content
    )
}
