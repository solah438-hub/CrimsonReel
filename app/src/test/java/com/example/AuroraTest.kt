package com.example

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.ui.theme.AuroraBackdrop
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class AuroraTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchScenesAndStopMotion() {
        val coast = mutableStateOf(false)
        val animate = mutableStateOf(true)
        compose.setContent { AuroraBackdrop(coast.value, animate.value) }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { coast.value = true }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { animate.value = false }
        compose.waitForIdle()
    }
}
