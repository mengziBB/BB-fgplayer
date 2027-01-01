package com.bbfg.player.player

import com.bbfg.player.data.AudioTrack
import com.bbfg.player.data.ChapterItem
import com.bbfg.player.data.SubtitleTrack

data class PlayerState(
    val ready: Boolean = false,
    val playing: Boolean = false,
    val paused: Boolean = false,
    val duration: Double = 0.0,
    val speed: Double = 1.0,
    val volume: Double = 100.0,
    val title: String = "",
    val eof: Boolean = false,
    val containerFps: Double = 0.0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoRotation: Int = 0,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val audios: List<AudioTrack> = emptyList(),
    val activeSubId: String = "",
    val activeAudioId: String = "",
    val subDelay: Double = 0.0,
    val subFontSize: Double = 55.0,
    val shaders: String = "",
    val error: String? = null,
    val lsfgActive: Boolean = false,
    val lsfgStarting: Boolean = false,
    val lsfgAutoPassthrough: Boolean = false,
    val lsfgMultiplier: Int = 0,
    val lsfgError: String? = null,
    val lsfgThermalThrottled: Boolean = false,
    // [T05] 章节 / AB 循环 / 字幕位置与编码 / 次字幕 / 画面比例
    val chapters: List<ChapterItem> = emptyList(),
    val currentChapter: Int = -1,
    val abLoopA: Double? = null,
    val abLoopB: Double? = null,
    val subPos: Int = 100,
    val secondarySubId: String = "no",
    val subCodepage: String = "auto",
    val aspectMode: String = "fit",
    // [2026-12-29 起播闪烁第二次修复] 首帧几何门控：默认 true 避免异常状态下永久黑幕；每次 load() 置为 false
    val firstFrameReady: Boolean = true,
)
