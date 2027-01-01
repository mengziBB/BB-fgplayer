package com.bbfg.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvConfManagerTest {
    @Test
    fun validateReportsUnsafeAndMalformedLines() {
        assertTrue(MpvConfManager.validate("vo=gpu\nforce-window=no\nhwdec=mediacodec").isEmpty())
        val issues = MpvConfManager.validate("force-window=yes\nvo=libmpv\nbadline")
        assertEquals(3, issues.size)
        assertTrue(issues.any { it.contains("force-window") })
        assertTrue(issues.any { it.contains("vo=libmpv") })
        assertTrue(issues.any { it.contains("key=value") })
    }

    @Test
    fun userHeaderFieldsExtractCommaSeparatedHeadersFromText() {
        val conf = """
            #http-header-fields=User-Agent: Ignored
            http-header-fields="User-Agent: BB-fgplayer, X-Test: 1"
        """.trimIndent()
        val headers = MpvConfManager.userHeaderFields(conf)
        assertEquals("User-Agent: BB-fgplayer, X-Test: 1", headers)
    }
}
