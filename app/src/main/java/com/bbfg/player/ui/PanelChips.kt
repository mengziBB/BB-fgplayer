package com.bbfg.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbfg.player.ui.theme.liquidGlassActivePill
import com.bbfg.player.ui.theme.liquidGlassPressScale
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette

internal val PanelToolbarChipHeight = 50.dp
internal val PanelToolbarChipFontSize = 15.sp
// [2026-12-29] 顶部插帧选项更柔和紧凑（约 36dp 高 / 13sp 字），单行横滑保留全部档位
internal val PanelTopChipHeight = 36.dp
internal val PanelTopChipFontSize = 13.sp

// [2026-12-29] 播放器统一柔和冰蓝令牌（用于旧调用方 / 侧边面板 Material 主题）
internal val PanelBlueStart = Color(0xFF389BFF)
internal val PanelBlueEnd = Color(0xFF1E73E8)
internal val PanelBlueBorder = Color(0xFF9BDCFF)
internal val PanelChipSelectedContainer = PanelBlueStart
internal val PanelChipSelectedBorder = PanelBlueBorder
internal val PanelChipUnselectedContainer = Color.White.copy(alpha = 0.07f)
internal val PanelChipUnselectedBorder = Color.White.copy(alpha = 0.16f)
internal val PanelChipUnselectedText = Color.White.copy(alpha = 0.88f)

/**
 * [2026-12-29] 播放器侧边面板 / 顶部插帧胶囊的液态玻璃 Chip。
 * 选中态：通透冰蓝/动态主题色竖向渐变 + 顶部高光细边；未选中态：轻盈半透明烟熏玻璃 + 渐变高光细边；
 * 按压缩放 0.92f，全部为纯 Compose 实现，无外部模糊依赖。
 */
@Composable
internal fun PanelFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    fontSize: TextUnit = 14.sp,
) {
    val palette = rememberLiquidGlassPalette(player = true)
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = height)
            .liquidGlassPressScale(interaction)
            .then(
                if (selected) {
                    Modifier.liquidGlassActivePill(shape = shape, palette = palette)
                } else {
                    Modifier.liquidGlassSurface(
                        shape = shape,
                        palette = palette,
                        borderWidth = 0.5.dp,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = when {
                !enabled -> palette.chipText.copy(alpha = 0.35f)
                selected -> palette.onActive
                else -> palette.chipText
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = fontSize,
            maxLines = 1,
        )
    }
}

/**
 * [2026-12-29] 播放器操作按钮 Chip 的液态玻璃版本；保留既有调用签名。
 * 底部快捷栏已改为无边框悬浮玻璃岛内嵌按钮（见 PlayerScreen.DockActionChip），此组件供需要独立胶囊的场景使用。
 */
@Composable
internal fun PanelActionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    unselectedContainerColor: Color = PanelChipUnselectedContainer,
    unselectedBorderColor: Color = PanelChipUnselectedBorder,
    selectedContainerColor: Color = PanelChipSelectedContainer,
    selectedBorderColor: Color = PanelChipSelectedBorder,
    minHeight: Dp = PanelToolbarChipHeight,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val palette = rememberLiquidGlassPalette(player = true)
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .liquidGlassPressScale(interaction)
            .then(
                if (selected) {
                    Modifier.liquidGlassActivePill(shape = shape, palette = palette)
                } else {
                    Modifier.liquidGlassSurface(shape = shape, palette = palette, borderWidth = 0.5.dp)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = when {
                !enabled -> palette.chipText.copy(alpha = 0.35f)
                selected -> palette.onActive
                else -> palette.chipText
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = PanelToolbarChipFontSize,
            maxLines = 1,
        )
    }
}
