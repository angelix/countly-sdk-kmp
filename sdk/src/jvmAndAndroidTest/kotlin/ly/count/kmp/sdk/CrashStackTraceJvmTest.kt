// Tests for the stack trace lines of crash reports on the JVM and Android, which are cut to 200 characters, as the
// Android SDK cuts them, unless the app or the server sets another length.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals

class CrashStackTraceJvmTest {
    /** An exception with one frame whose class name makes its line longer than 200 characters. */
    private val exception = Exception("a failure").apply {
        stackTrace = arrayOf(StackTraceElement("ly.example." + "LongTypeName".repeat(25), "run", "Example.kt", 7))
    }

    /** The stack trace the one queued crash report of [countly] carries. */
    private fun reportedTrace(countly: Countly): String =
        JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash")).getString("_error")

    @Test
    fun noLengthSet_theLinesAreCutTo200() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.crashes().recordHandledException(exception)

        assertEquals(exception.stackTraceToString().trimEnd('\n').split("\n").joinToString("\n") { it.take(200) }, reportedTrace(countly))
        countly.halt()
    }
}
