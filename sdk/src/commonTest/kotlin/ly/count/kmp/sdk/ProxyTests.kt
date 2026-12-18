// Tests for the proxy of an SDK instance: the proxy text set in the config or while running is the one in force,
// while the text cannot be read as a proxy nothing is sent (the queue is held, a request outside the queue fails
// without being sent), a proxy that can be used sends what was held, and a change while a request is on its way
// lets that request end and sends the next one on the route in force.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProxyTests {
    private val unusable = "not ready"
    private val socks = ProxyAddress(ProxyAddress.Kind.SOCKS, "127.0.0.1", 9050)

    /**
     * An instance with manual sessions from the base config, changed by [configure], that fetches no server
     * configuration and sends no health check, so that the requests of a test are the only ones.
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

    /** The value of the parameter "k" of each direct request [server] received, in order. */
    private fun directRequests(server: TestServer): List<String?> = server.received.filter { "k" in it.params }.map { it.params["k"] }

    /** The value of the parameter "k" of each direct request [countly] holds, in order. */
    private fun heldDirectRequests(countly: Countly): List<String?> = TestUtils.getCurrentRQ(countly, "&k=").map { it["k"] }

    @Test
    fun noProxy_getProxyIsNull_andRequestsAreSent() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server)

        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        runCurrent()

        assertNull(countly.requestQueue().getProxy())
        assertEquals(ProxySetting.Direct, countly.connectionQueue!!.routes.current.setting)
        assertEquals(listOf<String?>("first"), directRequests(server))
    }

    @Test
    fun configProxy_isInForceAfterInit() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setProxy("socks5://127.0.0.1:9050") }

        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        runCurrent()

        assertEquals("socks5://127.0.0.1:9050", countly.requestQueue().getProxy())
        assertEquals(ProxySetting.Through(socks), countly.connectionQueue!!.routes.current.setting)
        assertEquals(listOf<String?>("first"), directRequests(server))
    }

    @Test
    fun unusableProxy_holdsTheQueue() = runCountlyTest {
        val server = testServer()
        val log = LogRecorder()
        val countly = initCountly(server, log) { setProxy(unusable) }
        val queue = countly.connectionQueue!!
        var callbackRuns = 0
        val callback = object : InternalRequestCallback {
            override fun onRequestCompleted(response: String?, success: Boolean) {
                callbackRuns++
            }
        }

        queue.addRequestToQueue("app_key=a&device_id=d&k=with_callback", false, callback)
        countly.requestQueue().addDirectRequest(mapOf("k" to "second"))
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()
        queue.tick()
        advanceTimeBy(130_000)

        assertEquals(emptyList(), server.received)
        assertEquals(listOf<String?>("with_callback", "second"), heldDirectRequests(countly))
        assertEquals(0, callbackRuns)
        assertEquals(-1, (queue.healthTracker as HealthCheckCounter).statusCode)
        assertFalse(log.has(ModuleLog.LogLevel.Debug, "[ConnectionQueue] tick, Starting ConnectionProcessor"))
        assertEquals(
            listOf("[Routes] The proxy text cannot be read as host:port, http://host:port or socks5://host:port, nothing is sent until a proxy that can be read, or none, is set"),
            log.messages(ModuleLog.LogLevel.Error),
        )
    }

    /** With its defaults an instance fetches its server configuration and sends a health check at init. */
    @Test
    fun unusableProxy_sendsNothingAtInit() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server).setProxy(unusable)

        val countly = Countly().init(config)
        runCurrent()
        advanceTimeBy(130_000)

        assertEquals(emptyList(), server.received)
        assertEquals(unusable, countly.requestQueue().getProxy())
    }

    /**
     * What an instance fetches and sends outside its queue at init (the behavior settings, the remote config values,
     * the health check) is not tried while the proxy cannot be used, and goes out when one can be used or none is
     * set. Each later end of such a time fetches the settings and the values again; the health check goes out once.
     */
    @Test
    fun usableProxyAfterUnusable_fetchesAndSendsWhatWaited() = runCountlyTest {
        val server = testServer()
        val log = LogRecorder()
        val downloadResults = mutableListOf<RequestResult>()
        val config = TestUtils.createBaseConfig(testScheduler, server).setProxy(unusable).setLogListener(log)
            .enableRemoteConfigAutomaticTriggers().RemoteConfigRegisterGlobalCallback { result, _, _, _ -> downloadResults += result }
        val countly = Countly().init(config)
        runCurrent()
        assertEquals(emptyList(), server.received)
        assertFalse(countly.moduleHealthCheck!!.healthCheckSent)
        assertEquals(emptyList(), downloadResults)
        //the one error is the line about the text; nothing was tried and failed
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).size)
        assertEquals(emptyList(), log.lines.map { it.second }.filter { "failed" in it || "Failed" in it })

        fun fetchesAndHealthChecks() = listOf(
            server.received.count { it.params["method"] == "sc" },
            server.received.count { it.params["method"] == "rc" },
            server.received.count { "hc" in it.params },
        )
        countly.requestQueue().setProxy(null)
        runCurrent()
        assertEquals(listOf(1, 1, 1), fetchesAndHealthChecks())

        countly.requestQueue().setProxy(unusable)
        countly.requestQueue().setProxy("127.0.0.1:8118")
        runCurrent()
        assertEquals(listOf(2, 2, 1), fetchesAndHealthChecks())
        countly.halt()
    }

    /** How a download of every remote config value ends on [countly]: the result and the error its callback hears. */
    private fun TestScope.remoteConfigDownload(countly: Countly): List<Pair<RequestResult, String?>> {
        val results = mutableListOf<Pair<RequestResult, String?>>()
        countly.remoteConfig().downloadAllKeys { result, error, _, _ -> results += result to error }
        runCurrent()
        return results
    }

    /** A request outside the queue ends as it does when the server cannot be reached, here a remote config download. */
    @Test
    fun unusableProxy_failsAnImmediateRequestWithoutSending() = runCountlyTest {
        val unreachable = testServer()
        unreachable.fail("/o/sdk", IllegalStateException("the server cannot be reached"))
        val withoutAnswer = remoteConfigDownload(initCountly(unreachable))
        val server = testServer()
        val log = LogRecorder()
        val countly = initCountly(server, log) { setProxy(unusable) }

        val refused = remoteConfigDownload(countly)

        assertEquals(emptyList(), server.received)
        assertEquals(1, unreachable.received.size)
        assertEquals(1, refused.size)
        assertEquals(withoutAnswer, refused)
        val refusals = log.messages(ModuleLog.LogLevel.Debug).filter { it.contains("the proxy cannot be used, the request is not sent") }
        assertEquals(1, refusals.size, log.messages(ModuleLog.LogLevel.Debug).toString())
    }

    /**
     * A text that cannot be read may hold what its user would not share, and the SDK's log lines can be gathered
     * for the server: no line names the text, whatever was refused because of it.
     */
    @Test
    fun unusableProxy_textIsNotLogged() = runCountlyTest {
        val server = testServer()
        val log = LogRecorder()
        val countly = initCountly(server, log) { setProxy("socks5://user:secret@127.0.0.1:9050") }

        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        remoteConfigDownload(countly)
        countly.moduleConnectionTest!!.runBattery(-1)
        countly.requestQueue().setProxy("http://user:secret@127.0.0.1:8118")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(emptyList(), server.received)
        assertEquals(2, log.messages(ModuleLog.LogLevel.Error).size)
        assertEquals(emptyList(), log.lines.filter { "secret" in it.second })
    }

    @Test
    fun unusableProxy_connectionTestProbesAreNotSent() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setProxy(unusable) }

        val rows = countly.moduleConnectionTest!!.runBattery(-1)

        assertEquals(emptyList(), server.received)
        assertTrue(rows.isNotEmpty())
        for (row in rows) {
            assertFalse(row.ok, row.feature)
            assertEquals(0, row.status, row.feature)
            assertEquals(ModuleConnectionTest.errorTransport, row.error, row.feature)
        }
    }

    @Test
    fun usableProxyAfterUnusable_sendsWhatWasHeld() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setProxy(unusable) }
        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        countly.requestQueue().addDirectRequest(mapOf("k" to "second"))
        runCurrent()
        assertEquals(emptyList(), server.received)

        countly.requestQueue().setProxy("127.0.0.1:8118")
        runCurrent()

        assertEquals(listOf<String?>("first", "second"), server.received.map { it.params["k"] })
        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly))
        assertEquals("127.0.0.1:8118", countly.requestQueue().getProxy())
    }

    @Test
    fun noProxyAfterUnusable_sendsWhatWasHeld() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server) { setProxy(unusable) }
        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        runCurrent()

        countly.requestQueue().setProxy(null)
        runCurrent()

        assertEquals(listOf<String?>("first"), server.received.map { it.params["k"] })
        assertNull(countly.requestQueue().getProxy())
    }

    @Test
    fun unusableProxyWhileRunning_holdsTheQueue() = runCountlyTest {
        val server = testServer()
        val countly = initCountly(server)
        countly.requestQueue().addDirectRequest(mapOf("k" to "first"))
        runCurrent()

        countly.requestQueue().setProxy(unusable)
        countly.requestQueue().addDirectRequest(mapOf("k" to "second"))
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(listOf<String?>("first"), directRequests(server))
        assertEquals(listOf<String?>("second"), heldDirectRequests(countly))
        assertEquals(unusable, countly.requestQueue().getProxy())
    }

    @Test
    fun getProxy_returnsTheTextAsSet() = runCountlyTest {
        val countly = initCountly(testServer())
        val requestQueue = countly.requestQueue()

        for (text in listOf(" HTTP://Proxy.Example:8080/ ", "socks5://[::1]:9050", unusable, "", null)) {
            requestQueue.setProxy(text)
            assertEquals(text, requestQueue.getProxy())
        }
    }

    @Test
    fun sameProxyText_keepsTheRoute() = runCountlyTest {
        val countly = initCountly(testServer()) { setProxy("127.0.0.1:8118") }
        val route = countly.connectionQueue!!.routes.current

        countly.requestQueue().setProxy("127.0.0.1:8118")

        assertSame(route, countly.connectionQueue!!.routes.current)
    }

    /**
     * Routes, starting with the one for [proxyText] and the choice [useOnionUrl], on which every proxy setting has a
     * server of its own, kept in [servers] by the proxy of the setting. The engine of a server is closed with its
     * route, so a test sets each setting once.
     */
    private fun routesWithAServerEach(
        env: QueueTestEnvironment,
        servers: MutableMap<ProxyAddress?, TestServer>,
        proxyText: String? = null,
        useOnionUrl: Boolean = false,
    ): Routes = Routes(
        HttpClientSettings(30_000),
        { settings ->
            check(settings.proxy !in servers) { "the engine for [${settings.proxy}] was closed with its route" }
            TestServer(env.dispatcher).also { servers[settings.proxy] = it }.engine
        },
        closesEngines = true,
        proxyText,
        useOnionUrl,
        env.log,
    )

    /**
     * The first request waits for its answer on the route without a proxy while the proxy is set. It ends as it
     * would have, and the second request goes out on the route of the proxy.
     */
    @Test
    fun proxyChange_requestOnItsWayFinishes_nextTakesTheRoute() {
        val env = QueueTestEnvironment()
        runTest(env.dispatcher) {
            val servers = LinkedHashMap<ProxyAddress?, TestServer>()
            val routes = routesWithAServerEach(env, servers)
            val queue = env.queue(routes)
            val answerTheFirst = CompletableDeferred<Unit>()
            val withoutProxy = servers.getValue(null)
            withoutProxy.onRequest = { answerTheFirst.await() }
            queue.addRequestToQueue("k=first", false, null)
            queue.addRequestToQueue("k=second", false, null)

            queue.tick()
            runCurrent()
            assertEquals(listOf<String?>("first"), withoutProxy.received.map { it.params["k"] })

            queue.setProxy("socks5://127.0.0.1:9050", false)
            runCurrent()
            assertEquals(2, env.store.getRequests().size)

            answerTheFirst.complete(Unit)
            runCurrent()

            assertEquals(listOf<String?>("first"), withoutProxy.received.map { it.params["k"] })
            assertEquals(listOf<String?>("second"), servers.getValue(socks).received.map { it.params["k"] })
            assertEquals(emptyList(), env.store.getRequests().toList())
            routes.close()
            env.close()
        }
    }

    /**
     * The first request waits for its answer while the proxy is set to a text that cannot be read. It ends as it
     * would have; the second request stays stored, and the callback waiting for it hears nothing.
     */
    @Test
    fun unusableProxyWhileARequestIsOnItsWay_holdsTheNext() {
        val env = QueueTestEnvironment()
        runTest(env.dispatcher) {
            val queue = env.queue()
            val answerTheFirst = CompletableDeferred<Unit>()
            env.server.onRequest = { answerTheFirst.await() }
            var callbackRuns = 0
            val callback = object : InternalRequestCallback {
                override fun onRequestCompleted(response: String?, success: Boolean) {
                    callbackRuns++
                }
            }
            queue.addRequestToQueue("k=first", false, null)
            queue.addRequestToQueue("k=second", false, callback)
            queue.tick()
            runCurrent()

            queue.setProxy(unusable, false)
            answerTheFirst.complete(Unit)
            runCurrent()

            assertEquals(listOf<String?>("first"), env.server.received.map { it.params["k"] })
            assertEquals(listOf<String?>("second"), env.storedParams().map { it["k"] })
            assertEquals(0, callbackRuns)
            env.close()
        }
    }

    /**
     * A probe is sent on the route its URL was made for. When the proxy changed since, the client of that route is
     * closed: the probe reaches the server of neither route, so an onion URL made for the proxy it was chosen
     * with never leaves on another way.
     */
    @Test
    fun probeMadeBeforeAProxyChange_isSentOnNoOtherRoute() {
        val env = QueueTestEnvironment()
        runTest(env.dispatcher) {
            val servers = LinkedHashMap<ProxyAddress?, TestServer>()
            val routes = routesWithAServerEach(env, servers, "socks5://127.0.0.1:9050", useOnionUrl = true)
            val queue = env.queue(routes)
            val processor = queue.createConnectionProcessor()
            val route = processor.routeInForce()
            val url = route.urlToSendTo(QueueTestEnvironment.SERVER_URL, "http://serveronionaddress.onion") + "/o/ping"
            assertEquals("http://serveronionaddress.onion/o/ping", url)

            queue.setProxy(null, false)
            val failure = runCatching { processor.probe(url, 1_000, withCustomHeaders = true, route) {} }.exceptionOrNull()

            assertEquals(emptyList(), servers.getValue(null).received)
            assertEquals(emptyList(), servers.getValue(socks).received)
            assertIs<IllegalStateException>(failure)
            assertFalse(failure is CancellationException, failure.toString())
            routes.close()
            env.close()
        }
    }

    /**
     * A request built for one route is sent with the client of that route. When the proxy changed before it was
     * sent, that client is closed: the request reaches the server of neither route, and fails as a request that
     * could not be sent does, not as a cancelled one, which would end the work that waits for its answer.
     */
    @Test
    fun requestBuiltBeforeAProxyChange_isSentOnNoOtherRoute() {
        val env = QueueTestEnvironment()
        runTest(env.dispatcher) {
            val servers = LinkedHashMap<ProxyAddress?, TestServer>()
            val routes = routesWithAServerEach(env, servers)
            val queue = env.queue(routes)
            val processor = queue.createConnectionProcessor()
            val request = processor.buildServerRequest("k=first", null)

            queue.setProxy("socks5://127.0.0.1:9050", false)
            val failure = runCatching { processor.send(request) }.exceptionOrNull()

            assertEquals(emptyList(), servers.getValue(null).received)
            assertEquals(emptyList(), servers.getValue(socks).received)
            assertIs<IllegalStateException>(failure)
            assertFalse(failure is CancellationException, failure.toString())
            assertTrue(failure.message!!.startsWith("the client refused the request, ["), failure.toString())
            routes.close()
            env.close()
        }
    }
}
