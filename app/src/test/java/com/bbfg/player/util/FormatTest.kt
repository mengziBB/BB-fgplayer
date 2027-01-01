package com.bbfg.player.util

import com.bbfg.player.data.MediaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [2027-01-01 优化 15] Format 工具纯逻辑单元测试（覆盖 Rust 不可用时的 Kotlin 回退路径）。 */
class FormatTest {
    @Test
    fun formatTimeHandlesCommonAndEdgeValues() {
        assertEquals("00:00", formatTime(0.0))
        assertEquals("00:00", formatTime(-1.0))
        assertEquals("00:00", formatTime(Double.NaN))
        assertEquals("00:59", formatTime(59.999))
        assertEquals("01:00", formatTime(60.0))
        assertEquals("59:59", formatTime(3599.9))
        assertEquals("1:00:00", formatTime(3600.0))
        assertEquals("1:02:03", formatTime(3723.5))
    }

    @Test
    fun naturalComparatorOrdersNumbersAndChinese() {
        assertTrue(NaturalNameComparator.compare("ep2", "ep10") < 0)
        assertEquals(0, NaturalNameComparator.compare("ep02", "ep2"))
        assertTrue(NaturalNameComparator.compare("第2集", "第10集") < 0)
        assertTrue(NaturalNameComparator.compare("a", "ab") < 0)
    }

    @Test
    fun pathNormalizationAndParent() {
        assertEquals("", normalizePath(""))
        assertEquals("/", normalizePath("///"))
        assertEquals("/a/b", normalizePath("/a//b/"))
        assertEquals("a/b/c", normalizePath("""a\b\c"""))
        assertEquals("/storage/emulated/0/Movies", parentPath("/storage/emulated/0/Movies/a.mp4"))
        assertEquals("", parentPath("/a"))
        assertEquals("a", parentPath("a/b"))
    }

    @Test
    fun subtitleMatchingFindsSameBasenameAndLanguageSuffix() {
        val video = MediaEntry(name = "Movie.mkv", url = "content://x/Movie.mkv", isDirectory = false)
        val entries = listOf(
            video,
            MediaEntry(name = "Movie.ass", url = "content://x/Movie.ass", isDirectory = false),
            MediaEntry(name = "Movie.zh.srt", url = "content://x/Movie.zh.srt", isDirectory = false),
            MediaEntry(name = "Other.ass", url = "content://x/Other.ass", isDirectory = false),
        )
        val subs = findSubtitlesFor(video, entries)
        assertEquals(2, subs.size)
        assertTrue(subs.any { it.title.contains("Movie.ass") })
        assertTrue(subs.any { it.title.contains("zh") })
    }

    @Test
    fun sizeFormattingAndMediaExtensions() {
        assertEquals("", formatSize(0))
        assertEquals("1.0 KB", formatSize(1024))
        assertTrue(isVideoFile("clip.MP4"))
        assertTrue(isAudioFile("song.flac"))
        assertTrue(isPlayableMedia("episode.mkv"))
        assertFalse(isPlayableMedia("cover.jpg"))
    }
}
