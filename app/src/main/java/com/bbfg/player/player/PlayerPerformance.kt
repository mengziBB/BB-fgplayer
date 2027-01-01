package com.bbfg.player.player

/**
 * [2027-01-01 优化 03] 高频性能统计数据独立于 PlayerState：
 * 仅帧率胶囊与「更多 -> 播放信息」面板订阅，避免 statsTick 每秒导致整个播放页重组。
 */
data class PlayerPerformance(
    val estimatedFps: Double = 0.0,
    val displayFps: Double = 0.0,
    val estimatedDisplayFps: Double = 0.0,
    val droppedFrames: Long = 0L,
    val voDropFrames: Long = 0L,
    val mistimedFrames: Long = 0L,
    val lsfgInputFps: Double = 0.0,
    val lsfgGeneratedFps: Double = 0.0,
    val lsfgOutputFps: Double = 0.0,
    val lsfgLatencyMs: Double = 0.0,
    val lsfgFlowMs: Double = 0.0,
    val lsfgFusionMs: Double = 0.0,
)
