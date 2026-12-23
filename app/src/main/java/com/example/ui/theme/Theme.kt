package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class WealthExtendedColors(
    val gold: Color,
    val goldHighlight: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val positive: Color,
    val positiveContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val subtleBorder: Color,
    val textSecondary: Color
)

private val LightExtendedColors = WealthExtendedColors(
    gold = MutedGold,
    goldHighlight = HighlightGold,
    goldContainer = GoldContainerLight,
    onGoldContainer = Color(0xFF6B4E16),
    positive = PositiveEmerald,
    positiveContainer = PositiveContainerLight,
    negative = CoralRed,
    negativeContainer = CoralContainerLight,
    warning = WarningAmber,
    warningContainer = WarningContainerLight,
    heroStart = PremiumNavy,
    heroEnd = MidnightNavy,
    subtleBorder = LightBorder,
    textSecondary = LightTextSecondary
)

private val DarkExtendedColors = WealthExtendedColors(
    gold = MutedGold,
    goldHighlight = HighlightGold,
    goldContainer = GoldContainerDark,
    onGoldContainer = MutedGold,
    positive = PositiveEmerald,
    positiveContainer = PositiveContainerDark,
    negative = CoralRed,
    negativeContainer = CoralContainerDark,
    warning = WarningAmber,
    warningContainer = WarningContainerDark,
    heroStart = ElevatedNavy,
    heroEnd = MidnightNavy,
    subtleBorder = DarkBorder,
    textSecondary = DarkTextSecondary
)

val LocalWealthColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = PremiumNavy,
    onPrimary = PureWhite,
    primaryContainer = Color(0xFFD6E4F0),
    onPrimaryContainer = PremiumNavy,
    secondary = EmeraldTeal,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF0F766E),
    tertiary = MutedGold,
    onTertiary = MidnightNavy,
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = Color(0xFF6B4E16),
    background = SoftWhite,
    onBackground = LightTextPrimary,
    surface = PureWhite,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFEEF2F6),
    error = CoralRed,
    onError = PureWhite,
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF8A2C17)
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldTealLight,
    onPrimary = MidnightNavy,
    primaryContainer = DeepSlate,
    onPrimaryContainer = DarkTextPrimary,
    secondary = EmeraldTeal,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = EmeraldTealLight,
    tertiary = MutedGold,
    onTertiary = MidnightNavy,
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = MutedGold,
    background = MidnightNavy,
    onBackground = DarkTextPrimary,
    surface = ElevatedNavy,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = Color(0xFF222E4A),
    error = CoralRed,
    onError = MidnightNavy,
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFCA5A5)
)

val WealthShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

@Composable
fun MyWealthTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalWealthColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WealthShapes,
            content = content
        )
    }
}

object WealthTheme {
    val colors: WealthExtendedColors
        @Composable get() = LocalWealthColors.current
}
