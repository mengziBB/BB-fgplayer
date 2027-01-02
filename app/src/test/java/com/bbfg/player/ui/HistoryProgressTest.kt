package com.bbfg.player.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryProgressTest {
    @Test
    fun finishedDetectionCoversEofNearEndAndRatio() {
        assertTrue(isPlaybackFinished(10.0, 600.0, eof = true))
        assertTrue(isPlaybackFinished(596.0, 600.0, eof = false))
        assertTrue(isPlaybackFinished(570.0, 600.0, eof = false))
        assertFalse(isPlaybackFinished(120.0, 600.0, eof = false))
        assertFalse(isPlaybackFinished(0.0, 600.0, eof = false))
        assertFalse(isPlaybackFinished(0.0, 0.0, eof = false))
    }

    @Test
    fun historyPositionKeepsValidProgressAndClearsFinished() {
        assertEquals(120.0, historyPosition(120.0, 600.0, eof = false), 0.0)
        assertEquals(0.0, historyPosition(10.0, 600.0, eof = true), 0.0)
        assertEquals(0.0, historyPosition(598.0, 600.0, eof = false), 0.0)
        assertEquals(90.0, historyPosition(90.0, 0.0, eof = false), 0.0)
    }
}
