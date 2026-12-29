package com.bbfg.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

/**
 * [2026-12-29] 轻量窗口尺寸断点，平板与手机共用同一套布局，仅按需微调间距/列数/面板宽度。
 * - isCompactWidth: 手机竖屏（宽度 < 600dp）
 * - isShortHeight: 手机横屏等低高度场景（高度 < 480dp）
 */
data class WindowLayout(
    val isCompactWidth: Boolean,
    val isShortHeight: Boolean,
)

@Composable
fun rememberWindowLayout(): WindowLayout {
    val configuration = LocalConfiguration.current
    val widthDp = configuration.screenWidthDp
    val heightDp = configuration.screenHeightDp
    return remember(widthDp, heightDp) {
        WindowLayout(
            isCompactWidth = widthDp < 600,
            isShortHeight = heightDp < 480,
        )
    }
}
