// Tests that the logging setting of the SDK behavior settings turns the instance's console logging on and back off.
// It runs on the JVM, where the test can capture the console, so the lines the instance prints are asserted here
// instead of reaching the test output.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerLoggingSettingTest {
    /**
     * A settings answer with logging on turns console logging on, and the next answer, which no longer carries it,
     * turns it back off, to the developer's choice: the instance prints nothing after that.
     */
    @Test
    fun loggingSetting_turnsConsoleLoggingOnAndBackOff() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val config = TestUtils.createBaseConfig(testScheduler, server)
        server.respond("/o/sdk", body = ServerConfigBuilder().logging(true).build())
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val consoleOut = System.out
        val consoleErr = System.err
        System.setOut(PrintStream(out, true))
        System.setErr(PrintStream(err, true))
        val printedWhileOn: String
        val printedAfterOff: String
        try {
            val countly = Countly().init(config)
            assertFalse(countly.isLoggingEnabled())
            runCurrent()
            assertTrue(countly.isLoggingEnabled())
            assertTrue(countly.moduleConfiguration!!.currentVLoggingEnabled)

            server.respond("/o/sdk", body = ServerConfigBuilder().build())
            countly.moduleConfiguration!!.fetchConfigFromServer(config)
            runCurrent()
            assertFalse(countly.isLoggingEnabled())
            printedWhileOn = out.toString()
            countly.halt()
            printedAfterOff = out.toString().removePrefix(printedWhileOn)
        } finally {
            System.setOut(consoleOut)
            System.setErr(consoleErr)
        }

        assertTrue(printedWhileOn.lines().contains("D/Countly: Enabling logging"), printedWhileOn)
        assertTrue(printedWhileOn.contains("I/Countly: [ModuleConfiguration] updateConfigVariables, SDK configuration has changed"), printedWhileOn)
        assertEquals("", printedAfterOff)
        assertEquals("", err.toString())
    }
}
