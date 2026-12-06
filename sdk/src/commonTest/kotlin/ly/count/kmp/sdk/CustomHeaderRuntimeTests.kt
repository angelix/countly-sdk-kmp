// Tests for adding and overriding custom request headers while the SDK runs: the requests sent afterwards
// carry the updated headers. Ported from the Countly Android SDK's CustomHeaderRuntimeTests, reading the
// headers the server received where upstream read them off the prepared connection.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

class CustomHeaderRuntimeTests {
    @Test
    fun testRuntimeAddAndOverrideHeaders() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.requestQueue().addCustomNetworkRequestHeaders(mapOf("X-First" to "One", "X-Second" to "Two"))
        countly.requestQueue().addCustomNetworkRequestHeaders(mapOf("X-Second" to "TwoOverride", "X-Third" to "Three"))
        countly.requestQueue().addDirectRequest(mapOf("a" to "b"))
        runCurrent()

        val headers = server.received.single { it.params["a"] == "b" }.headers
        assertEquals("One", headers["X-First"])
        assertEquals("TwoOverride", headers["X-Second"])
        assertEquals("Three", headers["X-Third"])
        countly.halt()
    }

    /** A header added at run time belongs to that run: after a halt, an init whose config has no headers sends none. */
    @Test
    fun testRuntimeHeaders_doNotOutliveAHalt() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        countly.requestQueue().addCustomNetworkRequestHeaders(mapOf("Authorization" to "Bearer first-user"))
        countly.halt()

        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        countly.requestQueue().addDirectRequest(mapOf("run" to "second"))
        runCurrent()

        assertEquals(null, server.received.single { it.params["run"] == "second" }.headers["Authorization"])
        countly.halt()
    }

    /** Forcing HTTP POST belongs to the config it came with: after a halt, an init whose config does not force it sends GET. */
    @Test
    fun testForcedPost_doesNotOutliveAHalt() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setHttpPostForced(true))
        countly.halt()

        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        countly.requestQueue().addDirectRequest(mapOf("run" to "second"))
        runCurrent()

        assertEquals("GET", server.received.single { it.params["run"] == "second" }.method)
        countly.halt()
    }
}
