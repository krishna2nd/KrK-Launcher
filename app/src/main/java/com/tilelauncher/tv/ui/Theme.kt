package com.tilelauncher.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.tilelauncher.tv.data.ThemeMode

/** Flat palette used by every launcher surface. */
data class LauncherColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val focusRing: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentAlt: Color,
    val up: Color,
    val down: Color,
    val divider: Color,
    val isDark: Boolean
)

val LocalLauncherColors = staticCompositionLocalOf {
    LauncherColors(
        background = Color(0xFF07090F),
        surface = Color(0xFF141A26),
        surfaceElevated = Color(0xFF1E2635),
        focusRing = Color(0xFF4C8DFF),
        text = Color(0xFFEDF2FB),
        textMuted = Color(0xFF8894A8),
        accent = Color(0xFF4C8DFF),
        accentAlt = Color(0xFF2ED3A6),
        up = Color(0xFF3ED598),
        down = Color(0xFFF2557B),
        divider = Color(0xFF232B3A),
        isDark = true
    )
}

fun launcherColors(mode: ThemeMode): LauncherColors = when (mode) {
    ThemeMode.DARK -> LocalColors.dark
    ThemeMode.MIDNIGHT -> LocalColors.midnight
    ThemeMode.LIGHT -> LocalColors.light
}

private object LocalColors {
    val dark = LauncherColors(
        background = Color(0xFF07090F),
        surface = Color(0xFF141A26),
        surfaceElevated = Color(0xFF1E2635),
        focusRing = Color(0xFF4C8DFF),
        text = Color(0xFFEDF2FB),
        textMuted = Color(0xFF8894A8),
        accent = Color(0xFF4C8DFF),
        accentAlt = Color(0xFF2ED3A6),
        up = Color(0xFF3ED598),
        down = Color(0xFFF2557B),
        divider = Color(0xFF232B3A),
        isDark = true
    )

    val midnight = LauncherColors(
        background = Color(0xFF000000),
        surface = Color(0xFF0B0D12),
        surfaceElevated = Color(0xFF161A22),
        focusRing = Color(0xFF6EA8FF),
        text = Color(0xFFF2F5FA),
        textMuted = Color(0xFF78828F),
        accent = Color(0xFF6EA8FF),
        accentAlt = Color(0xFF35E0B0),
        up = Color(0xFF3ED598),
        down = Color(0xFFF2557B),
        divider = Color(0xFF1A1E26),
        isDark = true
    )

    val light = LauncherColors(
        background = Color(0xFFF3F5F9),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFE8EDF6),
        focusRing = Color(0xFF1F6FEB),
        text = Color(0xFF111823),
        textMuted = Color(0xFF5A6577),
        accent = Color(0xFF1F6FEB),
        accentAlt = Color(0xFF0FA37F),
        up = Color(0xFF12855F),
        down = Color(0xFFC6304F),
        divider = Color(0xFFD5DCE7),
        isDark = false
    )
}

@Composable
fun TileTvTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val colors = launcherColors(mode)
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            background = colors.background,
            surface = colors.surface,
            onPrimary = Color.White,
            onBackground = colors.text,
            onSurface = colors.text
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            background = colors.background,
            surface = colors.surface,
            onPrimary = Color.White,
            onBackground = colors.text,
            onSurface = colors.text
        )
    }
    CompositionLocalProvider(LocalLauncherColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
