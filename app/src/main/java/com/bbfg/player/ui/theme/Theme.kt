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

// [2026-12-29] OriginOS 7 HD 液态玻璃主题：默认主色改为柔和冰蓝 #3B9BFF，深色页底改为深空冷灰黑。
val SeedTeal = Color(0xFF3B9BFF)
val SeedAmber = Color(0xFFF5A742)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6CB6FF),
    onPrimary = Color(0xFF04203F),
    primaryContainer = Color(0xFF173B63),
    onPrimaryContainer = Color(0xFFD7E9FF),
    secondary = Color(0xFFF5C46B),
    onSecondary = Color(0xFF3D2A00),
    secondaryContainer = Color(0xFF4F3B16),
    onSecondaryContainer = Color(0xFFFFE3B0),
    tertiary = Color(0xFFFF9A8B),
    onTertiary = Color(0xFF4F0E07),
    tertiaryContainer = Color(0xFF6B2118),
    onTertiaryContainer = Color(0xFFFFDAD3),
    background = Color(0xFF0B0E14),
    onBackground = Color(0xFFF2F5FA),
    surface = Color(0xFF111621),
    onSurface = Color(0xFFF2F5FA),
    surfaceVariant = Color(0xFF1B2230),
    onSurfaceVariant = Color(0xFFA4AEBE),
    outline = Color(0xFF7B8798),
    outlineVariant = Color(0xFF2B3444),
    surfaceContainerLowest = Color(0xFF070A0F),
    surfaceContainerLow = Color(0xFF10141C),
    surfaceContainer = Color(0xFF171D29),
    surfaceContainerHigh = Color(0xFF1B212E),
    surfaceContainerHighest = Color(0xFF232B3A),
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
    tertiary = Color(0xFFF26B5B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD4),
    onTertiaryContainer = Color(0xFF410A04),
    background = Color(0xFFF3F5F9),
    onBackground = Color(0xFF14181F),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF14181F),
    surfaceVariant = Color(0xFFE7EBF2),
    onSurfaceVariant = Color(0xFF525B6B),
    outline = Color(0xFF8A94A6),
    outlineVariant = Color(0xFFD5DBE5),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F7FA),
    surfaceContainer = Color(0xFFEEF1F6),
    surfaceContainerHigh = Color(0xFFE9EDF4),
    surfaceContainerHighest = Color(0xFFE1E6EF),
)

@Composable
fun LsfgTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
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
