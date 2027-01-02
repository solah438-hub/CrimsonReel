package com.example

import com.example.ui.screens.awaitPauseTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PauseTimeoutTest {
    @Test fun waitsForConfiguredDelayAndFullResponseWindow() = runTest {
        var remaining = 0
        var expired = false
        launch { awaitPauseTimeout(2, { remaining = it }) { expired = true } }
        advanceTimeBy(120000)
        assertEquals(0, remaining)
        runCurrent()
        assertEquals(30, remaining)
        advanceTimeBy(30000)
        assertEquals(1, remaining)
        assertFalse(expired)
        runCurrent()
        assertTrue(expired)
    }

    @Test fun resumedOrDisabledCannotExpire() = runTest {
        val job = launch { awaitPauseTimeout(1, {}) { fail() } }
        advanceTimeBy(61000)
        job.cancel()
        awaitPauseTimeout(0, { fail() }) { fail() }
        advanceUntilIdle()
    }
}
