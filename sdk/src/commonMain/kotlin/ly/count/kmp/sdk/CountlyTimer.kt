// A repeating timer for the modules' periodic work, such as the behavior settings refresh, and the fixed-delay
// loop it shares with the SDK instance's global timer. Each tick runs on the instance's scope, a fixed delay after
// the previous one ended.
package ly.count.kmp.sdk

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/** Runs a task repeatedly on [scope] until stopped. Not thread safe: its owner starts and stops it under a lock. */
internal class CountlyTimer(private val scope: CoroutineScope) {
    /** The running timer, null while stopped. */
    internal var job: Job? = null
        private set

    /** The period the running timer was started with, in milliseconds, 0 while stopped. */
    internal var periodMs: Long = 0
        private set

    /**
     * Stops the timer. A tick that is running is not waited for: the callers are module halts and timer restarts,
     * which must not block on a tick. Once it ends, no further tick runs.
     */
    fun stopTimer(L: ModuleLog) {
        val running = job
        if (running == null) {
            L.d("[CountlyTimer] stopTimer, Timer already stopped")
            return
        }

        L.i("[CountlyTimer] stopTimer, Stopping timer")
        running.cancel()
        periodMs = 0
        job = null
    }

    /** Starts the timer: the first tick runs at once, the next ones [timerDelay] seconds apart. */
    fun startTimer(timerDelay: Long, L: ModuleLog, runnable: () -> Unit) {
        startTimer(timerDelay, 0, L, runnable)
    }

    /**
     * Starts the timer, stopping it first if it runs. The first tick runs after [initialDelayMs] milliseconds, each
     * next one [timerDelay] seconds after the previous one ended; a period under one second is raised to one second.
     * A tick that throws is logged and the timer goes on.
     */
    fun startTimer(timerDelay: Long, initialDelayMs: Long, L: ModuleLog, runnable: () -> Unit) {
        var timerDelayInternal = timerDelay * 1000
        if (timerDelayInternal < UtilsTime.ONE_SECOND_IN_MS) {
            timerDelayInternal = UtilsTime.ONE_SECOND_IN_MS
        }
        if (TIMER_DELAY_MS > 0) {
            timerDelayInternal = TIMER_DELAY_MS
        }

        L.i("[CountlyTimer] startTimer, Starting timer timerDelay: [$timerDelayInternal ms], initialDelay: [$initialDelayMs ms]")

        if (job != null) {
            L.d("[CountlyTimer] startTimer, timer was running, stopping it")
            stopTimer(L)
        }

        periodMs = timerDelayInternal
        job = scope.launchFixedDelay(initialDelayMs, timerDelayInternal, L, "[CountlyTimer] a tick failed, the timer goes on", runnable)
    }

    companion object {
        /** When above 0, the period of every timer in milliseconds, whatever it is started with. For tests. */
        @Volatile
        internal var TIMER_DELAY_MS: Long = 0
    }
}

/**
 * Launches [tick] on this scope after [initialDelayMs] milliseconds, then again [periodMs] milliseconds after each
 * tick ended, until the returned job is cancelled. A tick that throws is logged as [failureMessage] with the error,
 * and the next tick still runs.
 */
internal fun CoroutineScope.launchFixedDelay(initialDelayMs: Long, periodMs: Long, L: ModuleLog, failureMessage: String, tick: () -> Unit): Job =
    launch {
        delay(initialDelayMs)
        while (true) {
            try {
                tick()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                L.e("$failureMessage, [$t]")
            }
            delay(periodMs)
        }
    }
