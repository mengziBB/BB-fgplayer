package com.bbfg.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsStoreHistoryTest {
    @Test
    fun zeroPositionDoesNotOverwriteExistingProgressUnlessAllowed() {
        assertEquals(120.0, resolveHistoryPosition(120.0, 0.0, allowZero = false), 0.0)
        assertEquals(0.0, resolveHistoryPosition(120.0, 0.0, allowZero = true), 0.0)
    }

    @Test
    fun positivePositionAlwaysUpdatesProgress() {
        assertEquals(180.0, resolveHistoryPosition(120.0, 180.0, allowZero = false), 0.0)
        assertEquals(180.0, resolveHistoryPosition(0.0, 180.0, allowZero = false), 0.0)
    }
}
