package com.example

import com.example.data.db.VideoItem
import com.example.data.prefs.savedSwipeSeek
import com.example.ui.components.watchLabel
import com.example.ui.screens.newer
import com.example.ui.screens.releaseNotes
import com.example.ytdlp.ResolvedFormat
import com.example.ytdlp.ResolvedMediaInfo
import com.example.ytdlp.preferred
import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    @Test fun swipeSeekRespectsExplicitOffAndMigratesExistingPreference() {
        assertFalse(savedSwipeSeek(null, null))
        assertFalse(savedSwipeSeek(null, false))
        assertTrue(savedSwipeSeek(null, true))
        assertFalse(savedSwipeSeek(false, true))
        assertTrue(savedSwipeSeek(true, false))
    }

    @Test fun watchDetailsReflectPlaybackState() {
        val video = VideoItem(title = "Test", uriString = "file:///test.mp4",
            durationMs = 7200000L, fileSizeBytes = 1048576L)
        assertEquals("1.0 MB", video.watchLabel())
        assertEquals("00:02", video.copy(lastPositionMs = 2000).watchLabel())
        val halfway = video.copy(lastPositionMs = 3600000)
        assertEquals("1:00:00", halfway.watchLabel())
        assertEquals(0.5f, halfway.progressFraction, 0.0001f)
        assertEquals("Done", halfway.copy(isCompleted = true).watchLabel())
    }

    @Test fun changelogKeepsChangesAndOmitsReleasePackaging() {
        val body = """
            ## CrimsonReel 1.2.4
            - **Resume** playback
            * Animated download

            Install over the previous signed version to retain your library and settings.
            SHA-256: abc
        """.trimIndent()
        assertEquals(listOf("Resume playback", "Animated download"), releaseNotes(body))
        assertTrue(releaseNotes("").isEmpty())
        assertEquals(40, releaseNotes("- item\n".repeat(100)).size)
    }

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
