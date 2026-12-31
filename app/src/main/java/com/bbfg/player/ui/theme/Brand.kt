package com.bbfg.player.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bbfg.player.ui.theme.contentSolidSurface
import com.bbfg.player.ui.theme.liquidGlassActivePill

/**
 * [2026-12-28] 清新活力的品牌色板：青绿主色 + 天蓝/琥珀/珊瑚点缀，
 * 参考 Infuse / VidHub / Nova 的「大圆角卡片 + 柔和渐变 + 高对比强调色」风格。
 */
object BrandColors {
    val Teal = Color(0xFF0EA5E9)
    val TealBright = Color(0xFF22D3A6)
    val Cyan = Color(0xFF22D3EE)
    val Sky = Color(0xFF3B9BFF)
    val Coral = Color(0xFFFF6B6B)
    val Amber = Color(0xFFFF9F43)
    val Violet = Color(0xFF9B7BFF)

    // [2026-12-30] 青春活力 · 毛玻璃胶囊：鲜亮双色微渐变
    val PlayGradient = listOf(YouthFreshStart, YouthFreshEnd)
    val WarmGradient = listOf(YouthWarmStart, YouthWarmEnd)

    private val FolderGradients = listOf(
        listOf(YouthPrimaryStart, YouthPrimaryEnd),
        listOf(YouthAccentStart, YouthAccentEnd),
        listOf(YouthWarmStart, YouthWarmEnd),
        listOf(YouthFreshStart, YouthFreshEnd),
        listOf(Color(0xFF38BDF8), Color(0xFF6366F1)),
    )

    /** 根据文件夹路径稳定取一组渐变，避免每次重组闪烁。 */
    fun folderGradient(seed: String): List<Color> {
        var h = 0
        for (c in seed) h = (h * 31 + c.code) and 0x7fffffff
        return FolderGradients[h % FolderGradients.size]
    }

    fun videoGradient(seed: String): List<Color> {
        var h = 7
        for (c in seed) h = (h * 31 + c.code) and 0x7fffffff
        return if (h % 2 == 0) {
            listOf(YouthFreshStart, YouthFreshEnd)
        } else {
            listOf(YouthPrimaryStart, YouthAccentEnd)
        }
    }
}

/**
 * [2026-12-29] 白色模式 / 黑色模式自适应的液态玻璃胶囊操作按钮，用于媒体库/播放列表/历史的轻量入口。
 * 传入 containerColor（如 scheme.primary）时显示通透主题色激活玻璃；默认显示半透明玻璃与细高光边。
 */
@Composable
fun BrandActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    val palette = rememberLiquidGlassPalette()
    val shape = RoundedCornerShape(50)
    val highlighted = containerColor != Color.Unspecified
    val interaction = remember { MutableInteractionSource() }
    val textColor = when {
        !enabled -> palette.textSecondary.copy(alpha = 0.45f)
        highlighted -> palette.onActive
        contentColor != Color.Unspecified -> contentColor
        else -> palette.textPrimary
    }
    // [2026-12-30] 青春毛玻璃胶囊：主操作使用鲜亮双色渐变 + 白色高光边；普通操作使用清晰 1dp 轮廓胶囊
    Row(
        modifier = modifier
            .liquidGlassPressScale(interaction)
            .then(
                if (highlighted) {
                    Modifier.liquidGlassActivePill(
                        shape = shape,
                        palette = palette,
                        borderWidth = 1.dp,
                        shadowElevation = 2.dp,
                    )
                } else {
                    Modifier.contentSolidSurface(
                        shape = shape,
                        palette = palette,
                        borderWidth = 1.dp,
                        shadowElevation = 1.dp,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
