package com.samur005.youtubex.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    AUTO("Авто (Системная)"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class ColorStyle(
    val label: String,
    val previewPrimary: Color,
    val previewDarkBg: Color,
    val previewLightBg: Color
) {
    YOUTUBE_ORIGINAL("Оригинал YouTube", Color(0xFFFF0033), Color(0xFF0F0F0F), Color(0xFFFFFFFF)),
    AMOLED("AMOLED Чёрная", Color(0xFFFF0033), Color(0xFF000000), Color(0xFFFFFFFF)),
    MIDNIGHT("Полночь", Color(0xFF3B82F6), Color(0xFF0B1220), Color(0xFFF2F6FC)),
    EMERALD("Изумруд", Color(0xFF10B981), Color(0xFF0C1713), Color(0xFFF2FAF6)),
    VIOLET("Фиолетовый неон", Color(0xFF8B5CF6), Color(0xFF120E1A), Color(0xFFF7F4FC))
}

val YouTubeRed = Color(0xFFFF0033)

private val YouTubeOriginalDark = darkColorScheme(
    primary = Color(0xFFFF0033),
    onPrimary = Color.White,
    secondary = Color(0xFF3EA6FF),
    onSecondary = Color(0xFF0F0F0F),
    background = Color(0xFF0F0F0F),
    onBackground = Color(0xFFF1F1F1),
    surface = Color(0xFF0F0F0F),
    onSurface = Color(0xFFF1F1F1),
    surfaceVariant = Color(0xFF272727),
    onSurfaceVariant = Color(0xFFAAAAAA),
    surfaceContainer = Color(0xFF212121),
    surfaceContainerHigh = Color(0xFF272727),
    surfaceContainerHighest = Color(0xFF333333),
    inverseSurface = Color(0xFFF1F1F1),
    inverseOnSurface = Color(0xFF0F0F0F),
    outline = Color(0xFF272727),
    outlineVariant = Color(0xFF272727)
)

private val YouTubeOriginalLight = lightColorScheme(
    primary = Color(0xFFFF0033),
    onPrimary = Color.White,
    secondary = Color(0xFF065FD4),
    onSecondary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F0F0F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF606060),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF2F2F2),
    surfaceContainerHighest = Color(0xFFE5E5E5),
    inverseSurface = Color(0xFF0F0F0F),
    inverseOnSurface = Color(0xFFFFFFFF),
    outline = Color(0xFFE5E5E5),
    outlineVariant = Color(0xFFE5E5E5)
)

private val AmoledDark = YouTubeOriginalDark.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceVariant = Color(0xFF181818),
    outline = Color(0xFF222222),
    outlineVariant = Color(0xFF222222)
)

private val MidnightDark = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF0B1220),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0B1220),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainer = Color(0xFF131D31),
    surfaceContainerHigh = Color(0xFF1E293B),
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF0B1220),
    outline = Color(0xFF1E293B),
    outlineVariant = Color(0xFF1E293B)
)

private val MidnightLight = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    secondary = Color(0xFF3B82F6),
    onSecondary = Color.White,
    background = Color(0xFFF2F6FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF2F6FC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFF8FAFC),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFCBD5E1)
)

private val EmeraldDark = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF0C1713),
    background = Color(0xFF0C1713),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF0C1713),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF193027),
    onSurfaceVariant = Color(0xFF94B4A7),
    surfaceContainer = Color(0xFF13241D),
    surfaceContainerHigh = Color(0xFF193027),
    inverseSurface = Color(0xFFECFDF5),
    inverseOnSurface = Color(0xFF0C1713),
    outline = Color(0xFF1F3A30),
    outlineVariant = Color(0xFF1F3A30)
)

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color.White,
    secondary = Color(0xFF10B981),
    onSecondary = Color.White,
    background = Color(0xFFF2FAF6),
    onBackground = Color(0xFF06281E),
    surface = Color(0xFFF2FAF6),
    onSurface = Color(0xFF06281E),
    surfaceVariant = Color(0xFFDDF0E7),
    onSurfaceVariant = Color(0xFF3F6658),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFDDF0E7),
    inverseSurface = Color(0xFF06281E),
    inverseOnSurface = Color(0xFFF2FAF6),
    outline = Color(0xFFC6E3D5),
    outlineVariant = Color(0xFFC6E3D5)
)

private val VioletDark = darkColorScheme(
    primary = Color(0xFF8B5CF6),
    onPrimary = Color.White,
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF120E1A),
    background = Color(0xFF120E1A),
    onBackground = Color(0xFFF5F3FF),
    surface = Color(0xFF120E1A),
    onSurface = Color(0xFFF5F3FF),
    surfaceVariant = Color(0xFF251E35),
    onSurfaceVariant = Color(0xFFA79BBC),
    surfaceContainer = Color(0xFF1B1528),
    surfaceContainerHigh = Color(0xFF251E35),
    inverseSurface = Color(0xFFF5F3FF),
    inverseOnSurface = Color(0xFF120E1A),
    outline = Color(0xFF2E2542),
    outlineVariant = Color(0xFF2E2542)
)

private val VioletLight = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color.White,
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    background = Color(0xFFF7F4FC),
    onBackground = Color(0xFF1E1333),
    surface = Color(0xFFF7F4FC),
    onSurface = Color(0xFF1E1333),
    surfaceVariant = Color(0xFFEBE4F7),
    onSurfaceVariant = Color(0xFF5D4E7A),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEBE4F7),
    inverseSurface = Color(0xFF1E1333),
    inverseOnSurface = Color(0xFFF7F4FC),
    outline = Color(0xFFDCD2EE),
    outlineVariant = Color(0xFFDCD2EE)
)

fun resolveIsDark(themeMode: ThemeMode, systemDark: Boolean): Boolean = when (themeMode) {
    ThemeMode.AUTO -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

private fun colorSchemeFor(style: ColorStyle, isDark: Boolean): ColorScheme = when (style) {
    ColorStyle.YOUTUBE_ORIGINAL -> if (isDark) YouTubeOriginalDark else YouTubeOriginalLight
    ColorStyle.AMOLED -> if (isDark) AmoledDark else YouTubeOriginalLight
    ColorStyle.MIDNIGHT -> if (isDark) MidnightDark else MidnightLight
    ColorStyle.EMERALD -> if (isDark) EmeraldDark else EmeraldLight
    ColorStyle.VIOLET -> if (isDark) VioletDark else VioletLight
}

@Composable
fun YouTubeXTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    colorStyle: ColorStyle = ColorStyle.YOUTUBE_ORIGINAL,
    content: @Composable () -> Unit
) {
    val isDark = resolveIsDark(themeMode, isSystemInDarkTheme())
    val scheme = colorSchemeFor(colorStyle, isDark)
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
