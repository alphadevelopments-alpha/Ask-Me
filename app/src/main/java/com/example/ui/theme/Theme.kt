package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

@Immutable
data class AskMeExtendedColors(
    val isDark: Boolean,
    val userBubble: Color,
    val onUserBubble: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val subtleBorder: Color,
    val elevatedSurface: Color,
    val inlineCodeBackground: Color,
    val inlineCodeText: Color,
    val tableHeaderBackground: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color
)

val LocalAskMeColors = staticCompositionLocalOf {
    AskMeExtendedColors(
        isDark = false,
        userBubble = LightUserBubble,
        onUserBubble = LightOnUserBubble,
        accent = LightAccent,
        accentContainer = LightAccentContainer,
        onAccentContainer = LightOnAccentContainer,
        subtleBorder = LightOutline,
        elevatedSurface = LightSurfaceElevated,
        inlineCodeBackground = Color(0xFFE2E8F0),
        inlineCodeText = Color(0xFF0F172A),
        tableHeaderBackground = Color(0xFFF1F5F9),
        shimmerBase = Color(0xFFE2E8F0),
        shimmerHighlight = Color(0xFFF8FAFC)
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightAccentContainer,
    onPrimaryContainer = LightOnAccentContainer,
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = LightError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkAccentContainer,
    onPrimaryContainer = DarkOnAccentContainer,
    secondary = DarkAccent,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

@Composable
fun AskMeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDarkTheme) {
        AskMeExtendedColors(
            isDark = true,
            userBubble = DarkUserBubble,
            onUserBubble = DarkOnUserBubble,
            accent = DarkAccent,
            accentContainer = DarkAccentContainer,
            onAccentContainer = DarkOnAccentContainer,
            subtleBorder = DarkOutline,
            elevatedSurface = DarkSurfaceElevated,
            inlineCodeBackground = Color(0xFF1E293B),
            inlineCodeText = Color(0xFF7DD3FC),
            tableHeaderBackground = Color(0xFF1E293B),
            shimmerBase = Color(0xFF1E293B),
            shimmerHighlight = Color(0xFF334155)
        )
    } else {
        AskMeExtendedColors(
            isDark = false,
            userBubble = LightUserBubble,
            onUserBubble = LightOnUserBubble,
            accent = LightAccent,
            accentContainer = LightAccentContainer,
            onAccentContainer = LightOnAccentContainer,
            subtleBorder = LightOutline,
            elevatedSurface = LightSurfaceElevated,
            inlineCodeBackground = Color(0xFFE2E8F0),
            inlineCodeText = Color(0xFF0369A1),
            tableHeaderBackground = Color(0xFFF1F5F9),
            shimmerBase = Color(0xFFE2E8F0),
            shimmerHighlight = Color(0xFFF8FAFC)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(useDarkTheme, view) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            val lightBars = !useDarkTheme
            if (controller.isAppearanceLightStatusBars != lightBars) {
                controller.isAppearanceLightStatusBars = lightBars
            }
            if (controller.isAppearanceLightNavigationBars != lightBars) {
                controller.isAppearanceLightNavigationBars = lightBars
            }
        }
    }

    CompositionLocalProvider(LocalAskMeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AskMeTypography,
            content = content
        )
    }
}
