package com.bbfg.player.data

import java.util.UUID

data class WebDavConnection(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val baseUrl: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val anonymous: Boolean = false,
) {
    val hasCredentials: Boolean get() = !anonymous && username.isNotBlank()
}

data class CustomMacro(
    val id: Int = 0,
    val label: String = "",
    val command: String = "",
    val isToggle: Boolean = false,
    val toggleProperty: String? = null,
    val sortOrder: Int = 0,
)

data class LocalRoot(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val treeUri: String = "",
)

// [PATCH-11] 媒体库整机视频中已排除的文件夹目录
data class ExcludedVideoFolder(
    val id: String,
    val name: String,
)

data class MediaEntry(
    val name: String,
    val url: String,
    val isDirectory: Boolean,
    val size: Long = 0L,
    val lastModified: String = "",
    val durationMs: Long = 0L,
    val localPath: String = "",
    // [2027-01-02] MediaStore 预读的编码宽高/旋转（仅用于切集诊断日志，0 表示未知）
    val width: Int = 0,
    val height: Int = 0,
    val rotation: Int = 0,
)

// [PLAYLIST] 播放模式：单个循环 / 随机播放 / 顺序播放 / 列表循环
enum class PlaybackMode(val label: String) {
    SINGLE_LOOP("单个循环"),
    SHUFFLE("随机播放"),
    SEQUENTIAL("顺序播放"),
    LIST_LOOP("列表循环"),
    ;

    fun next(): PlaybackMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class PlaylistItem(
    val title: String,
    val url: String,
    val sourceKey: String = "",
    val size: Long = 0L,
    val lastModified: String = "",
    val durationMs: Long = 0L,
)

data class Playlist(
    val id: String,
    val name: String,
    val items: List<PlaylistItem> = emptyList(),
    val updatedAt: Long = 0L,
)

data class ChapterItem(
    val index: Int,
    val title: String,
    val timeSec: Double,
)

data class SubtitleTrack(
    val id: String,
    val title: String,
    val lang: String = "",
    val external: Boolean = true,
    val url: String = "",
)

data class AudioTrack(
    val id: String,
    val title: String,
    val lang: String = "",
)

data class TrackMemory(
    val sid: String? = null,
    val aid: String? = null,
)

data class FrameGenConfig(
    val enabled: Boolean = true,
    val multiplier: Int = 2,
    val fillDisplay: Boolean = false,
    val halfFlow: Boolean = false,
    val performanceMode: Boolean = false,
    val wideMotion: Boolean = true,
    val gpuTiming: Boolean = false,
    val bypass: Boolean = false,
    val thermalThrottleEnabled: Boolean = true,
)

data class HistoryEntry(
    val title: String,
    val url: String,
    val sourceKey: String = "",
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val updatedAt: Long = 0L,
)
