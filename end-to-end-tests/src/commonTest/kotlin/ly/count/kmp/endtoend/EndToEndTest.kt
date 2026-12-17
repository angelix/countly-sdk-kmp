// The base of the end-to-end tests: each test has an app of its own on the server, and ends with the check that the
// server could read every request the SDK sent, and that the SDK logged no error.
package ly.count.kmp.endtoend

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.ModuleLog
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

abstract class EndToEndTest {
    /** The error lines the SDK logged, from whichever thread. */
    private val loggedErrors = MutableStateFlow(emptyList<String>())

    /** The problems the server may log in this test: what the Community Edition has no plugin for. */
    protected open val expectedProblems: Set<String> = emptySet()

    /** The SDK's default instance. */
    protected val countly: Countly get() = Countly.sharedInstance()

    /** Runs [scenario] with an app that only this test sends to, then checks what the server and the SDK logged. */
    protected fun endToEnd(scenario: suspend (ServerApp) -> Unit) = runBlocking {
        val app = server.createApp(this@EndToEndTest::class.simpleName!!)
        scenario(app)

        assertEquals(emptyList(), app.requests().filter { (it.problems - expectedProblems).isNotEmpty() }, "requests the server could not read")
        assertEquals(emptyList(), loggedErrors.value, "errors the SDK logged")
    }

    @AfterTest
    fun haltTheSdk() {
        countly.halt()
    }

    /**
     * Starts the SDK for [app] as the device [deviceId], at [serverUrl]. It sends each event as it is recorded, and
     * [configure] changes its config first.
     */
    protected fun start(app: ServerApp, deviceId: String = "device", serverUrl: String = countlyServerUrl, configure: CountlyConfig.() -> Unit = {}) {
        val config = platformConfig(app.key, serverUrl)
            .setDeviceId(deviceId)
            .setEventQueueSizeToSend(1)
            .setLogListener { message, level ->
                if (level == ModuleLog.LogLevel.Error) {
                    loggedErrors.update { it + message }
                }
            }
        config.configure()
        countly.init(config)
    }

    /** Reads until what is read is as [isThere] wants it, and returns that. The server counts with a delay of seconds. */
    protected suspend fun <T> await(what: String, read: suspend () -> T, isThere: (T) -> Boolean): T {
        val start = TimeSource.Monotonic.markNow()
        while (true) {
            val value = read()
            if (isThere(value)) {
                return value
            }
            if (start.elapsedNow() > 30.seconds) {
                throw AssertionError("The server has no $what after 30 seconds, but: $value")
            }
            delay(250.milliseconds)
        }
    }

    /** Waits until the server counts [expected], which [read] gives. */
    protected suspend fun <T> awaitEquals(expected: T, what: String, read: suspend () -> T) {
        await("$what of $expected", read) { it == expected }
    }

    /** Waits for the one request that has the parameter [name]. */
    protected suspend fun awaitRequest(app: ServerApp, name: String): LoggedRequest =
        await("request with $name", { app.requests() }) { requests -> requests.any { name in it.parameters } }
            .single { name in it.parameters }

    private companion object {
        val server: CountlyServer by lazy { runBlocking { CountlyServer.connect(countlyServerUrl) } }
    }
}
