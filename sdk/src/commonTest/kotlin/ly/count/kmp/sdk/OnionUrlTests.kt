// Tests for the onion server URL of an SDK instance: requests go to it only while the app chose it with its proxy, be
// they from the queue, outside it or probes of the connection test, and to the server URL otherwise, whatever kind
// the proxy is: the SDK takes no SOCKS proxy for the one of Tor. An app whose users run Tor or name a SOCKS proxy of
// their own tells the two apart that way. A proxy change moves the stored requests with it, sends no consent state
// and fetches nothing, and a server URL change leaves the onion URL. Init checks the onion URL as it checks the
// server URL. For a server with an onion URL the log says where requests go, at init and after each proxy change,
// and it warns of an onion URL that was chosen and is not set.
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

    /** A SOCKS proxy that is not Tor's, as a user of an app may name one. */
    private val ownSocksProxy = "socks5://127.0.0.1:1080"

    private val toTheOnionUrl = ModuleLog.LogLevel.Info to "[ModuleRequestQueue] Requests go to the onion URL"
    private val toTheServerUrl = ModuleLog.LogLevel.Info to "[ModuleRequestQueue] Requests go to the server URL"
    private val noOnionUrlToGoTo =
        ModuleLog.LogLevel.Warning to "[ModuleRequestQueue] The onion URL was chosen for the requests and none is set, requests go to the server URL"

    /**
     * An instance with manual sessions from the base config, changed by [configure], that fetches no server
     * configuration and sends no health check, so that the requests of a test are the only ones. Its log lines go
     * to [log].
     */
    private fun TestScope.initCountly(server: TestServer, log: LogRecorder? = null, configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler, server)
            .enableManualSessionControl()
            .disableSDKBehaviorSettingsUpdates()
            .disableHealthCheck()
        log?.let { config.setLogListener(it) }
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

    /** The lines logged about where requests go, with their levels, in order. */
    private fun LogRecorder.whereRequestsGo(): List<Pair<ModuleLog.LogLevel, String>> =
        lines.filter { it.second.contains("requests go to", ignoreCase = true) }

    @Test
    fun init_logsWhereRequestsGo() = runCountlyTest {
        val withTheChoice = LogRecorder()
        val withoutTheChoice = LogRecorder()

        initCountly(testServer(), withTheChoice) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }
        initCountly(testServer(), withoutTheChoice) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        assertEquals(listOf(toTheOnionUrl), withTheChoice.whereRequestsGo())
        assertEquals(listOf(toTheServerUrl), withoutTheChoice.whereRequestsGo())
    }

    /** The proxy set without the choice turns the onion URL off: the line after each call shows it, also after a call that changes nothing. */
    @Test
    fun setProxy_logsWhereRequestsGo() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(testServer(), log) { setServerURLOnion(onionUrl) }
        val loggedAtInit = log.whereRequestsGo().size

        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        countly.requestQueue().setProxy(socksProxy)
        countly.requestQueue().setProxy(null, useOnionUrl = true)
        countly.requestQueue().setProxy(null, useOnionUrl = true)

        assertEquals(listOf(toTheOnionUrl, toTheServerUrl, toTheOnionUrl, toTheOnionUrl), log.whereRequestsGo().drop(loggedAtInit))
    }

    /** The one choice of an app that is not followed: there is no onion URL to go to. */
    @Test
    fun onionUrlChosen_withoutOne_logsAWarning() = runCountlyTest {
        val log = LogRecorder()

        val countly = initCountly(testServer(), log) { setProxy(socksProxy, useOnionUrl = true) }
        assertEquals(listOf(noOnionUrlToGoTo), log.whereRequestsGo())

        countly.requestQueue().setProxy(null, useOnionUrl = true)
        assertEquals(listOf(noOnionUrlToGoTo, noOnionUrlToGoTo), log.whereRequestsGo())
    }

    /** A server with one URL leaves no question of where requests go. */
    @Test
    fun noOnionUrlAndNoneChosen_logsNothingAboutWhereRequestsGo() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(testServer(), log) { setProxy(socksProxy) }

        countly.requestQueue().setProxy(ownSocksProxy)
        countly.requestQueue().setProxy(null, useOnionUrl = false)

        assertEquals(emptyList(), log.whereRequestsGo())
    }

    /** While the proxy text names no proxy nothing is sent, so nothing goes anywhere; the line follows the proxy that can be used. */
    @Test
    fun proxyThatCannotBeRead_logsNothingAboutWhereRequestsGo() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(testServer(), log) { setServerURLOnion(onionUrl).setProxy("tor is starting", useOnionUrl = true) }
        countly.requestQueue().setProxy("still not ready")
        assertEquals(emptyList(), log.whereRequestsGo())

        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)

        assertEquals(listOf(toTheOnionUrl), log.whereRequestsGo())
    }

    @Test
    fun proxyThatCannotBeRead_withTheOnionUrlChosenAndNone_warnsOnceAProxyCanBeUsed() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(testServer(), log) { setProxy("tor is starting", useOnionUrl = true) }
        countly.requestQueue().setProxy("still not ready", useOnionUrl = true)
        assertEquals(emptyList(), log.whereRequestsGo())

        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)

        assertEquals(listOf(noOnionUrlToGoTo), log.whereRequestsGo())
    }

    /** The SDK does not guess where a proxy leads: without the app's choice, requests go to the server URL through any. */
    @Test
    fun proxyWithoutTheChoice_sendsToTheServerUrl_whateverItsKind() = runCountlyTest {
        for (proxy in listOf(socksProxy, "http://127.0.0.1:8118", "127.0.0.1:8118", null)) {
            val server = testServer()
            val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(proxy) }

            send(countly, "first")

            assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"), "the proxy [$proxy]")
        }
    }

    @Test
    fun noProxy_sendsToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl) }

        send(countly, "first")

        assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"))
    }

    @Test
    fun proxyChosenForTheOnionUrl_withoutOne_sendsToTheServerUrl() = runCountlyTest {
        for (none in listOf(null, "", "  ")) {
            val server = testServer()
            val countly = initCountly(server) { setServerURLOnion(none).setProxy(socksProxy, useOnionUrl = true) }

            send(countly, "first")

            assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"), "the onion URL [$none]")
        }
    }

    @Test
    fun onionUrl_trailingSlashIsRemoved() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion("$onionUrl/").setProxy(socksProxy, useOnionUrl = true) }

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

        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        runCurrent()
        send(countly, "through_socks")
        countly.requestQueue().setProxy(null)
        send(countly, "without_proxy")
        countly.requestQueue().setProxy("127.0.0.1:8118")
        send(countly, "through_http")
        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        send(countly, "through_socks_again")

        assertEquals("$onionUrl/i", server.targetOf("held"))
        assertEquals("$onionUrl/i", server.targetOf("through_socks"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("without_proxy"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("through_http"))
        assertEquals("$onionUrl/i", server.targetOf("through_socks_again"))
    }

    /** A SOCKS proxy that is not Tor's reaches no onion service: the app says so, and its requests go to the server URL. */
    @Test
    fun socksProxyChosenForTheServerUrl_sendsToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(ownSocksProxy, useOnionUrl = false) }

        send(countly, "first")

        assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"))
    }

    /** The app's choice is taken as it is: an HTTP proxy in front of Tor, or a device whose whole network is Tor's. */
    @Test
    fun proxyChosenForTheOnionUrl_sendsToIt_whateverItsKind() = runCountlyTest {
        for (proxy in listOf(socksProxy, "http://127.0.0.1:8118", "127.0.0.1:8118", null)) {
            val server = testServer()
            val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(proxy, useOnionUrl = true) }

            send(countly, "first")

            assertEquals("$onionUrl/i", server.targetOf("first"), "the proxy [$proxy]")
        }
    }

    /** The last call on the config counts: the proxy set without the choice, after it was set with it, sends to the server URL. */
    @Test
    fun setProxyOnTheConfig_withoutTheChoice_sendsToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true).setProxy(socksProxy) }

        send(countly, "first")

        assertEquals("${TestUtils.commonURL}/i", server.targetOf("first"))
    }

    /** A text that names no proxy holds the requests whatever the choice, and they leave where the next choice says. */
    @Test
    fun proxyThatCannotBeRead_holdsTheRequests_whateverTheChoice() = runCountlyTest {
        for (useOnionUrl in listOf(true, false)) {
            val server = testServer()
            val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy("tor is starting", useOnionUrl) }
            send(countly, "held")
            assertEquals(emptyList(), server.received, "held with the choice [$useOnionUrl]")

            countly.requestQueue().setProxy("still not ready", useOnionUrl)
            runCurrent()
            assertEquals(emptyList(), server.received, "still held with the choice [$useOnionUrl]")

            countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
            runCurrent()
            assertEquals("$onionUrl/i", server.targetOf("held"))
        }
    }

    /**
     * An app whose user turns Tor off and names a SOCKS proxy of their own, and back: the proxy and the choice change
     * in one call, and a request stored under one of them leaves where the one in force sends.
     */
    @Test
    fun proxyChangeWithAChoice_movesTheStoredRequests() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }
        send(countly, "through_tor")

        countly.requestQueue().addDirectRequest(mapOf("k" to "stored_under_tor"))
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        countly.requestQueue().setProxy(ownSocksProxy, useOnionUrl = false)
        runCurrent()
        send(countly, "through_own_proxy")

        countly.requestQueue().addDirectRequest(mapOf("k" to "stored_under_own_proxy"))
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        runCurrent()

        assertEquals("$onionUrl/i", server.targetOf("through_tor"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("stored_under_tor"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("through_own_proxy"))
        assertEquals("$onionUrl/i", server.targetOf("stored_under_own_proxy"))
        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly))
    }

    /** The same proxy with another choice sends elsewhere; set without the choice, it sends to the server URL. */
    @Test
    fun sameProxyWithAnotherChoice_movesTheStoredRequests() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }
        send(countly, "chosen_for_the_onion_url")

        countly.requestQueue().addDirectRequest(mapOf("k" to "stored_under_the_choice"))
        countly.requestQueue().setProxy(socksProxy)
        runCurrent()
        assertEquals(socksProxy, countly.requestQueue().getProxy())

        countly.requestQueue().addDirectRequest(mapOf("k" to "stored_without_the_choice"))
        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        runCurrent()

        assertEquals("$onionUrl/i", server.targetOf("chosen_for_the_onion_url"))
        assertEquals("${TestUtils.commonURL}/i", server.targetOf("stored_under_the_choice"))
        assertEquals("$onionUrl/i", server.targetOf("stored_without_the_choice"))
    }

    @Test
    fun changeServerUrl_leavesTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }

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
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }

        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()

        val download = server.received.single { it.params["method"] == "rc" }
        assertEquals("$onionUrl/o/sdk", download.server + download.path)
    }

    /** What is sent outside the queue follows the choice as the queue does. */
    @Test
    fun immediateRequest_followsTheChoice() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(ownSocksProxy, useOnionUrl = false) }

        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()
        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()

        val downloads = server.received.filter { it.params["method"] == "rc" }
        assertEquals(listOf("${TestUtils.commonURL}/o/sdk", "$onionUrl/o/sdk"), downloads.map { it.server + it.path })
    }

    @Test
    fun connectionTestProbes_goToTheOnionUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy, useOnionUrl = true) }

        countly.moduleConnectionTest!!.runBattery(-1)

        assertTrue(server.received.isNotEmpty())
        assertEquals(setOf(onionUrl), server.received.map { it.server }.toSet())
    }

    @Test
    fun connectionTestProbes_withoutTheChoice_goToTheServerUrl() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(socksProxy) }

        countly.moduleConnectionTest!!.runBattery(-1)

        assertTrue(server.received.isNotEmpty())
        assertEquals(setOf(TestUtils.commonURL), server.received.map { it.server }.toSet())
    }

    @Test
    fun connectionTestProbes_followTheChoice() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setServerURLOnion(onionUrl).setProxy(ownSocksProxy, useOnionUrl = false) }

        countly.moduleConnectionTest!!.runBattery(-1)
        val probesToTheServerUrl = server.received.size
        countly.requestQueue().setProxy("127.0.0.1:8118", useOnionUrl = true)
        countly.moduleConnectionTest!!.runBattery(-1)

        assertTrue(probesToTheServerUrl > 0)
        assertEquals(setOf(TestUtils.commonURL), server.received.take(probesToTheServerUrl).map { it.server }.toSet())
        assertTrue(server.received.size > probesToTheServerUrl)
        assertEquals(setOf(onionUrl), server.received.drop(probesToTheServerUrl).map { it.server }.toSet())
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

        countly.requestQueue().setProxy(socksProxy, useOnionUrl = true)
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

    /** A client with pins sends over https only, so nothing could be sent to an http onion URL. */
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
            setProxy(socksProxy, useOnionUrl = true)
        }

        send(countly, "first")

        assertEquals("https://sdktestonionaddress.onion/i", server.targetOf("first"))
    }
}
