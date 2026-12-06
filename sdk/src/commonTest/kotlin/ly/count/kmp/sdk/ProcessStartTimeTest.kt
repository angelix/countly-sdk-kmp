// Tests that each platform gives the time the app's process started, which the app start time is measured from: a
// time in the past, and within the last hour, as the test run started the process, and the same time on every reading.
// Being common, it runs against the JVM's, Android's and iOS's own reading.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class ProcessStartTimeTest {
    @Test
    fun processStart_isInThePastAndWithinTheLastHour() {
        val start = assertNotNull(processStartTimestampMs())
        val now = Clock.System.now().toEpochMilliseconds()

        assertTrue(start <= now, "the process start [$start] is after now [$now]")
        assertTrue(now - start < 3_600_000L, "the process start [$start] is more than an hour before now [$now]")
    }

    /** The process started once, so every reading gives the same time. */
    @Test
    fun processStart_isTheSameOnEveryReading() {
        val start = processStartTimestampMs()

        val others = List(200_000) { processStartTimestampMs() }.filter { it != start }.distinct()

        assertEquals(emptyList(), others, "the process start [$start] was also read as")
    }
}
