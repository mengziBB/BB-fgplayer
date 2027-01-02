package com.bbfg.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistDedupeTest {
    @Test
    fun dedupePlaylistItemsKeepsFirstOccurrenceAndDropsBlankUrls() {
        val items = listOf(
            PlaylistItem(title = "A", url = "content://a"),
            PlaylistItem(title = "A duplicate", url = "content://a"),
            PlaylistItem(title = "Blank", url = ""),
            PlaylistItem(title = "B", url = "content://b"),
        )
        val deduped = dedupePlaylistItems(items)
        assertEquals(listOf("A", "B"), deduped.map { it.title })
        assertEquals(listOf("content://a", "content://b"), deduped.map { it.url })
    }

    @Test
    fun dedupePlaylistItemsHandlesSingleAndEmpty() {
        assertEquals(emptyList<PlaylistItem>(), dedupePlaylistItems(emptyList()))
        assertEquals(
            listOf("only"),
            dedupePlaylistItems(listOf(PlaylistItem(title = "only", url = "u"))).map { it.title },
        )
        assertEquals(
            emptyList<PlaylistItem>(),
            dedupePlaylistItems(listOf(PlaylistItem(title = "blank", url = " "))),
        )
    }
}
