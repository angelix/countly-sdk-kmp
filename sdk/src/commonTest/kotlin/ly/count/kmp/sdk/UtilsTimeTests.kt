// Tests for UtilsTime: instants with the local hour and day of week, unique millisecond timestamps,
// monotonic time for durations, and the time zone offset, all read through the replaceable clock.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class UtilsTimeTests {
    @AfterTest
    fun tearDown() = restoreSystemTime()

    @Test
    fun invalidGet() {
        assertFailsWith<IllegalArgumentException> { UtilsTime.Instant.get(-1L) }
    }

    /**
     * The day of week and the hour are those of the given time zone, Sunday being 0. The zone is
     * pinned, so the expectations hold on any machine.
     */
    @Test
    fun testInstant() {
        val timestamp = 1_579_463_653_876L // 2020-01-19 19:54:13.876 UTC, a Sunday

        val utc = UtilsTime.Instant.get(timestamp, "UTC")
        assertEquals(timestamp, utc.timestampMs)
        assertEquals(0, utc.dow)
        assertEquals(19, utc.hour)

        // nine hours ahead it is already Monday morning
        val tokyo = UtilsTime.Instant.get(timestamp, "Asia/Tokyo")
        assertEquals(timestamp, tokyo.timestampMs)
        assertEquals(1, tokyo.dow)
        assertEquals(4, tokyo.hour)
    }

    @Test
    fun instantOfSaturday() {
        val saturday = UtilsTime.Instant.get(1_579_377_600_000L, "UTC") // 2020-01-18 20:00 UTC
        assertEquals(6, saturday.dow)
        assertEquals(20, saturday.hour)
    }

    @Test
    fun testSeconds() {
        val tms = UtilsTime.currentTimestampMs()
        val tsec = UtilsTime.currentTimestampSeconds()
        val diff = tms / 1000 - tsec
        assertTrue(diff < 1)
    }

    @Test
    fun testDiff() {
        val clock = TestClock(1_000_000L)
        clock.install()
        val tms = UtilsTime.currentTimestampMs()
        clock.advanceBy(250)
        val tms2 = UtilsTime.currentTimestampMs()
        assertEquals(250L, tms2 - tms)
    }

    @Test
    fun instantUsesClock() {
        TestClock(0).install()
        assertEquals(0L, UtilsTime.getCurrentInstant().timestampMs)
    }

    @Test
    fun secondsUseClock() {
        TestClock(1_700_000_123_456L).install()
        assertEquals(1_700_000_123, UtilsTime.currentTimestampSeconds())
    }

    @Test
    fun uniqueTimestampsStepPastRepeatedClockValues() {
        val ensurer = UtilsTime.TimeUniquesEnsurer()
        assertEquals(listOf(1_000L, 1_001L, 1_002L), List(3) { ensurer.uniqueTimestamp { 1_000L } })
        assertEquals(1_010L, ensurer.uniqueTimestamp { 1_010L })
    }

    @Test
    fun uniqueTimestampsFollowClockGoingBack() {
        val ensurer = UtilsTime.TimeUniquesEnsurer()
        repeat(3) { ensurer.uniqueTimestamp { 5_000L } }
        assertEquals(1_000L, ensurer.uniqueTimestamp { 1_000L })
        assertEquals(1_001L, ensurer.uniqueTimestamp { 1_000L })
        // the values from before the clock went back are forgotten
        assertEquals(5_000L, ensurer.uniqueTimestamp { 5_000L })
    }

    /** The clock going back is noticed at its first reading below the one before, however few timestamps were drawn. */
    @Test
    fun uniqueTimestampsNoticeTheClockGoingBackAtOnce() {
        val ensurer = UtilsTime.TimeUniquesEnsurer()
        repeat(2) { ensurer.uniqueTimestamp { 5_000L } }
        assertEquals(1_000L, ensurer.uniqueTimestamp { 1_000L })
        assertEquals(5_000L, ensurer.uniqueTimestamp { 5_000L })
    }

    /**
     * A burst within one millisecond, however long, gets timestamps in the order it was drawn, so events recorded in
     * it keep their order in the queue, which sorts them by timestamp.
     */
    @Test
    fun uniqueTimestamps_aLongBurstStaysInOrder() {
        val ensurer = UtilsTime.TimeUniquesEnsurer()
        val drawn = List(12) { ensurer.uniqueTimestamp { 1_000L } }
        assertEquals((1_000L..1_011L).toList(), drawn)
    }

    @Test
    fun monotonicTimeFollowsMonotonicClock() {
        val clock = TestClock(50_000L)
        clock.install()
        val startMs = UtilsTime.monotonicTimeMs()
        val startSeconds = UtilsTime.monotonicTimeSeconds()
        val startNanos = UtilsTime.getNanoTime()

        clock.advanceBy(2_500)

        assertEquals(2_500L, UtilsTime.monotonicTimeMs() - startMs)
        assertEquals(2L, UtilsTime.monotonicTimeSeconds() - startSeconds)
        assertEquals(2_500_000_000L, UtilsTime.getNanoTime() - startNanos)
    }

    @Test
    fun monotonicTimeIgnoresWallClockJumps() {
        val clock = TestClock(50_000L)
        UtilsTime.clock = clock
        val start = UtilsTime.monotonicTimeMs()
        clock.nowMs = 0L
        assertTrue(UtilsTime.monotonicTimeMs() >= start)
    }

    @Test
    fun timezoneOffsetOfZone() {
        val timestamp = 1_579_463_653_876L
        assertEquals(0, UtilsTime.timezoneOffsetMinutes(timestamp, "UTC"))
        assertEquals(540, UtilsTime.timezoneOffsetMinutes(timestamp, "Asia/Tokyo"))
        assertEquals(-300, UtilsTime.timezoneOffsetMinutes(timestamp, "America/New_York"))
        assertEquals(-240, UtilsTime.timezoneOffsetMinutes(1_593_000_000_000L, "America/New_York"))
    }

    @Test
    fun timezoneOffsetOfAZoneOffTheHour() {
        val timestamp = 1_579_463_653_876L
        assertEquals(330, UtilsTime.timezoneOffsetMinutes(timestamp, "Asia/Kolkata"))
        assertEquals(345, UtilsTime.timezoneOffsetMinutes(timestamp, "Asia/Kathmandu"))
        assertEquals(-210, UtilsTime.timezoneOffsetMinutes(timestamp, "America/St_Johns"))
        assertEquals(-150, UtilsTime.timezoneOffsetMinutes(1_593_000_000_000L, "America/St_Johns"))
    }

    /** West of UTC the early hours of a day are the evening of the day before. */
    @Test
    fun instantInAZoneBehindUtc_isOnTheDayBefore() {
        val sundayAtThree = 1_579_402_800_000L // 2020-01-19 03:00 UTC, a Sunday

        val newYork = UtilsTime.Instant.get(sundayAtThree, "America/New_York")
        assertEquals(6, newYork.dow)
        assertEquals(22, newYork.hour)

        val honolulu = UtilsTime.Instant.get(sundayAtThree, "Pacific/Honolulu")
        assertEquals(6, honolulu.dow)
        assertEquals(17, honolulu.hour)
    }

    /** In New York the clocks went from 01:59 to 03:00 at 2020-03-08 07:00 UTC. */
    @Test
    fun hourAndOffset_followAZonesChangeToSummerTime_toTheMillisecond() {
        val change = 1_583_650_800_000L

        assertEquals(1, UtilsTime.Instant.get(change - 1, "America/New_York").hour)
        assertEquals(-300, UtilsTime.timezoneOffsetMinutes(change - 1, "America/New_York"))
        assertEquals(3, UtilsTime.Instant.get(change, "America/New_York").hour)
        assertEquals(-240, UtilsTime.timezoneOffsetMinutes(change, "America/New_York"))
        assertEquals(0, UtilsTime.Instant.get(change, "America/New_York").dow)
    }

    @Test
    fun unknownZoneIsRejected() {
        assertFailsWith<IllegalArgumentException> { UtilsTime.Instant.get(0L, "Not/AZone") }
        assertFailsWith<IllegalArgumentException> { UtilsTime.timezoneOffsetMinutes(0L, "Not/AZone") }
    }
}
