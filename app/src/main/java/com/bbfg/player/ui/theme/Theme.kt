package com.bbfg.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val SeedTeal = Color(0xFF0E8C82)
val SeedAmber = Color(0xFFF59E0B)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5FE3D3),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF0B4A46),
    onPrimaryContainer = Color(0xFFB6F5EC),
    secondary = Color(0xFFFFC65C),
    onSecondary = Color(0xFF3D2A00),
    secondaryContainer = Color(0xFF573F12),
    onSecondaryContainer = Color(0xFFFFE2A8),
    tertiary = Color(0xFFFF9A8B),
    onTertiary = Color(0xFF4F0E07),
    tertiaryContainer = Color(0xFF6B2118),
    onTertiaryContainer = Color(0xFFFFDAD3),
    background = Color(0xFF081214),
    onBackground = Color(0xFFDCECEA),
    surface = Color(0xFF0C181A),
    onSurface = Color(0xFFDCECEA),
    surfaceVariant = Color(0xFF223638),
    onSurfaceVariant = Color(0xFFAFC7C4),
    outline = Color(0xFF7B9592),
    outlineVariant = Color(0xFF3B5152),
    surfaceContainerLowest = Color(0xFF050C0E),
    surfaceContainerLow = Color(0xFF101F21),
    surfaceContainer = Color(0xFF142628),
    surfaceContainerHigh = Color(0xFF1A2E31),
    surfaceContainerHighest = Color(0xFF22393C),
)

private val LightColors = lightColorScheme(
    primary = SeedTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8F3EA),
    onPrimaryContainer = Color(0xFF00201D),
    secondary = SeedAmber,
    onSecondary = Color(0xFF3A2600),
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF2A1A00),
    tertiary = Color(0xFFF26B5B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD4),
    onTertiaryContainer = Color(0xFF410A04),
    background = Color(0xFFF2FAF8),
    onBackground = Color(0xFF0F1F1E),
    surface = Color(0xFFF7FCFB),
    onSurface = Color(0xFF0F1F1E),
    surfaceVariant = Color(0xFFD8E9E6),
    onSurfaceVariant = Color(0xFF4A5F5D),
    outline = Color(0xFF7B9390),
    outlineVariant = Color(0xFFC4D8D5),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFECF6F4),
    surfaceContainer = Color(0xFFE6F2F0),
    surfaceContainerHigh = Color(0xFFDEEDEA),
    surfaceContainerHighest = Color(0xFFD6E7E4),
)

@Composable
fun LsfgTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
