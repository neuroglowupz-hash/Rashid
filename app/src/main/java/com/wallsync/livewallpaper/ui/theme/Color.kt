package com.wallsync.livewallpaper.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Layered OLED obsidian neutrals
val ObsidianBg = Color(0xFF06070C)
val ObsidianSurface = Color(0xFF0E1019)
val ObsidianCard = Color(0xFF131623)
val ObsidianCardElevated = Color(0xFF191D2E)
val ObsidianGlass = Color(0xD9121521)
val ObsidianOutline = Color(0xFF252A3F)
val ObsidianHairline = Color(0x1FFFFFFF)

// Signature luminous accents
val VioletPrimary = Color(0xFF9382FF)
val VioletDeep = Color(0xFF6B54F5)
val VioletContainer = Color(0xFF241D4D)
val CyanSecondary = Color(0xFF38E8EC)
val CyanDeep = Color(0xFF0FB6C9)
val CyanContainer = Color(0xFF0D2E35)

// Semantic status accents
val EmeraldActive = Color(0xFF34D399)
val EmeraldContainer = Color(0xFF0E2B22)
val AmberWarn = Color(0xFFFBBF24)
val AmberContainer = Color(0xFF2E230B)
val CoralError = Color(0xFFFB7185)
val CoralContainer = Color(0xFF33141C)

// Crisp editorial text ladder
val TextPrimary = Color(0xFFF6F7FC)
val TextSecondary = Color(0xFFA6ADC6)
val TextMuted = Color(0xFF6C7492)

// Signature gradients
val AccentGradientHorizontal = Brush.horizontalGradient(
    colors = listOf(VioletDeep, VioletPrimary, CyanSecondary)
)

val AccentGradientDiagonal = Brush.linearGradient(
    colors = listOf(VioletDeep, CyanDeep)
)

val GlassBorderGradient = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.20f),
        VioletPrimary.copy(alpha = 0.16f),
        CyanSecondary.copy(alpha = 0.08f),
        Color.White.copy(alpha = 0.04f)
    )
)

val HeroGlowGradient = Brush.linearGradient(
    colors = listOf(
        VioletDeep.copy(alpha = 0.28f),
        VioletPrimary.copy(alpha = 0.14f),
        CyanSecondary.copy(alpha = 0.12f)
    )
)
