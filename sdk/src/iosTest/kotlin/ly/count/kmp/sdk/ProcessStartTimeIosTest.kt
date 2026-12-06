// Tests for whether an iOS app's launch is measured from its process start: not when the system prewarmed the process,
// which it marks with ActivePrewarm set to 1, nor when the SDK started while the app was in the background.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProcessStartTimeIosTest {
    @Test
    fun launchInTheForeground_isMeasured() {
        assertTrue(launchMeasuredFromProcessStart(activePrewarm = null, sdkStartedInTheBackground = false))
        assertTrue(launchMeasuredFromProcessStart(activePrewarm = "0", sdkStartedInTheBackground = false))
    }

    @Test
    fun prewarmedLaunch_isNotMeasured() {
        assertFalse(launchMeasuredFromProcessStart(activePrewarm = "1", sdkStartedInTheBackground = false))
    }

    @Test
    fun sdkStartedInTheBackground_isNotMeasured() {
        assertFalse(launchMeasuredFromProcessStart(activePrewarm = null, sdkStartedInTheBackground = true))
    }
}
