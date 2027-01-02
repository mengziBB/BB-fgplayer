package com.bbfg.player.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaGeometryTest {
    @Test
    fun rotation90And270SwapWidthAndHeight() {
        assertEquals(1920 to 1080, computeCaptureSize(1920, 1080, 0))
        assertEquals(1080 to 1920, computeCaptureSize(1920, 1080, 90))
        assertEquals(1920 to 1080, computeCaptureSize(1920, 1080, 180))
        assertEquals(1080 to 1920, computeCaptureSize(1920, 1080, 270))
        assertEquals(1080 to 1920, computeCaptureSize(1920, 1080, -90))
    }

    @Test
    fun captureSizeCapsLongEdgeTo1920AndRoundsEven() {
        assertEquals(1920 to 1080, computeCaptureSize(3840, 2160, 0))
        assertEquals(1920 to 816, normalizeCaptureSize(3840, 1632))
        assertEquals(100 to 50, normalizeCaptureSize(101, 51))
        assertEquals(2 to 2, normalizeCaptureSize(1, 1))
    }
}
