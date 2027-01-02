package com.bbfg.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// [2026-12-30] 青春活力 · 毛玻璃胶囊主题：主色冰蓝 #3B9BFF，辅色活力青/蜜桃橙，页底改为云雾渐变底。
val SeedTeal = Color(0xFF3B9BFF)
val SeedAmber = Color(0xFFFF9F43)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5AA9FF),
    onPrimary = Color(0xFF04203F),
    primaryContainer = Color(0xFF1A3C68),
    onPrimaryContainer = Color(0xFFD7E9FF),
    secondary = Color(0xFFFF9F43),
    onSecondary = Color(0xFF3D2600),
    secondaryContainer = Color(0xFF543612),
    onSecondaryContainer = Color(0xFFFFE2BE),
    tertiary = Color(0xFF22D3A6),
    onTertiary = Color(0xFF00382A),
    tertiaryContainer = Color(0xFF0E4F43),
    onTertiaryContainer = Color(0xFFB8F5E5),
    background = Color(0xFF0D1220),
    onBackground = Color(0xFFF6F8FF),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF6F8FF),
    surfaceVariant = Color(0xFF1B2437),
    onSurfaceVariant = Color(0xFFACB9D2),
    outline = Color(0xFF7A8BA8),
    outlineVariant = Color(0xFF2A3550),
    surfaceContainerLowest = Color(0xFF0B101E),
    surfaceContainerLow = Color(0xFF141B29),
    surfaceContainer = Color(0xFF182033),
    surfaceContainerHigh = Color(0xFF1B2437),
    surfaceContainerHighest = Color(0xFF222D42),
)

private val LightColors = lightColorScheme(
    primary = SeedTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E9FF),
    onPrimaryContainer = Color(0xFF062544),
    secondary = SeedAmber,
    onSecondary = Color(0xFF3A2600),
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF2A1A00),
    tertiary = Color(0xFF22D3A6),
    onTertiary = Color(0xFF00382A),
    tertiaryContainer = Color(0xFFB8F5E5),
    onTertiaryContainer = Color(0xFF00382A),
    background = Color(0xFFF2F6FF),
    onBackground = Color(0xFF14181F),
    surface = Color.White,
    onSurface = Color(0xFF14181F),
    surfaceVariant = Color(0xFFEEF3FB),
    onSurfaceVariant = Color(0xFF525B6B),
    outline = Color(0xFF8A9AB3),
    outlineVariant = Color(0xFFD5E0EF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F9FF),
    surfaceContainer = Color(0xFFEEF4FD),
    surfaceContainerHigh = Color(0xFFE6EEF9),
    surfaceContainerHighest = Color(0xFFDDE8F6),
)

@Composable
fun LsfgTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicAvailable = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        dynamicAvailable -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalLiquidGlassDark provides darkTheme,
        LocalLiquidGlassDynamic provides dynamicAvailable,
    ) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
