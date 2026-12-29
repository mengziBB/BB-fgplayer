package com.bbfg.player.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val PanelToolbarChipHeight = 52.dp
internal val PanelToolbarChipFontSize = 15.sp
// 顶部插帧选项不常点击，使用更紧凑的尺寸，避免喧宾夺主
internal val PanelTopChipHeight = 40.dp
internal val PanelTopChipFontSize = 13.sp

// [2026-12-29] 全播放器按钮统一点击色：采用防误触锁屏按钮的深蓝渐变 + 天蓝描边
internal val PanelBlueStart = Color(0xFF1E6FA8)
internal val PanelBlueEnd = Color(0xFF123F68)
internal val PanelBlueBorder = Color(0xFF8FD6FF)
internal val PanelChipSelectedContainer = PanelBlueStart
internal val PanelChipSelectedBorder = PanelBlueBorder
internal val PanelChipUnselectedContainer = Color(0xFFB8D9F2).copy(alpha = 0.10f)
internal val PanelChipUnselectedBorder = Color(0xFFB8D9F2).copy(alpha = 0.30f)
internal val PanelChipUnselectedText = Color(0xFFD0D8D8)

/**
 * 播放器侧边面板统一 Chip：选中态高亮填充 + 纯白粗体 + 亮色描边，
 * 未选中态低对比暗底 + 浅灰文字 + 微弱描边。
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        label = {
            Text(
                text,
                color = if (selected && enabled) Color.White else PanelChipUnselectedText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                fontSize = fontSize,
                maxLines = 1,
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = PanelChipUnselectedContainer,
            labelColor = PanelChipUnselectedText,
            selectedContainerColor = PanelChipSelectedContainer,
            selectedLabelColor = Color.White,
            disabledContainerColor = Color.White.copy(alpha = 0.04f),
            disabledLabelColor = Color.White.copy(alpha = 0.3f),
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.12f)
                selected -> PanelChipSelectedBorder
                else -> PanelChipUnselectedBorder
            },
        ),
    )
}

/**
 * [2026-12-28] 播放页操作按钮 Chip：与 [PanelFilterChip] 共用同一套圆角、胶囊底色与描边，
 * 并使用相同的工具栏尺寸（52dp 高、15sp 文字），让播放页顶部插帧选项与进度条上方操作按钮
 * 视觉完全统一。selected=true 时复用高亮主题（用于已开启的跳片头尾等状态）。
 * 可通过颜色参数微调局部色相（如播放页操作区整体偏蓝）。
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight),
        leadingIcon = leadingIcon,
        label = {
            Text(
                text,
                color = when {
                    !enabled -> Color.White.copy(alpha = 0.3f)
                    selected -> Color.White
                    else -> PanelChipUnselectedText
                },
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = PanelToolbarChipFontSize,
                maxLines = 1,
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = unselectedContainerColor,
            labelColor = PanelChipUnselectedText,
            selectedContainerColor = selectedContainerColor,
            selectedLabelColor = Color.White,
            disabledContainerColor = Color.White.copy(alpha = 0.04f),
            disabledLabelColor = Color.White.copy(alpha = 0.3f),
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.12f)
                selected -> selectedBorderColor
                else -> unselectedBorderColor
            },
        ),
    )
}
