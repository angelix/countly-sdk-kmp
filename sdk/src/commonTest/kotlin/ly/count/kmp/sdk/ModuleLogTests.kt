// Tests for the SDK's logger: every level reaches the log listener and the messages flow, console
// output and listeners decide whether logging is enabled, and a failing listener never breaks the
// caller.
package ly.count.kmp.sdk

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleLogTests {
    private fun ModuleLog.logEveryLevel() {
        v("aa")
        d("bb")
        i("cc")
        w("dd")
        e("ee")
    }

    /** Just making sure that nothing is crashing while printing logs while being enabled. */
    @Test
    fun runAllLogCallsWhileEnabled() {
        val log = ModuleLog()
        log.setLoggingEnabled(true)
        log.logEveryLevel()
    }

    /** Console output must take text with format specifiers literally. */
    @Test
    fun consoleLoggingAcceptsFormatCharacters() {
        val log = ModuleLog()
        log.setLoggingEnabled(true)
        log.i("100% done %@ %s %d %n")
        log.e("failed at 50%", IllegalStateException("%@ in a message"))
    }

    /** Just making sure that nothing is crashing while printing logs while not being enabled. */
    @Test
    fun runAllLogCallsWhileDisabled() {
        ModuleLog().logEveryLevel()
    }

    /** Validate that the log listener is working during simple operation. */
    @Test
    fun checkListenerSimple() {
        val received = mutableListOf<Pair<String, ModuleLog.LogLevel>>()
        val log = ModuleLog()
        log.SetListener { message, level -> received += message to level }

        log.logEveryLevel()

        assertEquals(
            listOf(
                "aa" to ModuleLog.LogLevel.Verbose,
                "bb" to ModuleLog.LogLevel.Debug,
                "cc" to ModuleLog.LogLevel.Info,
                "dd" to ModuleLog.LogLevel.Warning,
                "ee" to ModuleLog.LogLevel.Error,
            ),
            received,
        )
    }

    @Test
    fun errorWithThrowableAppendsStackTrace() {
        val received = mutableListOf<String>()
        val log = ModuleLog()
        log.SetListener { message, _ -> received += message }

        log.e("boom", IllegalStateException("broken part"))

        val message = received.single()
        assertTrue(message.startsWith("boom"), message)
        assertTrue(message.contains("IllegalStateException"), message)
        assertTrue(message.contains("broken part"), message)
    }

    @Test
    fun warningLeavesThrowableOut() {
        val received = mutableListOf<String>()
        val log = ModuleLog()
        log.SetListener { message, _ -> received += message }

        log.w("careful", IllegalStateException("ignored"))

        assertEquals(listOf("careful"), received)
    }

    @Test
    fun failingListenerDoesNotReachCaller() {
        val log = ModuleLog()
        log.SetListener { _, _ -> throw IllegalStateException("listener failure") }

        log.i("still fine")
    }

    @Test
    fun failingListenerStillFeedsMessagesFlow() = runTest {
        val log = ModuleLog()
        log.SetListener { _, _ -> throw IllegalStateException("listener failure") }
        val received = mutableListOf<LogMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { log.messages.collect { received += it } }

        log.i("delivered")
        runCurrent()

        assertEquals(listOf(LogMessage(ModuleLog.LogLevel.Info, "delivered")), received)
    }

    @Test
    fun logEnabledFollowsConsoleSwitchAndListener() {
        val log = ModuleLog()
        assertFalse(log.logEnabled())

        log.setLoggingEnabled(true)
        assertTrue(log.logEnabled())
        log.setLoggingEnabled(false)
        assertFalse(log.logEnabled())

        log.SetListener { _, _ -> }
        assertTrue(log.logEnabled())
        log.SetListener(null)
        assertFalse(log.logEnabled())
    }

    @Test
    fun messagesFlowEmitsWhenEnabled() = runTest {
        val log = ModuleLog()
        log.setLoggingEnabled(true)
        val received = mutableListOf<LogMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { log.messages.collect { received += it } }

        log.i("x")
        runCurrent()

        assertEquals(listOf(LogMessage(ModuleLog.LogLevel.Info, "x")), received)
    }

    /** Log codes are kept, with how often each was recorded, until the health check takes them. */
    @Test
    fun trackLogCodeHoldsCodes() {
        val log = ModuleLog()
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())

        log.trackLogCode("w201")
        log.trackLogCode("w203")
        log.trackLogCode("w201")

        assertEquals(mapOf("w201" to 2, "w203" to 1), log.pendingLogCodes())
    }

    @Test
    fun warningsErrorsAndCodesReachTheHealthTracker() {
        val log = ModuleLog()
        log.w("first warning")
        log.e("first error")
        log.e("second error")
        log.trackLogCode("w701", 2)
        val counter = HealthCheckCounter(CountlyStore(InMemoryKeyValueStorage(), ModuleLog()), ModuleLog())

        log.setHealthChecker(counter)

        assertEquals(1L, counter.countLogWarning)
        assertEquals(2L, counter.countLogError)
        assertEquals(2, counter.snapshot().getJSONObject("lc").getInt("w701"))
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())

        log.w("second warning")
        log.trackLogCode("w702")
        assertEquals(2L, counter.countLogWarning)
        assertEquals(1, counter.snapshot().getJSONObject("lc").getInt("w702"))
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())
    }

    @Test
    fun trackLogCodeAddsCount() {
        val log = ModuleLog()
        log.trackLogCode("w310", 101)
        log.trackLogCode("w310", 2)
        log.trackLogCode("w330")

        assertEquals(mapOf("w310" to 103, "w330" to 1), log.pendingLogCodes())
    }

    @Test
    fun messagesFlowCollectorEnablesLogging() = runTest {
        val log = ModuleLog()
        val received = mutableListOf<LogMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { log.messages.collect { received += it } }

        assertTrue(log.logEnabled())
        log.d("seen without console or listener")
        runCurrent()

        assertEquals(listOf(LogMessage(ModuleLog.LogLevel.Debug, "seen without console or listener")), received)
    }
}
