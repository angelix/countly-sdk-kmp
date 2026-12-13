// Tests for the time an SDK instance reports: the process's clock moved back by the instance's timestamp offset,
// for timestamps, instants and plain clock readings, and how two instances with different offsets share the clock.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReportedTimeTests {
    private val hourMs = 3_600_000L

    // 2023-11-14 22:13:20 UTC, a Tuesday
    private val clock = TestClock(1_700_000_000_000L)

    @BeforeTest
    fun installClock() {
        clock.install()
    }

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    @Test
    fun noOffset_readsTheClock() {
        val time = ReportedTime()

        assertEquals(0L, time.offsetMs)
        assertEquals(clock.nowMs, time.currentTimestampMs())
        assertEquals(clock.nowMs, time.clockMs())
        assertEquals(clock.nowMs, time.shifted(clock.nowMs))
    }

    @Test
    fun offset_movesTimestampsBack() {
        val time = ReportedTime()
        time.offsetMs = hourMs

        assertEquals(clock.nowMs - hourMs, time.clockMs())
        assertEquals(clock.nowMs - hourMs, time.currentTimestampMs())
        assertEquals(1_699_990_000_000L, time.shifted(1_699_993_600_000L))
    }

    /** The hour and the day of week are those of the moved time: 26 hours back is the day before, two hours earlier. */
    @Test
    fun offset_movesTheHourAndTheDayOfWeek() {
        val unmoved = ReportedTime().getCurrentInstant()
        val time = ReportedTime()
        time.offsetMs = 26 * hourMs

        val instant = time.getCurrentInstant()

        assertEquals(unmoved.timestampMs + 1 - 26 * hourMs, instant.timestampMs)
        assertEquals((unmoved.hour + 22) % 24, instant.hour)
        val daysBack = if (unmoved.hour >= 2) 1 else 2
        assertEquals((unmoved.dow + 7 - daysBack) % 7, instant.dow)
    }

    @Test
    fun offsetBeyondTheClock_readsZero() {
        val time = ReportedTime()
        time.offsetMs = clock.nowMs + hourMs

        assertEquals(0L, time.clockMs())
        assertEquals(0L, time.currentTimestampMs())
        assertEquals(0L, time.getCurrentInstant().timestampMs)
        assertEquals(0L, time.shifted(5L))
    }

    /** A plain reading draws no timestamp, so it does not move the timestamps ahead of the clock. */
    @Test
    fun clockMs_drawsNoTimestamp() {
        val time = ReportedTime()

        repeat(50) { time.clockMs() }

        assertEquals(clock.nowMs, time.currentTimestampMs())
    }

    /** Two instances draw from one sequence of the process, so each one's timestamps rise, an offset apart. */
    @Test
    fun twoInstances_keepTheirOwnOffsets() {
        val unmoved = ReportedTime()
        val moved = ReportedTime()
        moved.offsetMs = hourMs

        val drawnUnmoved = mutableListOf<Long>()
        val drawnMoved = mutableListOf<Long>()
        repeat(4) {
            drawnUnmoved += unmoved.currentTimestampMs()
            drawnMoved += moved.currentTimestampMs()
        }

        assertEquals(drawnUnmoved.sorted().distinct(), drawnUnmoved)
        assertEquals(drawnMoved.sorted().distinct(), drawnMoved)
        assertTrue(drawnUnmoved.all { it >= clock.nowMs }, drawnUnmoved.toString())
        assertTrue(drawnMoved.all { it in (clock.nowMs - hourMs) until clock.nowMs }, drawnMoved.toString())
    }
}
