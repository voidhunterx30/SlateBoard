package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = Color(0xFF0A1633),
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = CyanSecondary,
    onSecondary = Color(0xFF002529),
    secondaryContainer = CyanContainerDark,
    onSecondaryContainer = Color(0xFFA7F3F8),
    tertiary = CoralTertiary,
    onTertiary = Color(0xFF3B0909),
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = Color(0xFFFFDAD8),
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = Color(0xFF333D52),
    outlineVariant = Color(0xFF242C3D),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0808)
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = Color(0xFF0D2461),
    secondary = Color(0xFF008B99),
    onSecondary = Color.White,
    secondaryContainer = CyanContainerLight,
    onSecondaryContainer = Color(0xFF003238),
    tertiary = Color(0xFFD93F3C),
    onTertiary = Color.White,
    tertiaryContainer = CoralContainerLight,
    onTertiaryContainer = Color(0xFF4A0D0C),
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = Color(0xFFC4C9D4),
    outlineVariant = Color(0xFFE2E5EC),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val SlateShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Immutable
data class ChromeColors(
    val dockBackground: Color,
    val dockBorder: Color,
    val pillBackground: Color,
    val pillSelectedBg: Color,
    val pillSelectedContent: Color,
    val divider: Color,
    val isDarkChrome: Boolean
)

val LocalChromeColors = staticCompositionLocalOf {
    ChromeColors(
        dockBackground = DarkDockBg,
        dockBorder = DarkDockBorder,
        pillBackground = Color(0xE8171C26),
        pillSelectedBg = CobaltPrimaryDark,
        pillSelectedContent = Color(0xFF07132E),
        divider = Color(0x26FFFFFF),
        isDarkChrome = true
    )
}

@Composable
fun SlateBoardTheme(
    darkChrome: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkChrome) DarkColorScheme else LightColorScheme
    val chromeColors = if (darkChrome) {
        ChromeColors(
            dockBackground = DarkDockBg,
            dockBorder = DarkDockBorder,
            pillBackground = Color(0xE6161B25),
            pillSelectedBg = CobaltPrimaryDark,
            pillSelectedContent = Color(0xFF081430),
            divider = Color(0x29FFFFFF),
            isDarkChrome = true
        )
    } else {
        ChromeColors(
            dockBackground = LightDockBg,
            dockBorder = LightDockBorder,
            pillBackground = Color(0xEBFFFFFF),
            pillSelectedBg = CobaltPrimary,
            pillSelectedContent = Color.White,
            divider = Color(0x1E121826),
            isDarkChrome = false
        )
    }

    CompositionLocalProvider(LocalChromeColors provides chromeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SlateBoardTypography,
            shapes = SlateShapes,
            content = content
        )
    }
}
