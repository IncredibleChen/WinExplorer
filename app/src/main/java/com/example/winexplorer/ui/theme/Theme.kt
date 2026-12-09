package com.example.winexplorer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

@Immutable
data class Win11Colors(
    val isDark: Boolean,
    val windowBackground: Color,
    val contentSurface: Color,
    val contentSurfaceAlt: Color,
    val toolbarBackground: Color,
    val sidebarBackground: Color,
    val border: Color,
    val accent: Color,
    val selectionFill: Color,
    val selectionBorder: Color,
    val hoverFill: Color,
    val textPrimary: Color,
    val textSecondary: Color
)

private val LightWin11Colors = Win11Colors(
    isDark = false,
    windowBackground = Win11LightBackground,
    contentSurface = Win11LightSurface,
    contentSurfaceAlt = Win11LightSurfaceAlt,
    toolbarBackground = Win11LightToolbar,
    sidebarBackground = Win11LightSidebar,
    border = Win11LightBorder,
    accent = Win11LightAccent,
    selectionFill = Win11LightSelection,
    selectionBorder = Win11LightSelectionBorder,
    hoverFill = Win11LightHover,
    textPrimary = Win11LightTextPrimary,
    textSecondary = Win11LightTextSecondary
)

private val DarkWin11Colors = Win11Colors(
    isDark = true,
    windowBackground = Win11DarkBackground,
    contentSurface = Win11DarkSurface,
    contentSurfaceAlt = Win11DarkSurfaceAlt,
    toolbarBackground = Win11DarkToolbar,
    sidebarBackground = Win11DarkSidebar,
    border = Win11DarkBorder,
    accent = Win11DarkAccent,
    selectionFill = Win11DarkSelection,
    selectionBorder = Win11DarkSelectionBorder,
    hoverFill = Win11DarkHover,
    textPrimary = Win11DarkTextPrimary,
    textSecondary = Win11DarkTextSecondary
)

val LocalWin11Colors = staticCompositionLocalOf { LightWin11Colors }

private val DarkColorScheme = darkColorScheme(
    primary = Win11DarkAccent,
    onPrimary = Color(0xFF002538),
    background = Win11DarkBackground,
    onBackground = Win11DarkTextPrimary,
    surface = Win11DarkSurface,
    onSurface = Win11DarkTextPrimary,
    surfaceVariant = Win11DarkToolbar,
    onSurfaceVariant = Win11DarkTextSecondary,
    outline = Win11DarkBorder,
    error = Win11DangerRed
)

private val LightColorScheme = lightColorScheme(
    primary = Win11LightAccent,
    onPrimary = Color.White,
    background = Win11LightBackground,
    onBackground = Win11LightTextPrimary,
    surface = Win11LightSurface,
    onSurface = Win11LightTextPrimary,
    surfaceVariant = Win11LightToolbar,
    onSurfaceVariant = Win11LightTextSecondary,
    outline = Win11LightBorder,
    error = Win11DangerRed
)

@Composable
fun WinExplorerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val win11Colors = if (darkTheme) DarkWin11Colors else LightWin11Colors
    val fontFamily = rememberWinExplorerFontFamily()
    val typography = remember(fontFamily) { buildWinExplorerTypography(fontFamily) }

    CompositionLocalProvider(LocalWin11Colors provides win11Colors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography
        ) {
            ProvideTextStyle(
                value = TextStyle(fontFamily = fontFamily),
                content = content
            )
        }
    }
}
