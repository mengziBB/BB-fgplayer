package com.bbfg.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbfg.player.ui.theme.PlayerGlassVariant
import com.bbfg.player.ui.theme.liquidGlassActivePill
import com.bbfg.player.ui.theme.liquidGlassPressScale
import com.bbfg.player.ui.theme.liquidGlassSelectedNeutral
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
 * - 未选中：Clear 变体轻盈半透明烟熏玻璃（玻璃区域浮于视频/面板之上）；
 * - 普通选中：中性单色选中态，避免一屏多个着色控件；
 * - 仅 `accentSelected = true` 的主开关使用透冰蓝/主题色激活胶囊；
 * - 外层触控热区至少 44×44dp，内部视觉药丸保持 34~36dp 纤细感。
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
    accentSelected: Boolean = false,
) {
    val palette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.Clear,
    )
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .liquidGlassPressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(height)
                .then(
                    when {
                        selected && accentSelected -> Modifier.liquidGlassActivePill(
                            shape = shape,
                            palette = palette,
                        )
                        selected -> Modifier.liquidGlassSelectedNeutral(
                            shape = shape,
                            palette = palette,
                        )
                        else -> Modifier.liquidGlassSurface(
                            shape = shape,
                            palette = palette,
                            borderWidth = 1.dp,
                        )
                    },
                )
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                color = when {
                    !enabled -> palette.chipText.copy(alpha = 0.35f)
                    selected && accentSelected -> palette.onActive
                    selected -> palette.textPrimary
                    else -> palette.chipText
                },
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = fontSize,
                maxLines = 1,
            )
        }
    }
}

/**
 * [2027-01-01] 侧边面板整行胶囊按钮：全宽、清晰 1dp 胶囊边框、≥56dp 大触控热区，
 * 用于速度/轨道/字幕与音轨的底部大按钮等。
 */
@Composable
internal fun PanelWideCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentSelected: Boolean = false,
    enabled: Boolean = true,
    minHeight: Dp = 56.dp,
    fontSize: TextUnit = 15.sp,
    centerText: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.Clear,
    )
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .liquidGlassPressScale(interaction)
            .then(
                when {
                    selected && accentSelected -> Modifier.liquidGlassActivePill(
                        shape = shape,
                        palette = palette,
                    )
                    selected -> Modifier.liquidGlassSelectedNeutral(
                        shape = shape,
                        palette = palette,
                    )
                    else -> Modifier.liquidGlassSurface(
                        shape = shape,
                        palette = palette,
                        borderWidth = 1.dp,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = when {
                !enabled -> palette.chipText.copy(alpha = 0.4f)
                selected && accentSelected -> palette.onActive
                selected -> palette.textPrimary
                else -> Color.White
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = fontSize,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (centerText) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** [2027-01-01] 侧边面板不可点击数值/标签胶囊，与按钮保持同一套清晰边界。 */
@Composable
internal fun PanelValueCapsule(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    bold: Boolean = false,
) {
    val palette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.Clear,
    )
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .liquidGlassSurface(
                shape = RoundedCornerShape(50),
                palette = palette,
                borderWidth = 1.dp,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontSize = fontSize,
            maxLines = 1,
        )
    }
}

/**
 * [2027-01-01 优化 14] 全站通用清晰边界胶囊按钮（设置页/弹窗/列表页），
 * 44dp 最小触控热区 + 1dp 轮廓或激活渐变，替代无边界感的裸 TextButton/OutlinedButton。
 */
@Composable
internal fun CapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    fontSize: TextUnit = 14.sp,
    minHeight: Dp = 44.dp,
) {
    val palette = rememberLiquidGlassPalette()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .liquidGlassPressScale(interaction)
            .then(
                if (accent) {
                    Modifier.liquidGlassActivePill(shape = shape, palette = palette, borderWidth = 1.dp)
                } else {
                    Modifier.liquidGlassSurface(shape = shape, palette = palette, borderWidth = 1.dp)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> palette.chipText.copy(alpha = 0.4f)
                accent -> palette.onActive
                else -> palette.chipText
            },
            fontWeight = FontWeight.Medium,
            fontSize = fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * [2026-12-29] 播放器操作按钮 Chip 的液态玻璃版本；保留既有调用签名。
 * 触控热区保证 ≥44dp；普通选中使用中性单色，`accentSelected` 时才使用着色主操作胶囊。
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
    accentSelected: Boolean = false,
) {
    val palette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.Clear,
    )
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .liquidGlassPressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(minHeight)
                .then(
                    when {
                        selected && accentSelected -> Modifier.liquidGlassActivePill(
                            shape = shape,
                            palette = palette,
                        )
                        selected -> Modifier.liquidGlassSelectedNeutral(
                            shape = shape,
                            palette = palette,
                        )
                        else -> Modifier.liquidGlassSurface(
                            shape = shape,
                            palette = palette,
                            borderWidth = 1.dp,
                        )
                    },
                )
                .padding(horizontal = 12.dp),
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
                    selected && accentSelected -> palette.onActive
                    selected -> palette.textPrimary
                    else -> palette.chipText
                },
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = PanelToolbarChipFontSize,
                maxLines = 1,
            )
        }
    }
}
