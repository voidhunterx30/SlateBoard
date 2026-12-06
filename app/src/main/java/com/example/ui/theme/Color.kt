package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand & Studio Accent Palette
val CobaltPrimary = Color(0xFF3B6EF5)
val CobaltPrimaryDark = Color(0xFF6E9BFF)
val CobaltContainerDark = Color(0xFF1E2D54)
val CobaltContainerLight = Color(0xFFDDE6FF)

val CyanSecondary = Color(0xFF00C2D1)
val CyanContainerDark = Color(0xFF0E343B)
val CyanContainerLight = Color(0xFFD2F5F8)

val CoralTertiary = Color(0xFFFF5E5B)
val CoralContainerDark = Color(0xFF471D1C)
val CoralContainerLight = Color(0xFFFFE0DF)

// Floating Chrome & Neutral Surfaces
val DarkBg = Color(0xFF0D1117)
val DarkSurface = Color(0xFF151A23)
val DarkSurfaceVariant = Color(0xFF1F2633)
val DarkDockBg = Color(0xED171C26)
val DarkDockBorder = Color(0x33FFFFFF)
val DarkOnSurface = Color(0xFFF2F5FA)
val DarkOnSurfaceMuted = Color(0xFFA0AABF)

val LightBg = Color(0xFFF4F3EF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECEAE4)
val LightDockBg = Color(0xF2FFFFFF)
val LightDockBorder = Color(0x1F121826)
val LightOnSurface = Color(0xFF121826)
val LightOnSurfaceMuted = Color(0xFF5D667A)

// Canvas Surface Colors
val SurfaceChalkColor = Color(0xFF141D1A)
val SurfaceObsidianColor = Color(0xFF0E1117)
val SurfacePaperColor = Color(0xFFFAF9F5)
val SurfaceIvoryColor = Color(0xFFF4EDE0)
val SurfaceBlueprintColor = Color(0xFF0E2038)

// Curated Color Palettes for the Color Studio
data class ColorPaletteGroup(
    val name: String,
    val colors: List<Long>
)

val QuickColorsForDarkBoard = listOf(
    0xFFF8FAFC, // Chalk White
    0xFFFFD166, // Luminous Yellow
    0xFF38BDF8, // Electric Sky
    0xFFFF6B6B, // Vibrant Coral
    0xFF4ADE80, // Emerald Chalk
    0xFFC084FC, // Soft Violet
    0xFFFB923C, // Warm Tangerine
)

val QuickColorsForLightBoard = listOf(
    0xFF111827, // Deep Ink Black
    0xFF2563EB, // Studio Cobalt
    0xFFDC2626, // Crimson Pen
    0xFF059669, // Forest Green
    0xFF7C3AED, // Royal Violet
    0xFFD97706, // Rich Amber
    0xFF0891B2, // Deep Teal
)

val DefaultSavedColors = listOf(
    0xFFF8FAFC,
    0xFF111827,
    0xFFFFD166,
    0xFF38BDF8,
    0xFFFF5E5B,
    0xFF4ADE80,
    0xFFC084FC,
    0xFFFB923C,
)

val LaserPresetColors = listOf(
    0xFFFF3B30, // Crimson Laser
    0xFF00E5FF, // Electric Cyan
    0xFFFFD60A, // Solar Amber
    0xFF30D158, // Emerald Beam
    0xFFFF2D55, // Magenta Pulse
)

val HighlighterPresetColors = listOf(
    0xFFFDE047, // Classic Yellow
    0xFF38BDF8, // Sky Blue
    0xFF4ADE80, // Mint Green
    0xFFFB7185, // Rose Pink
    0xFFC084FC, // Lavender
    0xFFFDBA74, // Peach Orange
)

val StudioColorPalettes = listOf(
    ColorPaletteGroup(
        name = "Broadcast Brights",
        colors = listOf(
            0xFFFFFFFF, 0xFFE2E8F0, 0xFFFFD166, 0xFFFB923C,
            0xFFFF5E5B, 0xFFF472B6, 0xFFC084FC, 0xFF60A5FA,
            0xFF22D3EE, 0xFF34D399, 0xFFA3E635, 0xFF111827
        )
    ),
    ColorPaletteGroup(
        name = "Chalk Pastels",
        colors = listOf(
            0xFFFEF9C3, 0xFFFED7AA, 0xFFFECACA, 0xFFFBCFE8,
            0xFFE9D5FF, 0xFFDDD6FE, 0xFFBFDBFE, 0xFFA5F3FC,
            0xFFA7F3D0, 0xFFD9F99D, 0xFFF5F5F4, 0xFFCBD5E1
        )
    ),
    ColorPaletteGroup(
        name = "Ink Classics",
        colors = listOf(
            0xFF09090B, 0xFF1E293B, 0xFF475569, 0xFF1D4ED8,
            0xFF0369A1, 0xFF0F766E, 0xFF15803D, 0xFFA16207,
            0xFFC2410C, 0xFFB91C1C, 0xFFBE185D, 0xFF6D28D9
        )
    ),
    ColorPaletteGroup(
        name = "Neon Stream",
        colors = listOf(
            0xFF00F5D4, 0xFF00BBF9, 0xFF4361EE, 0xFF9B5DE5,
            0xFFF15BB5, 0xFFFF006E, 0xFFFF4D00, 0xFFFFBE0B,
            0xFFCCFF00, 0xFF39FF14, 0xFF00E5FF, 0xFFFFEA00
        )
    ),
    ColorPaletteGroup(
        name = "Warm Earth",
        colors = listOf(
            0xFFFAF3E0, 0xFFE6CCB2, 0xFFDDB892, 0xFFB08968,
            0xFF7F5539, 0xFF9C6644, 0xFFBC6C25, 0xFFDDA15E,
            0xFF606C38, 0xFF283618, 0xFF9B2226, 0xFF3D405B
        )
    )
)
