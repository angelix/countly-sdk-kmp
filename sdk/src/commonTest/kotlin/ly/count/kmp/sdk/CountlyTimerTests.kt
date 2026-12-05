// Tests for the repeating timer behind the SDK's periodic work: the period it runs at, the test override of
// that period, restarting and stopping it, and that stopping never waits for a tick that is running.
// Ported from the Countly Android SDK's CountlyTimerTests onto the coroutine test scheduler.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountlyTimerTests {
    private val log = LogRecorder()
    private val L = ModuleLog().apply { SetListener(log) }
    private var timer: CountlyTimer? = null

    @BeforeTest
    fun setUp() {
        CountlyTimer.TIMER_DELAY_MS = 0
    }

    @AfterTest
    fun tearDown() {
        timer?.let {
            it.stopTimer(L)
            assertNull(it.job)
        }
        CountlyTimer.TIMER_DELAY_MS = 0
    }

    /** A timer whose ticks run in the test's background, so the test's end does not wait for them. */
    private fun TestScope.timer(): CountlyTimer = CountlyTimer(backgroundScope).also { timer = it }

    private fun startLine(delayMs: Long, initialDelayMs: Long = 0): String =
        "[CountlyTimer] startTimer, Starting timer timerDelay: [$delayMs ms], initialDelay: [$initialDelayMs ms]"

    /**
     * A tick that stops its own timer is not waited for: stopTimer returns while the tick still runs, and no tick
     * follows. The callers of stopTimer are module halts and timer restarts, which must not block on a tick.
     */
    @Test
    fun stopTimerDoesNotBlockOnARunningTick() = runTest {
        val timer = timer()
        var ticks = 0
        var stopReturnedInsideTheTick = false
        timer.startTimer(1, L) {
            ticks++
            timer.stopTimer(L)
            stopReturnedInsideTheTick = true
        }

        runCurrent()
        advanceTimeBy(5_000)

        assertTrue(stopReturnedInsideTheTick)
        assertEquals(1, ticks)
    }

    @Test
    fun validateInitialValues() = runTest {
        assertNull(timer().job)
        assertEquals(0, CountlyTimer.TIMER_DELAY_MS)
    }

    @Test
    fun startTimer_validDelay() = runTest {
        timer().startTimer(1, L) {}
        assertTrue(log.has(ModuleLog.LogLevel.Info, startLine(1000)))
    }

    @Test
    fun startTimer_invalidDelay() = runTest {
        timer().startTimer(-1, L) {}
        assertTrue(log.has(ModuleLog.LogLevel.Info, startLine(1000)))
    }

    @Test
    fun startTimer() = runTest {
        timer().startTimer(99, L) {}
        assertTrue(log.has(ModuleLog.LogLevel.Info, startLine(99000)))
    }

    @Test
    fun startTimer_withTimerDelayMS() = runTest {
        CountlyTimer.TIMER_DELAY_MS = 500
        timer().startTimer(1, L) {}
        assertTrue(log.has(ModuleLog.LogLevel.Info, startLine(500)))
    }

    /** Starting a running timer stops it first, so two timers never run at once, and does not reuse it. */
    @Test
    fun startTimer_reuseTimer() = runTest {
        val timer = timer()
        timer.stopTimer(L)
        assertNull(timer.job)

        timer.startTimer(1, L) {}
        val first = assertNotNull(timer.job)
        timer.startTimer(2, L) {}

        assertNotSame(first, timer.job)
        assertFalse(first.isActive)
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "[CountlyTimer] startTimer, timer was running, stopping it"))
    }

    @Test
    fun stopTimer() = runTest {
        val timer = timer()
        timer.startTimer(1, L) {}
        timer.stopTimer(L)
        assertTrue(log.has(ModuleLog.LogLevel.Info, "[CountlyTimer] stopTimer, Stopping timer"))
    }

    @Test
    fun stopTimer_nullTimer() = runTest {
        timer().stopTimer(L)
        assertFalse(log.has(ModuleLog.LogLevel.Info, "[CountlyTimer] stopTimer, Stopping timer"))
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "[CountlyTimer] stopTimer, Timer already stopped"))
    }

    /** The first tick comes after the initial delay, and each next one a full period after the previous one ended. */
    @Test
    fun ticksFollowTheInitialDelayAndThePeriod() = runTest {
        val timer = timer()
        val tickTimes = mutableListOf<Long>()
        timer.startTimer(2, 500, L) { tickTimes += testScheduler.currentTime }

        advanceTimeBy(4_501)

        assertTrue(log.has(ModuleLog.LogLevel.Info, startLine(2000, 500)))
        assertEquals(listOf(500L, 2500L, 4500L), tickTimes)
    }

    /** A tick that throws is logged, and the timer keeps running. */
    @Test
    fun failingTickIsLoggedAndTheTimerGoesOn() = runTest {
        val timer = timer()
        var ticks = 0
        timer.startTimer(1, L) {
            ticks++
            throw IllegalStateException("tick failure")
        }

        runCurrent()
        advanceTimeBy(1_001)

        assertEquals(2, ticks)
        assertEquals(2, log.messages(ModuleLog.LogLevel.Error).count { it.startsWith("[CountlyTimer] a tick failed, the timer goes on") })
    }
}
