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
import androidx.compose.ui.unit.dp

internal val PanelChipSelectedContainer = Color(0xFF00A896)
internal val PanelChipSelectedBorder = Color(0xFF66FFF2)
internal val PanelChipUnselectedContainer = Color.White.copy(alpha = 0.08f)
internal val PanelChipUnselectedBorder = Color.White.copy(alpha = 0.22f)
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
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        label = {
            Text(
                text,
                color = if (selected && enabled) Color.White else PanelChipUnselectedText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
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
