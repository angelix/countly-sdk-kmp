// Tests for the onion server URL of an SDK instance: while the proxy is a SOCKS proxy every request goes to the
// onion URL, be it from the queue, outside it or a probe of the connection test, and with an HTTP proxy or none to
// the server URL. A proxy change moves the stored requests with it, sends no consent state and fetches nothing, and
// a server URL change leaves the onion URL. Init checks the onion URL as it checks the server URL.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OnionUrlTests {
    private val onionUrl = "http://sdktestonionaddress.onion"
    private val socksProxy = "socks5://127.0.0.1:9050"

    /**
     * An instance with manual sessions from the base config, changed by [configure], that fetches no server
     * configuration and sends no health check, so that the requests of a test are the only ones.
     */
    private fun TestScope.initCountly(server: TestServer, configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler, server)
            .enableManualSessionControl()
            .disableSDKBehaviorSettingsUpdates()
            .disableHealthCheck()
        config.configure()
        val countly = Countly().init(config)
        runCurrent()
        return countly
    }

    private fun TestScope.testServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** Queues a direct request marked [marker] and lets the queue run. */
    private fun TestScope.send(countly: Countly, marker: String) {
        countly.requestQueue().addDirectRequest(mapOf("k" to marker))
        runCurrent()
    }

    /** Where the direct request marked [marker] was sent, with its path. */
    private fun TestServer.targetOf(marker: String): String = received.single { it.params["k"] == marker }.let { it.server + it.path }

    @Test
    fun socksProxy_sendsToTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        send(countly, "first")

        assertEquals("$onionUrl/i", server.targetOf("first"))
    }

    @Test
    fun httpProxy_sendsToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy("http://127.0.0.1:8118") }

        send(countly, "first")

        assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"))
    }

    @Test
    fun noProxy_sendsToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl) }

        send(countly, "first")

        assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"))
    }

    @Test
    fun socksProxyWithoutOnionUrl_sendsToTheServerUrl() = runCountlyTest {
        for (none in listOf(null, "", "  ")) {
            val server = testServer()
            val countly = initCountly(server) { setServerURLOnion(none).setProxy(socksProxy) }

            send(countly, "first")

            assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"), "the onion URL [$none]")
        }
    }

    @Test
    fun onionUrl_trailingSlashIsRemoved() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion("$onionUrl/").setProxy(socksProxy) }

        send(countly, "first")

        assertEquals("$onionUrl/i", server.targetOf("first"))
    }

    /** A request stored under one proxy goes where the proxy in force sends when it leaves. */
    @Test
    fun proxyChange_switchesBetweenServerAndOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy("not ready") }
        send(countly, "held")
        assertEquals(emptyList(), server.received)

        countly.requestQueue().setProxy(socksProxy)
        runCurrent()
        send(countly, "through_socks")
        countly.requestQueue().setProxy(null)
        send(countly, "without_proxy")
        countly.requestQueue().setProxy("127.0.0.1:8118")
        send(countly, "through_http")
        countly.requestQueue().setProxy(socksProxy)
        send(countly, "through_socks_again")

        assertEquals("$onionUrl/i", server.targetOf("held"))
        assertEquals("$onionUrl/i", server.targetOf("through_socks"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("without_proxy"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("through_http"))
        assertEquals("$onionUrl/i", server.targetOf("through_socks_again"))
    }

    @Test
    fun changeServerUrl_leavesTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        countly.requestQueue().changeServerUrl("http://other.count.ly")
        send(countly, "through_socks")
        countly.requestQueue().setProxy(null)
        send(countly, "without_proxy")

        assertEquals("$onionUrl/i", server.targetOf("through_socks"))
        assertEquals("http://other.count.ly/i", server.targetOf("without_proxy"))
    }

    @Test
    fun immediateRequest_goesToTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()

        val download = server.received.single { it.params["method"] == "rc" }
        assertEquals("$onionUrl/o/sdk", download.server + download.path)
    }

    @Test
    fun connectionTestProbes_goToTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        countly.moduleConnectionTest!!.runBattery(-1)

        assertTrue(server.received.isNotEmpty())
        assertEquals(setOf(onionUrl), server.received.map { it.server }.toSet())
    }

    @Test
    fun connectionTestProbes_withAnHttpProxy_goToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy("127.0.0.1:8118") }

        countly.moduleConnectionTest!!.runBattery(-1)

        assertTrue(server.received.isNotEmpty())
        assertEquals(setOf(TestUtils.commonURL), server.received.map { it.server }.toSet())
    }

    /** A proxy change is no server change: the server is not sent the consent state again, and nothing is fetched from it. */
    @Test
    fun proxyChange_sendsNoConsentAndFetchesNothing() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
            .setRequiresConsent(true)
            .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions))
            .setServerURLOnion(onionUrl)
        val countly = Countly().init(config)
        runCurrent()
        val sentBefore = server.received.size
        assertEquals(1, server.received.count { "consent" in it.params })

        countly.requestQueue().setProxy(socksProxy)
        runCurrent()

        assertEquals(sentBefore, server.received.size)
        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly))
        assertEquals(TestUtils.commonURL, countly.moduleRequestQueue!!.getServerURL())
        countly.halt()
    }

    @Test
    fun unusableOnionUrl_initThrows() = runCountlyTest {
        for (unusable in listOf("ftp://sdktestonionaddress.onion", "sdktestonionaddress.onion")) {
            val config = TestUtils.createBaseConfig(testScheduler).setServerURLOnion(unusable)

            val thrown = assertFailsWith<IllegalArgumentException>("the onion URL [$unusable]") { Countly().init(config) }

            assertEquals("valid serverURLOnion is required when one is set", thrown.message)
        }
    }

    /** A client with pins sends over https only, so with an http onion URL nothing could be sent through a SOCKS proxy. */
    @Test
    fun httpOnionUrlWithPins_initThrows() = runCountlyTest {
        val pinned = listOf<CountlyConfig.() -> Unit>(
            { enablePublicKeyPinning(arrayOf(TestCertificates.SERVER)) },
            { enableCertificatePinning(arrayOf(TestCertificates.SERVER)) },
        )
        for (enablePinning in pinned) {
            val config = TestUtils.createBaseConfig(testScheduler).setServerURL("https://test.count.ly").setServerURLOnion(onionUrl)
            config.enablePinning()

            val thrown = assertFailsWith<IllegalArgumentException> { Countly().init(config) }

            assertEquals("serverURLOnion must start with https once certificates or public keys are pinned", thrown.message)
        }
    }

    @Test
    fun httpsOnionUrlWithPins_isAccepted() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) {
            setServerURL("https://test.count.ly")
            setServerURLOnion("HTTPS://sdktestonionaddress.onion")
            enablePublicKeyPinning(arrayOf(TestCertificates.SERVER))
            setProxy(socksProxy)
        }

        send(countly, "first")

        assertEquals("https://sdktestonionaddress.onion/i", server.targetOf("first"))
    }
}
