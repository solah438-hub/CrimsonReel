package com.example

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.screens.PauseTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ResumePromptTest {
    @get:Rule val compose = createComposeRule()

    @Test fun resumeDismissesThePromptAndCancelsTheOldTimeout() {
        var resumes = 0
        compose.setContent {
            PauseTimeout(1, true, onResume = { resumes++ }, onClose = { error("Unexpected close") }) {
                error("Unexpected timeout")
            }
        }
        compose.mainClock.advanceTimeBy(61000)
        compose.onNodeWithText("Keep paused").assertExists()
        compose.onNodeWithText("Close video").assertExists()
        compose.onNodeWithText("Resume playback").performClick()
        compose.mainClock.advanceTimeBy(31000)
        compose.onNodeWithText("Still watching?").assertDoesNotExist()
        assertEquals(1, resumes)
    }
}
