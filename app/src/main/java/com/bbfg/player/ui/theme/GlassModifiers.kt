package com.bbfg.player.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [2026-12-29] OriginOS 7 HD 风格「深空液态玻璃（Liquid Glass）」设计令牌。
 *
 * 严格区分四套材质参数，避免浅色/深色/播放器/动态色彩混用：
 * 1. 白色模式（浅色界面）：冷灰白页底 + 白色半透明渐变卡片 + 顶部亮边/底部细黑轮廓；
 * 2. 黑色模式（深色界面）：深空冷灰黑页底 + 深蓝灰半透明渐变卡片 + 顶部柔白高光/底部极淡白边；
 * 3. 播放器强制暗色：无论白色/黑色模式，PlayerScreen 及其侧边面板/跳过面板/插帧胶囊一律使用
 *    dark/player 烟熏玻璃令牌，绝不变亮白；
 * 4. 动态色彩：激活态基色优先取 MaterialTheme.colorScheme.primary；播放器在未启用动态色彩时
 *    回落为柔和冰蓝 #3B9BFF。
 */
val LocalLiquidGlassDark = staticCompositionLocalOf { false }
val LocalLiquidGlassDynamic = staticCompositionLocalOf { false }

val PlayerLiquidIceBlue = Color(0xFF3B9BFF)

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
)

@Composable
fun rememberLiquidGlassPalette(player: Boolean = false): LiquidGlassPalette {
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
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = true,
            pageBackground = Color(0xFF05070B),
            glassTop = Color(0xFF1D2433).copy(alpha = 0.74f),
            glassBottom = Color(0xFF0E121A).copy(alpha = 0.82f),
            borderTop = Color.White,
            borderTopAlpha = 0.30f,
            borderBottom = Color.White.copy(alpha = 0.06f),
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.72f),
            chipFill = Color.White.copy(alpha = 0.07f),
            chipBorderTop = Color.White.copy(alpha = 0.26f),
            chipBorderBottom = Color.White.copy(alpha = 0.05f),
            chipText = Color.White.copy(alpha = 0.88f),
            activeBase = activeBase,
            activeTop = activeTop,
            activeBottom = activeBottom,
            onActive = onActive,
            shadowColor = Color.Black.copy(alpha = 0.42f),
            dockShadowElevation = 8.dp,
        )
    }
    if (dark) {
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = false,
            pageBackground = Color(0xFF0B0E14),
            glassTop = Color(0xFF1B212E).copy(alpha = 0.78f),
            glassBottom = Color(0xFF10141C).copy(alpha = 0.68f),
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
        )
    }
    return LiquidGlassPalette(
        isDark = false,
        isPlayer = false,
        pageBackground = Color(0xFFF3F5F9),
        glassTop = Color.White.copy(alpha = 0.88f),
        glassBottom = Color.White.copy(alpha = 0.72f),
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
    )
}

/** 半透明烟熏/亮白玻璃面：竖向 sheen 渐变 + 竖向渐变细高光边（非生硬纯白实线）。 */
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

/** 激活态通透冰蓝/主题色玻璃胶囊：竖向微渐变 + 顶部轻微白色高光边。 */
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

/** 统一轻按缩放反馈：按压时平滑缩放到 0.92f，松手回弹到 1f。需与 clickable 共用同一 interactionSource。 */
@Composable
fun Modifier.liquidGlassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.92f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidGlassPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 供页面卡片/弹窗使用的轻量阴影颜色（浅色模式低透明环境色，深色模式柔和黑）。 */
@Composable
fun liquidGlassShadowColor(): Color = rememberLiquidGlassPalette().shadowColor
