package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class NovaExtendedColors(
    val bgTop: Color,
    val bgBottom: Color,
    val glass: Color,
    val glassBorder: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val accent2: Color,
    val onAccent: Color,
    val tint: Color,
    val amber: Color,
    val bad: Color,
    val isDark: Boolean
)

private val LightNovaExtended = NovaExtendedColors(
    bgTop = LightBgTop,
    bgBottom = LightBgBottom,
    glass = LightGlass,
    glassBorder = LightGlassBorder,
    ink = LightInk,
    muted = LightMuted,
    accent = LightAccent,
    accent2 = LightAccent2,
    onAccent = LightOnAccent,
    tint = LightTint,
    amber = LightAmber,
    bad = LightBad,
    isDark = false
)

private val DarkNovaExtended = NovaExtendedColors(
    bgTop = DarkBgTop,
    bgBottom = DarkBgBottom,
    glass = DarkGlass,
    glassBorder = DarkGlassBorder,
    ink = DarkInk,
    muted = DarkMuted,
    accent = DarkAccent,
    accent2 = DarkAccent2,
    onAccent = DarkOnAccent,
    tint = DarkTint,
    amber = DarkAmber,
    bad = DarkBad,
    isDark = true
)

val LocalNovaColors = staticCompositionLocalOf { LightNovaExtended }

private val LightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightOnAccent,
    primaryContainer = LightTint,
    onPrimaryContainer = LightInk,
    secondary = LightAccent2,
    onSecondary = LightOnAccent,
    tertiary = LightAmber,
    background = LightBgTop,
    onBackground = LightInk,
    surface = LightGlass,
    onSurface = LightInk,
    surfaceVariant = Color(0xFFE5DDF7),
    onSurfaceVariant = LightMuted,
    outline = LightGlassBorder,
    error = LightBad,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkOnAccent,
    primaryContainer = DarkTint,
    onPrimaryContainer = DarkInk,
    secondary = DarkAccent2,
    onSecondary = DarkOnAccent,
    tertiary = DarkAmber,
    background = DarkBgTop,
    onBackground = DarkInk,
    surface = DarkGlass,
    onSurface = DarkInk,
    surfaceVariant = Color(0xFF261F4D),
    onSurfaceVariant = DarkMuted,
    outline = DarkGlassBorder,
    error = DarkBad,
    onError = DarkOnAccent
)

@Composable
fun NovaAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkNovaExtended else LightNovaExtended

    CompositionLocalProvider(LocalNovaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NovaTypography,
            content = content
        )
    }
}
