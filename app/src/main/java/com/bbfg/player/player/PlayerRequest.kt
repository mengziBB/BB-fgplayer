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
)
