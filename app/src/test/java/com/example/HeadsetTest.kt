package com.example

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import com.example.media.HeadsetButtons
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class HeadsetTest {
    private var playing = true
    private var calls = 0
    private val buttons = HeadsetButtons({ playing }, { playing = true; calls++ }, { playing = false; calls++ })

    private fun key(code: Int, action: Int = KeyEvent.ACTION_DOWN, repeats: Int = 0) =
        buttons.onMediaButtonEvent(Intent(Intent.ACTION_MEDIA_BUTTON)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(0, 0, action, code, repeats)))

    @Test fun oneTogglePerPress() {
        for (code in listOf(KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
            assertTrue(key(code))
            key(code, repeats = 1)
            key(code, KeyEvent.ACTION_UP)
            assertFalse(playing)
            key(code)
            assertTrue(playing)
        }
        assertEquals(4, calls)
    }

    @Test fun separateCommandsAndReleasedSession() {
        repeat(2) { key(KeyEvent.KEYCODE_MEDIA_PAUSE) }
        assertFalse(playing)
        repeat(2) { key(KeyEvent.KEYCODE_MEDIA_PLAY) }
        assertTrue(playing)
        buttons.enabled = false
        buttons.onPause()
        assertFalse(key(KeyEvent.KEYCODE_HEADSETHOOK))
        assertTrue(playing)
    }

    @Test fun leaveVolumeToAndroid() {
        assertFalse(key(KeyEvent.KEYCODE_VOLUME_UP))
        assertFalse(key(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(0, calls)
    }
}
