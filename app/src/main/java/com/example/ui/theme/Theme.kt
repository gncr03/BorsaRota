package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class MarketColors(
    val bullish: Color,
    val bullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val emaFast: Color,
    val emaSlow: Color,
    val cardBorder: Color,
    val chartGrid: Color
)

val LocalMarketColors = staticCompositionLocalOf {
    MarketColors(
        bullish = BorsaEmerald,
        bullishContainer = BorsaEmeraldContainerDark,
        bearish = SignalCoral,
        bearishContainer = SignalCoralContainerDark,
        neutral = TargetAmber,
        neutralContainer = TargetAmberContainerDark,
        emaFast = EmaFastBlue,
        emaSlow = EmaSlowViolet,
        cardBorder = ObsidianOutline,
        chartGrid = ObsidianOutlineSubtle
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = BorsaEmerald,
    onPrimary = Color(0xFF042216),
    primaryContainer = BorsaEmeraldContainerDark,
    onPrimaryContainer = BorsaEmerald,
    secondary = TargetAmber,
    onSecondary = Color(0xFF2B1C00),
    secondaryContainer = TargetAmberContainerDark,
    onSecondaryContainer = TargetAmber,
    tertiary = EmaFastBlue,
    onTertiary = Color(0xFF042233),
    error = SignalCoral,
    onError = Color(0xFF380911),
    errorContainer = SignalCoralContainerDark,
    onErrorContainer = SignalCoral,
    background = ObsidianCanvas,
    onBackground = InkPrimaryDark,
    surface = ObsidianSurface,
    onSurface = InkPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondaryDark,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle
)

private val LightColorScheme = lightColorScheme(
    primary = BorsaEmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = BorsaEmeraldContainerLight,
    onPrimaryContainer = Color(0xFF065F46),
    secondary = TargetAmberDeep,
    onSecondary = Color.White,
    secondaryContainer = TargetAmberContainerLight,
    onSecondaryContainer = Color(0xFF92400E),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    error = SignalCoralDeep,
    onError = Color.White,
    errorContainer = SignalCoralContainerLight,
    onErrorContainer = Color(0xFF991B1B),
    background = PaperCanvas,
    onBackground = InkPrimaryLight,
    surface = PaperSurface,
    onSurface = InkPrimaryLight,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = InkSecondaryLight,
    surfaceContainerLow = PaperSurface,
    surfaceContainer = PaperSurfaceElevated,
    surfaceContainerHigh = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = Color(0xFFE2E8F0)
)

@Composable
fun BistAnalizTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val marketColors = if (darkTheme) {
        MarketColors(
            bullish = BorsaEmerald,
            bullishContainer = BorsaEmeraldContainerDark,
            bearish = SignalCoral,
            bearishContainer = SignalCoralContainerDark,
            neutral = TargetAmber,
            neutralContainer = TargetAmberContainerDark,
            emaFast = EmaFastBlue,
            emaSlow = EmaSlowViolet,
            cardBorder = ObsidianOutline,
            chartGrid = ObsidianOutlineSubtle
        )
    } else {
        MarketColors(
            bullish = BorsaEmeraldDeep,
            bullishContainer = BorsaEmeraldContainerLight,
            bearish = SignalCoralDeep,
            bearishContainer = SignalCoralContainerLight,
            neutral = TargetAmberDeep,
            neutralContainer = TargetAmberContainerLight,
            emaFast = Color(0xFF0284C7),
            emaSlow = Color(0xFF7C3AED),
            cardBorder = PaperOutline,
            chartGrid = Color(0xFFE2E8F0)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalMarketColors provides marketColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
