package com.bbfg.player.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.bbfg.player.data.SubtitleTrack
import com.bbfg.player.player.PlayerRequest

/**
 * Saves the minimal playback request across process death. Headers are rebuilt
 * from the source key on restore; subtitle metadata is saved inline.
 */
val PlayerRequestSaver: Saver<PlayerRequest?, Any> = listSaver(
    save = { req ->
        if (req == null) {
            emptyList<Any>()
        } else {
            val out = mutableListOf<Any>(
                req.title,
                req.url,
                req.sourceKey,
                req.startPosition.toString(),
                req.subtitles.size.toString(),
            )
            req.subtitles.forEach { sub ->
                out += sub.id
                out += sub.title
                out += sub.lang
                out += sub.external.toString()
                out += sub.url
            }
            // [PLAYLIST] 尾部追加 playlistId / fromAllVideos，旧记录无此两项时按默认值恢复
            out += req.playlistId ?: ""
            out += req.fromAllVideos.toString()
            // [2027-01-02] 追加 MediaStore 预读几何，旧记录缺失时按 0 未知恢复
            out += req.knownVideoWidth.toString()
            out += req.knownVideoHeight.toString()
            out += req.knownVideoRotation.toString()
            out
        }
    },
    restore = { list ->
        if (list.size < 4) {
            null
        } else {
            val count = list.getOrNull(4)?.toString()?.toIntOrNull() ?: 0
            val subs = mutableListOf<SubtitleTrack>()
            var index = 5
            repeat(count) {
                if (index + 4 < list.size) {
                    subs += SubtitleTrack(
                        id = list[index].toString(),
                        title = list[index + 1].toString(),
                        lang = list[index + 2].toString(),
                        external = list[index + 3].toString().toBooleanStrictOrNull() ?: true,
                        url = list[index + 4].toString(),
                    )
                }
                index += 5
            }
            val playlistId = list.getOrNull(index)?.toString()?.takeIf { it.isNotEmpty() }
            val fromAllVideos = list.getOrNull(index + 1)?.toString()?.toBooleanStrictOrNull() ?: false
            PlayerRequest(
                title = list[0].toString(),
                url = list[1].toString(),
                headers = emptyMap(),
                subtitles = subs,
                sourceKey = list[2].toString(),
                startPosition = list[3].toString().toDoubleOrNull() ?: 0.0,
                playlistId = playlistId,
                fromAllVideos = fromAllVideos,
                knownVideoWidth = list.getOrNull(index + 2)?.toString()?.toIntOrNull() ?: 0,
                knownVideoHeight = list.getOrNull(index + 3)?.toString()?.toIntOrNull() ?: 0,
                knownVideoRotation = list.getOrNull(index + 4)?.toString()?.toIntOrNull() ?: 0,
            )
        }
    },
)
