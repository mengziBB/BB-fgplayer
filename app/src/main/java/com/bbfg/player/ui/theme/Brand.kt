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

/**
 * [2026-12-28] 清新活力的品牌色板：青绿主色 + 天蓝/琥珀/珊瑚点缀，
 * 参考 Infuse / VidHub / Nova 的「大圆角卡片 + 柔和渐变 + 高对比强调色」风格。
 */
object BrandColors {
    val Teal = Color(0xFF0E9384)
    val TealBright = Color(0xFF2DD4BF)
    val Cyan = Color(0xFF22B8CF)
    val Sky = Color(0xFF38BDF8)
    val Coral = Color(0xFFF26B5B)
    val Amber = Color(0xFFF59E0B)
    val Violet = Color(0xFF8B5CF6)

    val PlayGradient = listOf(Color(0xFF0E9384), Color(0xFF22D3EE))
    val WarmGradient = listOf(Color(0xFFF97316), Color(0xFFFB7185))

    private val FolderGradients = listOf(
        listOf(Color(0xFF0F8F84), Color(0xFF2DD4BF)),
        listOf(Color(0xFF2563EB), Color(0xFF38BDF8)),
        listOf(Color(0xFF7C3AED), Color(0xFFA78BFA)),
        listOf(Color(0xFFC2410C), Color(0xFFFB923C)),
        listOf(Color(0xFF0891B2), Color(0xFF22D3EE)),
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
            listOf(Color(0xFF0F766E), Color(0xFF14B8A6))
        } else {
            listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9))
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
    // [2026-12-30] 内容层去玻璃化：操作胶囊使用干净的实色/轻轮廓表面，每个视图仅保留 1 个着色主操作
    Row(
        modifier = modifier
            .liquidGlassPressScale(interaction)
            .clip(shape)
            .then(
                if (highlighted) {
                    Modifier.background(palette.activeBase, shape)
                } else {
                    Modifier
                        .background(palette.contentSurface, shape)
                        .border(0.5.dp, palette.contentOutline, shape)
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
