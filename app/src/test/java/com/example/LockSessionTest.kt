package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class LockSessionTest {
    private fun guard(seconds: Int): AppLock {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("app_lock", Context.MODE_PRIVATE).edit().clear()
            .putString("method", "PIN").putInt("seconds", seconds).commit()
        return AppLock(context)
    }

    @Test fun immediateExitRejectsOldUnlockResults() {
        val gate = guard(0)
        gate.enter()
        assertTrue(gate.locked)
        val session = gate.session
        gate.unlock(session)
        assertFalse(gate.locked)
        gate.leave(false)
        assertTrue(gate.locked)
        gate.enter()
        gate.unlock(session)
        assertTrue(gate.locked)
    }

    @Test fun returningEarlyCancelsDeadlineAndNextExitRestartsIt() {
        val gate = guard(30)
        gate.enter()
        gate.unlock(gate.session)
        gate.leave(false)
        val clock = shadowOf(Looper.getMainLooper())
        clock.idleFor(Duration.ofSeconds(20))
        gate.enter()
        clock.idleFor(Duration.ofSeconds(20))
        assertFalse(gate.locked)
        gate.leave(false)
        clock.idleFor(Duration.ofSeconds(30))
        assertTrue(gate.locked)
    }

    @Test fun aNewProcessLocksEvenDuringGracePeriod() {
        val gate = guard(300)
        gate.enter()
        gate.unlock(gate.session)
        gate.leave(false)
        assertFalse(gate.locked)
        assertTrue(AppLock(ApplicationProvider.getApplicationContext()).locked)
    }
}
