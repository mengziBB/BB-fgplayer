package com.bbfg.player.util

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * [2027-01-02] 提取纯函数便于 JVM 单测：将视频宽高按 rotation 归一化为捕获尺寸。
 * 保持与 MpvController 原有逻辑一致：90/270 交换宽高，长边限制 1920，偶数对齐，最小 2。
 */
internal fun computeCaptureSize(videoW: Int, videoH: Int, rotation: Int): Pair<Int, Int> {
    val swapped = ((rotation % 180) + 180) % 180 != 0
    val w = if (swapped) videoH else videoW
    val h = if (swapped) videoW else videoH
    return normalizeCaptureSize(w, h)
}

internal fun normalizeCaptureSize(srcW: Int, srcH: Int): Pair<Int, Int> {
    var w = max(srcW, 2)
    var h = max(srcH, 2)
    // [2027-01-01 旋转修复] 捕获尺寸只由视频自身比例和固定 1920 上限决定，不随屏幕/布局旋转变化，
    // 避免手机横竖屏切换时 captureSize 改变触发 FXFG 重建黑屏。
    val longCap = 1920
    val longEdge = max(w, h)
    if (longEdge > longCap) {
        val scale = longCap.toFloat() / longEdge
        w = (w * scale).roundToInt().coerceAtLeast(2)
        h = (h * scale).roundToInt().coerceAtLeast(2)
    }
    if (w % 2 != 0) w--
    if (h % 2 != 0) h--
    return max(w, 2) to max(h, 2)
}
