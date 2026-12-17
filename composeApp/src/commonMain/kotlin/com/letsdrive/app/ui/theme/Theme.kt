package com.letsdrive.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    SYSTEM("Sistema")
}

@Immutable
data class LetsDriveColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val inputBg: Color,
    val navBarBg: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val highlightText: Color,
    val warmAccent: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color
)

val DarkLetsDriveColors = LetsDriveColors(
    isDark = true,
    canvas = Color(0xFF0B0D10),
    surface = Color(0xFF14181F),
    surfaceElevated = Color(0xFF1C212B),
    inputBg = Color(0xFF0F1318),
    navBarBg = Color(0xFF11151B),
    borderSubtle = Color.White.copy(alpha = 0.08f),
    borderStrong = Color.White.copy(alpha = 0.16f),
    accent = Color(0xFF10CEAB),
    onAccent = Color(0xFF041C18),
    accentSoft = Color(0xFF10CEAB).copy(alpha = 0.14f),
    highlightText = Color(0xFF2DD4BF),
    warmAccent = Color(0xFFFF8A2B),
    danger = Color(0xFFF43F5E),
    textPrimary = Color(0xFFF5F7FA),
    textSecondary = Color(0xFF9CA3AF),
    textTertiary = Color(0xFF6B7280)
)

val LightLetsDriveColors = LetsDriveColors(
    isDark = false,
    canvas = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEEF1F5),
    inputBg = Color(0xFFF2F4F7),
    navBarBg = Color(0xFFFFFFFF),
    borderSubtle = Color(0xFF0F172A).copy(alpha = 0.08f),
    borderStrong = Color(0xFF0F172A).copy(alpha = 0.16f),
    accent = Color(0xFF0D9488),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFF0D9488).copy(alpha = 0.11f),
    highlightText = Color(0xFF0F766E),
    warmAccent = Color(0xFFEA580C),
    danger = Color(0xFFE11D48),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
    textTertiary = Color(0xFF6B7280)
)

val LocalLetsDriveColors = staticCompositionLocalOf { DarkLetsDriveColors }

object LetsDriveThemeTokens {
    val colors: LetsDriveColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLetsDriveColors.current
}

// Compatibilidade progressiva para telas enquanto migram para LetsDriveThemeTokens.colors
val FigmaDarkBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.canvas

val FigmaSheetBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.surface

val FigmaMenuBarBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.surfaceElevated

val FigmaSecondaryButtonBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.surfaceElevated

val FigmaCardOverlay: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.surfaceElevated

val FigmaTealPrimary: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.accent

val FigmaMintLogo: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.accent

val FigmaNeonCyan: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.highlightText

val FigmaOrangeLogo: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.warmAccent

val FigmaTextWhite: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.textPrimary

val FigmaTextLightGray: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.textPrimary

val FigmaTextMuted: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.textSecondary

val FigmaTextSubtle: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.textTertiary

val FigmaDangerRed: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalLetsDriveColors.current.danger

private fun buildMaterialColorScheme(palette: LetsDriveColors) = if (palette.isDark) {
    darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        secondary = palette.highlightText,
        onSecondary = palette.onAccent,
        tertiary = palette.warmAccent,
        background = palette.canvas,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.borderStrong,
        error = palette.danger
    )
} else {
    lightColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        secondary = palette.highlightText,
        onSecondary = palette.onAccent,
        tertiary = palette.warmAccent,
        background = palette.canvas,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.borderStrong,
        error = palette.danger
    )
}

@Composable
fun LetsDriveTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isSystemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemDark
    }
    val palette = if (useDark) DarkLetsDriveColors else LightLetsDriveColors

    CompositionLocalProvider(LocalLetsDriveColors provides palette) {
        MaterialTheme(
            colorScheme = buildMaterialColorScheme(palette),
            content = content
        )
    }
}
