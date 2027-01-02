package com.example

import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.data.repo.checkedDownload
import com.example.data.repo.isManagedDownload
import com.example.ui.screens.addDot
import com.example.ui.screens.unlockPhase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrivacyTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun unlockStagesStayWithinTheirIntervals() {
        assertEquals(0f, unlockPhase(0f, 0.32f, 0.96f), 0f)
        assertEquals(0.5f, unlockPhase(0.64f, 0.32f, 0.96f), 0.001f)
        assertEquals(1f, unlockPhase(1f, 0.32f, 0.96f), 0f)
    }

    @Test fun credentialsHaveSeparateRules() {
        assertTrue(LockMethod.PIN.accepts("0007"))
        assertFalse(LockMethod.PIN.accepts("078"))
        assertFalse(LockMethod.PIN.accepts("123a"))
        assertFalse(LockMethod.PIN.accepts("1234567890123"))
        assertTrue(LockMethod.PATTERN.accepts("0147"))
        assertFalse(LockMethod.PATTERN.accepts("0117"))
        assertFalse(LockMethod.PATTERN.accepts("1239"))
        assertFalse(LockMethod.PATTERN.accepts("012"))
    }

    @Test fun patternsIncludeSkippedDotsOnce() {
        assertEquals("012", addDot("0", 2))
        assertEquals("048", addDot("0", 8))
        assertEquals("408", addDot("40", 8))
        assertEquals("014", addDot("014", 1))
        assertEquals("147", addDot("1", 7))
    }

    @Test fun retryCooldownAfterFiveFailures() {
        assertEquals(0L, retryDelay(4))
        assertEquals(30000L, retryDelay(5))
        assertEquals(60000L, retryDelay(6))
        assertEquals(960000L, retryDelay(100))
    }

    @Test fun lockBoundary() {
        assertTrue(lockExpired(100L, 100L, 0))
        assertFalse(lockExpired(100L, 15099L, 15))
        assertTrue(lockExpired(100L, 15100L, 15))
        assertTrue(lockExpired(100L, 10L, 15))
    }

    @Test fun importedMediaAndStreamsAreNeverDeletionCandidates() {
        val gallery = VideoItem(title = "Clip", uriString = "content://media/video/4")
        assertFalse(gallery.isManagedDownload())
        assertFalse(gallery.copy(sourceType = VideoSourceType.REMOTE_STREAM.name).isManagedDownload())
        assertTrue(gallery.copy(sourceType = VideoSourceType.DOWNLOADED.name).isManagedDownload())
        assertFalse(gallery.copy(sourceType = VideoSourceType.DOWNLOADED.name, uriString = "https://example.com").isManagedDownload())
    }

    @Test fun onlyUnchangedDownloadsWithinTheDesignatedRootAreEligible() {
        val downloads = temp.newFolder("downloads")
        val clip = downloads.resolve("clip.mp4").apply { writeText("sample") }
        val unrelated = temp.newFile("gallery.mp4")
        val roots = listOf(downloads)
        assertEquals(clip, checkedDownload(clip, roots, 6))
        assertTrue(runCatching { checkedDownload(clip, roots, 2) }.isFailure)
        assertTrue(runCatching { checkedDownload(unrelated, roots, 0) }.isFailure)
        assertTrue(runCatching { checkedDownload(downloads.resolve("../gallery.mp4"), roots, 0) }.isFailure)
        assertTrue(unrelated.exists())
    }
}
