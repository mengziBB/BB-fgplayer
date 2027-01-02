package com.bbfg.player.player

import com.bbfg.player.data.SubtitleTrack

data class PlayerRequest(
    val title: String,
    val url: String,
    val headers: Map<String, String>,
    val subtitles: List<SubtitleTrack>,
    val sourceKey: String = "",
    val startPosition: Double = 0.0,
    val playlistId: String? = null,
    val fromAllVideos: Boolean = false,
    // [2027-01-02] 来自 MediaStore 的可选预读几何，仅用于 switch-perf 日志；0 表示未知
    val knownVideoWidth: Int = 0,
    val knownVideoHeight: Int = 0,
    val knownVideoRotation: Int = 0,
)
