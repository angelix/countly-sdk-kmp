// A clock for tests that stands still until the test moves it. It stands in for both the wall clock
// and the monotonic clock of UtilsTime: advancing it moves both, while setting the wall time moves
// only the wall clock, as a change of the device clock would.
package ly.count.kmp.sdk

import kotlin.time.Clock
import kotlin.time.Instant

class TestClock(var nowMs: Long) : Clock, MonotonicClock {
    /** Time since the simulated device started. It starts at an hour, as on a device in use. */
    private var elapsedMs = 3_600_000L

    override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)

    override fun elapsedNanos(): Long = elapsedMs * 1_000_000L

    fun advanceBy(ms: Long) {
        nowMs += ms
        elapsedMs += ms
    }

    /** Makes this clock the source of every time UtilsTime reads. */
    fun install() {
        UtilsTime.clock = this
        UtilsTime.monotonicClock = this
    }
}

/** Gives UtilsTime back the system clock and the device's monotonic clock. */
fun restoreSystemTime() {
    UtilsTime.clock = Clock.System
    UtilsTime.monotonicClock = MonotonicClock { elapsedRealtimeNanos() }
}
