// Tests for the desktop app's foreground reporting: each time the app comes to the foreground the SDK
// hears one start, each time it leaves one stop, and a stopped SDK is not told about a stop it forgot.
package ly.count.kmp.sample.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class ForegroundReporterTest {
    private val calls = mutableListOf<String>()
    private val reporter = ForegroundReporter(onStart = { calls += "start" }, onStop = { calls += "stop" })

    @Test
    fun foregroundThenBackground_reportsStartThenStop() {
        reporter.update(foreground = true, sdkRunning = true)
        reporter.update(foreground = false, sdkRunning = true)

        assertEquals(listOf("start", "stop"), calls)
    }

    @Test
    fun repeatedSwitches_stayBalanced() {
        repeat(3) {
            reporter.update(foreground = true, sdkRunning = true)
            reporter.update(foreground = false, sdkRunning = true)
        }

        assertEquals(List(3) { listOf("start", "stop") }.flatten(), calls)
    }

    @Test
    fun sameStateTwice_isReportedOnce() {
        reporter.update(foreground = true, sdkRunning = true)
        reporter.update(foreground = true, sdkRunning = true)

        assertEquals(listOf("start"), calls)
    }

    @Test
    fun sdkStoppedInTheForeground_nextStartIsReportedAfresh() {
        reporter.update(foreground = true, sdkRunning = true)
        reporter.update(foreground = false, sdkRunning = false)
        reporter.update(foreground = true, sdkRunning = true)

        assertEquals(listOf("start", "start"), calls)
    }

    @Test
    fun sdkNotRunning_reportsNothing() {
        reporter.update(foreground = true, sdkRunning = false)

        assertEquals(emptyList(), calls)
    }
}
