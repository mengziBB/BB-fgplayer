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
 * [2026-12-30] 青春活力 · 毛玻璃胶囊（Vibrant Glass Capsule）设计令牌。
 *
 * 核心规则：
 * 1. 背景拒绝纯白/死黑：浅色云雾渐变 #F2F6FF → #F7F2FF → #EFFAF8；深色深蓝紫/青蓝 #0D1220 → #111827；
 * 2. 清晰的毛玻璃轮廓：浅色 White 0.92→0.78 + 1dp 描边（White → #C9D6E8）；深色 #243044 0.72→#141B29 0.62
 *    + 1dp 渐变高光边（White 0.32→0.08）；播放器侧边面板等文字密集区使用更高不透明度 Regular；
 * 3. 鲜亮功能色：主操作冰蓝 #3B9BFF→#2272FF；活力青 #22D3A6→#0EA5E9；暖阳橙 #FF9F43→#FF6B6B；
 *    少女紫 #9B7BFF→#6C63FF；同视图以 1 个主色为主；
 * 4. 胶囊优先、触控热区 ≥44dp、按压 0.94~0.96 回弹，系统关闭动画时跳过；
 * 5. 内容层卡片使用 16~24dp 大圆角 + 清晰 1dp 轮廓 + 细微渐变，不做无边框大灰块。
 */
val LocalLiquidGlassDark = staticCompositionLocalOf { false }
val LocalLiquidGlassDynamic = staticCompositionLocalOf { false }

val PlayerLiquidIceBlue = Color(0xFF3B9BFF)

val YouthPrimaryStart = Color(0xFF3B9BFF)
val YouthPrimaryEnd = Color(0xFF2272FF)
val YouthFreshStart = Color(0xFF22D3A6)
val YouthFreshEnd = Color(0xFF0EA5E9)
val YouthWarmStart = Color(0xFFFF9F43)
val YouthWarmEnd = Color(0xFFFF6B6B)
val YouthAccentStart = Color(0xFF9B7BFF)
val YouthAccentEnd = Color(0xFF6C63FF)

/**
 * 播放器玻璃材质语义分档：
 * - Clear：浮于视频上的轻量胶囊/徽标；
 * - ClearProminent：中央播放/切集与锁屏等大按钮，提高不透明度保证清晰可读；
 * - Regular：文字密集面板与底部玻璃岛。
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
    val pageGradient: List<Color>,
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
    val contentTop: Color,
    val contentBottom: Color,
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
    // 鲜亮双色渐变：默认冰蓝 #3B9BFF → #2272FF；动态色彩时由主题主色派生亮丽渐变
    val activeTop = if (!dynamic) {
        YouthPrimaryStart
    } else {
        lerp(activeBase, Color.White, 0.12f)
    }
    val activeBottom = if (!dynamic) {
        YouthPrimaryEnd
    } else {
        lerp(activeBase, Color.Black, 0.16f)
    }
    val onActive = if (!dark && activeBottom.luminance() > 0.62f) scheme.onPrimary else Color.White

    if (player) {
        val clear = playerVariant == PlayerGlassVariant.Clear
        val prominent = playerVariant == PlayerGlassVariant.ClearProminent
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = true,
            pageBackground = Color(0xFF0B101E),
            pageGradient = listOf(Color(0xFF0D1220), Color(0xFF111827)),
            glassTop = Color(0xFF243044).copy(
                alpha = when {
                    clear -> 0.44f
                    prominent -> 0.68f
                    else -> 0.78f
                },
            ),
            glassBottom = Color(0xFF141B29).copy(
                alpha = when {
                    clear -> 0.34f
                    prominent -> 0.58f
                    else -> 0.68f
                },
            ),
            borderTop = Color.White,
            borderTopAlpha = 0.32f,
            borderBottom = Color.White.copy(alpha = 0.08f),
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.78f),
            chipFill = Color.White.copy(alpha = 0.08f),
            chipBorderTop = Color.White.copy(alpha = 0.28f),
            chipBorderBottom = Color.White.copy(alpha = 0.08f),
            chipText = Color.White.copy(alpha = 0.90f),
            activeBase = activeBase,
            activeTop = activeTop.copy(alpha = 0.97f),
            activeBottom = activeBottom.copy(alpha = 0.92f),
            onActive = onActive,
            shadowColor = Color.Black.copy(alpha = 0.42f),
            dockShadowElevation = 8.dp,
            contentTop = Color(0xFF1B2437),
            contentBottom = Color(0xFF141B29),
            contentOutline = Color.White.copy(alpha = 0.10f),
        )
    }
    if (dark) {
        return LiquidGlassPalette(
            isDark = true,
            isPlayer = false,
            pageBackground = Color(0xFF111827),
            pageGradient = listOf(Color(0xFF0D1220), Color(0xFF111827)),
            glassTop = Color(0xFF243044).copy(alpha = 0.72f),
            glassBottom = Color(0xFF141B29).copy(alpha = 0.62f),
            borderTop = Color.White,
            borderTopAlpha = 0.32f,
            borderBottom = Color.White.copy(alpha = 0.08f),
            textPrimary = Color(0xFFF6F8FF),
            textSecondary = Color(0xFFACB9D2),
            chipFill = Color.White.copy(alpha = 0.08f),
            chipBorderTop = Color.White.copy(alpha = 0.26f),
            chipBorderBottom = Color.White.copy(alpha = 0.08f),
            chipText = Color(0xFFF2F5FA),
            activeBase = activeBase,
            activeTop = activeTop.copy(alpha = 0.97f),
            activeBottom = activeBottom.copy(alpha = 0.92f),
            onActive = onActive,
            shadowColor = Color.Black.copy(alpha = 0.50f),
            dockShadowElevation = 8.dp,
            contentTop = Color(0xFF1B2437),
            contentBottom = Color(0xFF141B29),
            contentOutline = Color.White.copy(alpha = 0.10f),
        )
    }
    return LiquidGlassPalette(
        isDark = false,
        isPlayer = false,
        pageBackground = Color(0xFFEFFAF8),
        pageGradient = listOf(
            Color(0xFFF2F6FF),
            Color(0xFFF7F2FF),
            Color(0xFFEFFAF8),
        ),
        glassTop = Color.White.copy(alpha = 0.92f),
        glassBottom = Color.White.copy(alpha = 0.78f),
        borderTop = Color.White,
        borderTopAlpha = 0.98f,
        borderBottom = Color(0xFFC9D6E8),
        textPrimary = Color(0xFF14181F),
        textSecondary = Color(0xFF525B6B),
        chipFill = Color.White.copy(alpha = 0.68f),
        chipBorderTop = Color.White,
        chipBorderBottom = Color(0xFFC9D6E8),
        chipText = Color(0xFF14181F),
        activeBase = activeBase,
        activeTop = activeTop.copy(alpha = 0.97f),
        activeBottom = activeBottom.copy(alpha = 0.92f),
        onActive = onActive,
        shadowColor = Color(0xFF2B4A78).copy(alpha = 0.18f),
        dockShadowElevation = 8.dp,
        contentTop = Color.White,
        contentBottom = Color(0xFFF8FBFF),
        contentOutline = Color(0xFFC9D6E8),
    )
}

/** 半透明烟熏/亮白玻璃面（仅用于功能层）：竖向 sheen 渐变 + 清晰 1dp 高光细边 + 可选柔和阴影。 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    palette: LiquidGlassPalette,
    darkTint: Color = palette.glassBottom,
    topHighlightAlpha: Float = palette.borderTopAlpha,
    borderWidth: Dp = 1.dp,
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
    borderWidth: Dp = 1.dp,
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
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.12f),
                    ),
                ),
            ),
            shape,
        )
}

/**
 * 中性单色选中态：用于非主操作的普通选中项，避免一屏出现多个着色控件。
 * - 播放器/深色：柔白半透明高对比填充（White 0.26 → 0.18）+ 1dp 亮高光边 + 纯白文字；
 * - 浅色：Black 0.10 柔和中性填充 + 清晰白/冷灰边 + 深墨色文字。
 */
fun Modifier.liquidGlassSelectedNeutral(
    shape: Shape = RoundedCornerShape(50),
    palette: LiquidGlassPalette,
    borderWidth: Dp = 1.dp,
): Modifier {
    val fill = if (palette.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.18f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = 0.12f),
                Color.Black.copy(alpha = 0.08f),
            ),
        )
    }
    val border = if (palette.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.14f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.85f),
                Color(0xFFC9D6E8),
            ),
        )
    }
    return this
        .clip(shape)
        .background(fill, shape)
        .border(BorderStroke(width = borderWidth, brush = border), shape)
}

/**
 * 内容层大圆角卡片：细微竖向渐变 + 清晰 1dp 轮廓 + 轻柔和阴影，避免无边框大灰块。
 * 浅色：White → #F8FBFF + #C9D6E8 1dp；深色：#1B2437 → #141B29 + White 0.10f 1dp。
 */
fun Modifier.contentSolidSurface(
    shape: Shape,
    palette: LiquidGlassPalette,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 1.dp,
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
            Brush.verticalGradient(listOf(palette.contentTop, palette.contentBottom)),
            shape,
        )
        .border(borderWidth, palette.contentOutline, shape)
}

/** 圆形液态玻璃按钮底：普通态用烟熏玻璃，active=true 时切为冰蓝/主题色激活玻璃。 */
fun Modifier.liquidGlassCircle(
    palette: LiquidGlassPalette,
    active: Boolean = false,
    shadowElevation: Dp = 1.dp,
    borderWidth: Dp = 1.dp,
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
 * 统一轻按缩放反馈：按压时平滑缩放到 0.95f，松手回弹到 1f。需与 clickable 共用同一 interactionSource。
 * 遵循系统「减少动态效果 / 降低动效」：动画缩放为 0f 时直接返回原比例，不做弹性缩放。
 */
@Composable
fun Modifier.liquidGlassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f,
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
