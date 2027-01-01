package com.bbfg.player.share

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoShareTest {
    @Test
    fun sanitizeShareUrlStripsUserInfo() {
        assertEquals(
            "https://example.com/video.mp4?token=abc#t=10",
            VideoShare.sanitizeShareUrl("https://user:secret@example.com/video.mp4?token=abc#t=10"),
        )
    }

    @Test
    fun sanitizeShareUrlKeepsNormalLinksAndPorts() {
        assertEquals(
            "https://dav.example.com:8443/path/A.mp4?sig=x",
            VideoShare.sanitizeShareUrl("https://dav.example.com:8443/path/A.mp4?sig=x"),
        )
        assertEquals(
            "http://example.com/a",
            VideoShare.sanitizeShareUrl("http://example.com/a"),
        )
    }

    @Test
    fun sanitizeShareUrlStripsOnlyLeadingCredentialsFromAuthority() {
        assertEquals(
            "http://host/path@name.mp4",
            VideoShare.sanitizeShareUrl("http://user:pass@host/path@name.mp4"),
        )
    }
}
