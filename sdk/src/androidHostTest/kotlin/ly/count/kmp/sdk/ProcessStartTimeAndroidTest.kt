// Tests for the time the app's process started on Android, which the system reports as a time since boot: the wall
// clock gives it as a timestamp, as far before now as the process start is before the time since boot now.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class ProcessStartTimeAndroidTest {
    @Test
    fun timeSinceBoot_isTheWallTimeAsFarBeforeNow() {
        assertEquals(996_000L, wallTimeOfTimeSinceBoot(sinceBootMs = 6_000L, nowSinceBootMs = 10_000L, nowMs = 1_000_000L))
    }
}
