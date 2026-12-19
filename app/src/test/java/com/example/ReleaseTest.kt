package com.example

import com.example.ui.screens.newer
import com.example.ytdlp.ResolvedFormat
import com.example.ytdlp.ResolvedMediaInfo
import com.example.ytdlp.preferred
import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    @Test fun updateVersionsUseNumericComponents() {
        assertTrue(newer("v1.10.0", "1.9.9"))
        assertTrue(newer("v2.0.0", "1.99.99"))
        assertFalse(newer("v1.1.0", "1.1.0"))
        assertFalse(newer("v1.0.2", "1.1.0"))
    }

    @Test fun preferredFormatUsesAvailableHeights() {
        val formats = listOf(1080, 720, 360).map {
            ResolvedFormat(it.toString(), it.toString(), "mp4", 1920, it, null, 0L)
        }
        val video = ResolvedMediaInfo("", "", "", null, 0, null, 0, 0, formats)
        assertEquals(1080, video.preferred(0)?.height)
        assertEquals(720, video.preferred(900)?.height)
        assertEquals(360, video.preferred(240)?.height)
        assertNull(video.copy(formats = emptyList()).preferred(720))
    }
}
