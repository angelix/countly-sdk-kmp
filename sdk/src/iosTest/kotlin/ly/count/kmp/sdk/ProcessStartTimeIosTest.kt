// Tests for whether an iOS app's launch is measured from its process start: not when the system prewarmed the process,
// which it marks with ActivePrewarm set to 1.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProcessStartTimeIosTest {
    @Test
    fun launchInTheForeground_isMeasured() {
        assertTrue(launchMeasuredFromProcessStart(activePrewarm = null))
        assertTrue(launchMeasuredFromProcessStart(activePrewarm = "0"))
    }

    @Test
    fun prewarmedLaunch_isNotMeasured() {
        assertFalse(launchMeasuredFromProcessStart(activePrewarm = "1"))
    }
}
