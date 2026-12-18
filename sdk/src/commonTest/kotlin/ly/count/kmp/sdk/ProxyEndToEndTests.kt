// Tests an SDK instance that sends on the platform's own HTTP engine through a proxy on 127.0.0.1: the proxy of the
// config carries the request queue, with the server's host name handed to a SOCKS proxy unresolved, a proxy set
// while the instance runs carries what was held until then, and with an onion URL a SOCKS proxy is asked for the
// onion name alone.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProxyEndToEndTests {
    //a name that no resolver answers, so a request for it succeeds only when a proxy is asked for it
    private val host = "sdk-test-host.invalid"

    private val proxy = TestProxy()

    @AfterTest
    fun tearDown() {
        proxy.stop()
    }

    private suspend fun startProxy(): Int = withContext(Dispatchers.Default) { proxy.start() }

    /**
     * An instance for the server http://[host] on the platform's engine, with the proxy [proxyText] and the onion URL
     * [onionUrl], which its requests go to when there is one, that fetches no server configuration and sends no health
     * check, so that the requests of a test are the only ones.
     */
    private fun TestScope.initCountly(proxyText: String, onionUrl: String? = null): Countly {
        val config = TestUtils.createBaseConfig(testScheduler)
            .setServerURL("http://$host")
            .enableManualSessionControl()
            .disableSDKBehaviorSettingsUpdates()
            .disableHealthCheck()
            .setProxy(proxyText, useOnionUrl = onionUrl != null)
            .setServerURLOnion(onionUrl)
        config.httpEngineOverride = null
        val countly = Countly().init(config)
        runCurrent()
        return countly
    }

    /** Waits, in real time, until the server accepted every request [countly] holds; the engine works off the test scheduler. */
    private suspend fun awaitQueueSent(countly: Countly) = withContext(Dispatchers.Default) {
        withTimeout(10_000) {
            while (TestUtils.getCurrentRQ(countly).isNotEmpty()) {
                delay(20)
            }
        }
    }

    @Test
    fun socksProxyOfTheConfig_carriesTheQueue() = runCountlyTest {
        val port = startProxy()
        val countly = initCountly("socks5://127.0.0.1:$port")

        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        awaitQueueSent(countly)

        val asked = proxy.asked()
        assertEquals(2, asked.size, asked.toString())
        assertEquals("socks5 name $host port 80", asked[0])
        assertTrue(asked[1].startsWith("http GET /i?") && "&k=first&" in asked[1], asked.toString())
        countly.halt()
    }

    /** The engine hands the onion name to the SOCKS proxy as it is: nothing on the device is asked what the name stands for. */
    @Test
    fun socksProxyWithAnOnionUrl_asksTheProxyForTheOnionName() = runCountlyTest {
        val port = startProxy()
        val countly = initCountly("socks5://127.0.0.1:$port", onionUrl = "http://sdktestonionaddress.onion")

        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        awaitQueueSent(countly)

        val asked = proxy.asked()
        assertEquals(2, asked.size, asked.toString())
        assertEquals("socks5 name sdktestonionaddress.onion port 80", asked[0])
        assertTrue(asked[1].startsWith("http GET /i?") && "&k=first&" in asked[1], asked.toString())
        countly.halt()
    }

    @Test
    fun httpProxySetWhileRunning_carriesWhatWasHeld() = runCountlyTest {
        val port = startProxy()
        val countly = initCountly("not ready")
        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        runCurrent()
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)

        countly.requestQueue().setProxy("127.0.0.1:$port")
        awaitQueueSent(countly)

        val asked = proxy.asked()
        assertEquals(1, asked.size, asked.toString())
        assertTrue(asked[0].startsWith("http GET http://$host/i?") && "&k=first&" in asked[0], asked.toString())
        countly.halt()
    }
}
