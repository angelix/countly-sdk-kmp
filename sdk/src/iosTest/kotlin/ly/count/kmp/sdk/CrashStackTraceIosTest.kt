// Tests for the stack trace lines of crash reports on iOS, which the iOS SDK sends whole: a line is cut only to a length
// the app or the server sets.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals

class CrashStackTraceIosTest {
    /** A frame line longer than the 200 characters the Android SDK cuts lines to. */
    private val longFrame = "0   ExampleApp   0x0000000100abcdef " + "ExampleModule.ExampleType.exampleMethod(".repeat(8) + ") + 42"

    /** An Objective-C exception whose call stack holds [longFrame]. */
    private val exception = ObjectiveCException("NSInvalidArgumentException", "an argument the app can not take", listOf(longFrame))

    /** The stack trace the one queued crash report of [countly] carries. */
    private fun reportedTrace(countly: Countly): String =
        JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash")).getString("_error")

    @Test
    fun noLengthSet_theLinesAreSentWhole() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.crashes().recordHandledException(exception)

        assertEquals(crashStackTrace(exception), reportedTrace(countly))
        countly.halt()
    }

    @Test
    fun lengthSetByTheApp_theLinesAreCutToIt() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxStackTraceLineLength(50)
        val countly = Countly().init(config)

        countly.crashes().recordHandledException(exception)

        assertEquals(crashStackTrace(exception).split("\n").joinToString("\n") { it.take(50) }, reportedTrace(countly))
        countly.halt()
    }
}
