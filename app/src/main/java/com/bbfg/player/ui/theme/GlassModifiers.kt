package com.bbfg.player.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [2026-12-29] 「深空液态玻璃（Liquid Glass）」设计令牌。
 *
 * 严格区分四套材质参数，避免浅色/深色/播放器/动态色彩混用：
 * 1. 白色模式（浅色界面）：冷灰白页底 + 白色半透明渐变功能层 + 顶部亮边/底部细黑轮廓；
 *    内容层卡片使用纯白实色 + 极淡轮廓（不使用玻璃反光边）；
 * 2. 黑色模式（深色界面）：深空冷灰黑页底 + 深蓝灰半透明渐变功能层 + 顶部柔白高光/底部极淡白边；
 *    内容层卡片使用 #151922 实色 + 极淡 White 0.06f 轮廓；
 * 3. 播放器强制暗色：无论白色/黑色模式，播放器功能层一律使用 dark/player 烟熏玻璃令牌；
 *    进一步拆分为 Clear（浮在视频上的轻量控件）与 Regular（文字密集的侧边面板/玻璃岛）两档；
 * 4. 动态色彩：激活态基色优先取 MaterialTheme.colorScheme.primary；播放器在未启用动态色彩时
 *    回落为柔和冰蓝 #3B9BFF。
 */
val LocalLiquidGlassDark = staticCompositionLocalOf { false }
val LocalLiquidGlassDynamic = staticCompositionLocalOf { false }

val PlayerLiquidIceBlue = Color(0xFF3B9BFF)

/**
 * 播放器玻璃材质语义分档：
 * - Clear：浮于视频之上的轻量胶囊/徽标；
 * - ClearProminent：中央播放/切集与锁屏等大按钮，提高不透明度保证清晰可读；
 * - Regular：文字密集面板与玻璃岛。
 */
enum class PlayerGlassVariant {
    Clear,
    ClearProminent,
    Regular,
}

data class LiquidGlassPalette(
    val isDark: Boolean,
    val isPlayer: Boolean,
    val pageBackground: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val borderTop: Color,
    val borderTopAlpha: Float,
    val borderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val chipFill: Color,
    val chipBorderTop: Color,
    val chipBorderBottom: Color,
    val chipText: Color,
    val activeBase: Color,
    val activeTop: Color,
    val activeBottom: Color,
    val onActive: Color,
    val shadowColor: Color,
    val dockShadowElevation: Dp,
    val contentSurface: Color,
    val contentOutline: Color,
)

@Composable
fun rememberLiquidGlassPalette(
    player: Boolean = false,
    playerVariant: PlayerGlassVariant = PlayerGlassVariant.Regular,
): LiquidGlassPalette {
    val scheme = MaterialTheme.colorScheme
    val dark = if (player) true else LocalLiquidGlassDark.current
    val dynamic = LocalLiquidGlassDynamic.current
    val activeBase = when {
        player && !dynamic -> PlayerLiquidIceBlue
        else -> scheme.primary
    }
    val activeTop = lerp(activeBase, Color.White, 0.22f).copy(alpha = 0.88f)
    val activeBottom = lerp(activeBase, Color.Black, 0.12f).copy(alpha = 0.72f)
    val onActive = if (!dark && activeBase.luminance() > 0.58f) scheme.onPrimary else Color.White

    if (player) {
        val clear = playerVariant == PlayerGlassVariant.Clear
        val prominent = playerVariant == PlayerGlassVariant.ClearProminent
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = true,
            pageBackground = Color(0xFF05070B),
            glassTop = Color(0xFF1D2433).copy(
                alpha = when {
                    clear -> 0.34f
                    prominent -> 0.64f
                    else -> 0.78f
                },
            ),
            glassBottom = Color(0xFF0E121A).copy(
                alpha = when {
                    clear -> 0.24f
                    prominent -> 0.54f
                    else -> 0.84f
                },
            ),
            borderTop = Color.White,
            borderTopAlpha = 0.30f,
            borderBottom = Color.White.copy(alpha = if (clear || prominent) 0.08f else 0.06f),
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.72f),
            chipFill = Color.White.copy(alpha = if (clear || prominent) 0.08f else 0.07f),
            chipBorderTop = Color.White.copy(alpha = 0.26f),
            chipBorderBottom = Color.White.copy(alpha = if (clear || prominent) 0.08f else 0.05f),
            chipText = Color.White.copy(alpha = 0.88f),
            activeBase = activeBase,
            activeTop = activeTop,
            activeBottom = activeBottom,
            onActive = onActive,
            shadowColor = Color.Black.copy(alpha = 0.42f),
            dockShadowElevation = 8.dp,
            contentSurface = Color(0xFF151922),
            contentOutline = Color.White.copy(alpha = 0.06f),
        )
    }
    if (dark) {
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = false,
            pageBackground = Color(0xFF0B0E14),
            glassTop = Color(0xFF1B212E).copy(alpha = 0.82f),
            glassBottom = Color(0xFF10141C).copy(alpha = 0.74f),
            borderTop = Color.White,
            borderTopAlpha = 0.26f,
            borderBottom = Color.White.copy(alpha = 0.05f),
            textPrimary = Color(0xFFF2F5FA),
            textSecondary = Color(0xFFA4AEBE),
            chipFill = Color.White.copy(alpha = 0.07f),
            chipBorderTop = Color.White.copy(alpha = 0.20f),
            chipBorderBottom = Color.White.copy(alpha = 0.05f),
            chipText = Color(0xFFF2F5FA),
            activeBase = activeBase,
            activeTop = activeTop,
            activeBottom = activeBottom,
            onActive = onActive,
            shadowColor = Color.Black.copy(alpha = 0.50f),
            dockShadowElevation = 8.dp,
            contentSurface = Color(0xFF151922),
            contentOutline = Color.White.copy(alpha = 0.06f),
        )
    }
    return LiquidGlassPalette(
        isDark = false,
        isPlayer = false,
        pageBackground = Color(0xFFF3F5F9),
        glassTop = Color.White.copy(alpha = 0.86f),
        glassBottom = Color.White.copy(alpha = 0.76f),
        borderTop = Color.White,
        borderTopAlpha = 0.95f,
        borderBottom = Color.Black.copy(alpha = 0.08f),
        textPrimary = Color(0xFF14181F),
        textSecondary = Color(0xFF525B6B),
        chipFill = Color.Black.copy(alpha = 0.05f),
        chipBorderTop = Color.Black.copy(alpha = 0.06f),
        chipBorderBottom = Color.Black.copy(alpha = 0.06f),
        chipText = Color(0xFF14181F),
        activeBase = activeBase,
        activeTop = activeTop,
        activeBottom = activeBottom,
        onActive = onActive,
        shadowColor = Color(0xFF0B1A2E).copy(alpha = 0.18f),
        dockShadowElevation = 8.dp,
        contentSurface = Color.White,
        contentOutline = Color(0xFFE5E9F0),
    )
}

/** 半透明烟熏/亮白玻璃面（仅用于功能层）：竖向 sheen 渐变 + 竖向渐变细高光边。 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    palette: LiquidGlassPalette,
    darkTint: Color = palette.glassBottom,
    topHighlightAlpha: Float = palette.borderTopAlpha,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 0.dp,
): Modifier {
    var base = this
    if (shadowElevation > 0.dp) {
        base = base.shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = palette.shadowColor,
            spotColor = palette.shadowColor,
        )
    }
    return base
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(palette.glassTop, darkTint)),
            shape,
        )
        .border(
            BorderStroke(
                width = borderWidth,
                brush = Brush.verticalGradient(
                    listOf(
                        palette.borderTop.copy(alpha = topHighlightAlpha.coerceIn(0f, 1f)),
                        palette.borderBottom,
                    ),
                ),
            ),
            shape,
        )
}

/** 激活态通透冰蓝/主题色玻璃胶囊（仅保留给视图内 1~2 个着色主操作）。 */
fun Modifier.liquidGlassActivePill(
    shape: Shape = RoundedCornerShape(50),
    palette: LiquidGlassPalette,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 0.dp,
): Modifier {
    var base = this
    if (shadowElevation > 0.dp) {
        base = base.shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = palette.shadowColor,
            spotColor = palette.shadowColor,
        )
    }
    return base
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(palette.activeTop, palette.activeBottom)),
            shape,
        )
        .border(
            BorderStroke(
                width = borderWidth,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.10f),
                    ),
                ),
            ),
            shape,
        )
}

/**
 * 中性单色选中态：用于非主操作的普通选中项，避免一屏出现多个着色控件。
 * - 播放器/深色：柔白半透明高对比填充（White 0.22 → 0.14）+ 0.75dp 亮高光边 + 纯白文字；
 * - 浅色：Black 0.10 柔和中性填充 + 深墨色文字。
 */
fun Modifier.liquidGlassSelectedNeutral(
    shape: Shape = RoundedCornerShape(50),
    palette: LiquidGlassPalette,
    borderWidth: Dp = 0.75.dp,
): Modifier {
    val fill = if (palette.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.14f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = 0.11f),
                Color.Black.copy(alpha = 0.08f),
            ),
        )
    }
    val border = if (palette.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.12f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.65f),
                Color.Black.copy(alpha = 0.10f),
            ),
        )
    }
    return this
        .clip(shape)
        .background(fill, shape)
        .border(BorderStroke(width = borderWidth, brush = border), shape)
}

/**
 * 内容层实色表面：普通卡片/列表行/设置分组专用，不使用玻璃反光边。
 * 浅色纯白 #FFFFFF + #E5E9F0 0.5dp；深色 #151922 + White 0.06f 0.5dp。
 */
fun Modifier.contentSolidSurface(
    shape: Shape,
    palette: LiquidGlassPalette,
    borderWidth: Dp = 0.5.dp,
): Modifier = this
    .clip(shape)
    .background(palette.contentSurface, shape)
    .border(borderWidth, palette.contentOutline, shape)

/** 圆形液态玻璃按钮底：普通态用烟熏玻璃，active=true 时切为冰蓝/主题色激活玻璃。 */
fun Modifier.liquidGlassCircle(
    palette: LiquidGlassPalette,
    active: Boolean = false,
    shadowElevation: Dp = 1.dp,
    borderWidth: Dp = 0.75.dp,
): Modifier = if (active) {
    liquidGlassActivePill(
        shape = CircleShape,
        palette = palette,
        borderWidth = borderWidth,
        shadowElevation = shadowElevation,
    )
} else {
    liquidGlassSurface(
        shape = CircleShape,
        palette = palette,
        borderWidth = borderWidth,
        shadowElevation = shadowElevation,
    )
}

/**
 * 统一轻按缩放反馈：按压时平滑缩放到 0.92f，松手回弹到 1f。需与 clickable 共用同一 interactionSource。
 * 遵循系统「减少动态效果 / 降低动效」：动画缩放为 0f 时直接返回原比例，不做弹性缩放。
 */
@Composable
fun Modifier.liquidGlassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.92f,
): Modifier {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            )
        },
        label = "liquidGlassPressScale",
    )
    if (reduceMotion) return this
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 供页面卡片/弹窗使用的轻量阴影颜色（浅色模式低透明环境色，深色模式柔和黑）。 */
@Composable
fun liquidGlassShadowColor(): Color = rememberLiquidGlassPalette().shadowColor
