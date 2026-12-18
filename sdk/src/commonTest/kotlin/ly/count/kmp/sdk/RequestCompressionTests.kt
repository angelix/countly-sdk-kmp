// Tests for request compression: the settings request asks for "gzip" when compression is enabled, a
// settings answer with "gzip": true turns compression on for that server, a POST body between 1 KB and
// 1 MB then goes gzip-compressed to the endpoint with "content_encoding=gzip", and a compressed request
// the server does not accept stops compression until the next "gzip": true answer. Ported from the
// Countly Android SDK's RequestCompressionTests: the transport cases on a processor alone, the settings
// answer cases on an initialised instance.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RequestCompressionTests {
    private val server = TestServer()
    private val routes = routesTo(server.engine)
    private val log = ModuleLog()
    private val store = CountlyStore(InMemoryKeyValueStorage(), log)
    private val configProvider = DefaultsConfigurationProvider().apply { requestCompressionEnabled = true }
    private val requestInfo = FixedRequestInfoProvider(httpPostForced = true)

    private fun processor(): ConnectionProcessor =
        ConnectionProcessor("http://server", store, FixedDeviceIdProvider("123"), configProvider, requestInfo, routes, null, log, HealthCheckCounter(store, log), {}, RequestCallbacks())

    @AfterTest
    fun tearDown() {
        routes.close()
    }

    /** Without compression active, a big request goes plain. */
    @Test
    fun compressionOff_requestsArePlain() = runTest {
        configProvider.requestCompressionEnabled = false
        store.addRequest("marker=big_plain&payload=$BIG_VALUE", false)

        processor().run()

        val request = server.received.single()
        assertEquals("/i", request.path)
        assertEquals("", request.query)
        assertFalse(request.gzipped)
        assertEquals(BIG_VALUE, request.params["payload"])
    }

    /**
     * With compression active, a request body of at least 1 KB goes to "/i?content_encoding=gzip" as gzip, smaller
     * than the plain body, which it decodes to.
     */
    @Test
    fun compressionOn_bigRequestIsCompressed() = runTest {
        val data = "app_key=k&marker=big_compressed&payload=$BIG_VALUE"
        store.addRequest(data, false)

        processor().run()

        val request = server.received.single()
        assertEquals("/i", request.path)
        assertEquals("content_encoding=gzip", request.query)
        assertTrue(request.gzipped)
        assertEquals(0x1f.toByte(), request.body[0])
        assertEquals(0x8b.toByte(), request.body[1])
        val plain = gunzip(request.body).decodeToString()
        assertTrue(request.body.size < plain.length)
        assertEquals("$data&rr=0&checksum256=" + UtilsNetworking.sha256Hash("$data&rr=0null", log), plain)
        assertEquals("application/x-www-form-urlencoded", request.headers["Content-Type"])
        assertEquals(BIG_VALUE, request.params["payload"])
        assertTrue(store.getRequests().isEmpty())
    }

    /** A request body under 1 KB goes plain while compression is active. */
    @Test
    fun compressionOn_smallRequestStaysPlain() = runTest {
        store.addRequest("marker=small_plain&payload=x", false)

        processor().run()

        val request = server.received.single()
        assertEquals("", request.query)
        assertFalse(request.gzipped)
    }

    /** A GET request is never compressed, as it has no body. */
    @Test
    fun compressionOn_getRequestStaysPlain() = runTest {
        requestInfo.httpPostForced = false
        store.addRequest("marker=get&payload=" + "a".repeat(1500), false)

        processor().run()

        val request = server.received.single()
        assertEquals("GET", request.method)
        assertFalse(request.gzipped)
    }

    /**
     * A request body over 1 MB goes plain, because the server refuses a larger compressed body, and compression
     * stays on for the requests after it.
     */
    @Test
    fun compressionOn_bodyOverOneMegabyteStaysPlain_compressionStaysOn() = runTest {
        store.addRequest("marker=huge_plain&payload=" + "a".repeat(UtilsNetworking.REQUEST_COMPRESSION_MAX_BYTES), false)
        store.addRequest("marker=big_after_huge&payload=$BIG_VALUE", false)

        processor().run()

        val (huge, big) = server.received
        assertFalse(huge.gzipped)
        assertTrue(huge.body.size > UtilsNetworking.REQUEST_COMPRESSION_MAX_BYTES)
        assertTrue(configProvider.requestCompressionEnabled)
        assertTrue(big.gzipped)
    }

    /**
     * A compressed request the server refuses keeps its place in the queue, compression stops, and the retry and
     * later requests go plain.
     */
    @Test
    fun compressedRequestRefused_retryAndLaterRequestsArePlain() = runTest {
        server.respond("/i", status = 400, body = "<html>refused</html>")
        server.respond("/i")
        store.addRequest("marker=big_refused&payload=$BIG_VALUE", false)

        processor().run()

        assertTrue(server.received.single().gzipped)
        assertFalse(configProvider.requestCompressionEnabled)
        assertEquals(1, store.getRequests().size)

        store.addRequest("marker=big_after_refusal&payload=$BIG_VALUE", false)
        processor().run()

        assertEquals(listOf("big_refused", "big_after_refusal"), server.received.drop(1).map { it.params["marker"] })
        assertTrue(server.received.drop(1).none { it.gzipped })
        assertTrue(store.getRequests().isEmpty())
    }

    /** A plain request the server refuses leaves compression on. */
    @Test
    fun plainRequestRefused_compressionStaysOn() = runTest {
        server.respond("/i", status = 400, body = "<html>refused</html>")
        store.addRequest("marker=small_refused", false)

        processor().run()

        assertFalse(server.received.single().gzipped)
        assertTrue(configProvider.requestCompressionEnabled)
    }

    /** A compressed immediate request answered with JSON leaves compression on. */
    @Test
    fun compressedImmediateRequestAnsweredWithJson_compressionStaysOn() = runTest {
        server.respond("/o/sdk", body = """{"a":1}""")

        sendImmediateRequest("/o/sdk", "immediate_json")

        val request = server.received.single()
        assertEquals("/o/sdk", request.path)
        assertEquals("content_encoding=gzip", request.query)
        assertTrue(request.gzipped)
        assertTrue(configProvider.requestCompressionEnabled)
    }

    /** A compressed immediate request answered with a page that is not JSON was not accepted: compression stops. */
    @Test
    fun compressedImmediateRequestAnsweredWithPage_stopsCompression() = runTest {
        server.respond("/o/sdk", body = "<html>page</html>")

        sendImmediateRequest("/o/sdk", "immediate_page")

        assertTrue(server.received.single().gzipped)
        assertFalse(configProvider.requestCompressionEnabled)
    }

    /** A compressed immediate request answered with an empty body was not accepted: compression stops. */
    @Test
    fun compressedImmediateRequestAnsweredWithNothing_stopsCompression() = runTest {
        server.respond("/o/sdk", body = "")

        sendImmediateRequest("/o/sdk", "immediate_empty")

        assertTrue(server.received.single().gzipped)
        assertFalse(configProvider.requestCompressionEnabled)
    }

    /** A compressed immediate request answered with an error code was not accepted: compression stops. */
    @Test
    fun compressedImmediateRequestAnsweredWithError_stopsCompression() = runTest {
        server.respond("/o/sdk", status = 415, body = """{"result":"Unsupported"}""")

        sendImmediateRequest("/o/sdk", "immediate_error")

        assertTrue(server.received.single().gzipped)
        assertFalse(configProvider.requestCompressionEnabled)
    }

    /** A request whose URL already has a query goes plain, because the marker has to be the only query of the URL. */
    @Test
    fun requestToUrlWithQuery_staysPlain() = runTest {
        sendImmediateRequest("/o/sdk?method=test", "immediate_with_query")

        val request = server.received.single()
        assertEquals("/o/sdk", request.path)
        assertEquals("method=test", request.query)
        assertFalse(request.gzipped)
        assertTrue(ConnectionProcessor.canCarryCompressionMarker("https://a.count.ly/o/sdk"))
        assertFalse(ConnectionProcessor.canCarryCompressionMarker("https://a.count.ly/o/sdk?method=rc"))
    }

    /**
     * Without "enableRequestCompression" the settings request does not ask for gzip and a big request goes plain,
     * even to a server that reads gzip.
     */
    @Test
    fun compressionOff_settingsRequestDoesNotAskAndRequestsArePlain() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val countly = Countly().init(countlyConfig(server))
        runCurrent()

        addDirectRequest(countly, "big_plain", BIG_VALUE)

        assertNull(server.settingsRequests().single().params["gzip"])
        val request = server.received.single { it.params["marker"] == "big_plain" }
        assertEquals("/i", request.path)
        assertFalse(request.gzipped)
        assertFalse(countly.moduleConfiguration!!.getRequestCompressionEnabled())
        assertNull(countly.moduleConfiguration!!.gzipAcceptingServerUrl)
        countly.halt()
    }

    /**
     * With compression on and a server that answers "gzip": true, a request body of at least 1 KB goes to
     * "/i?content_encoding=gzip" as gzip, which decodes to the plain body.
     */
    @Test
    fun compressionOn_serverReadsGzip_bigRequestIsCompressed() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val countly = Countly().init(countlyConfig(server).enableRequestCompression())
        runCurrent()
        assertEquals("1", server.settingsRequests().single().params["gzip"])
        assertTrue(countly.moduleConfiguration!!.getRequestCompressionEnabled())

        addDirectRequest(countly, "big_compressed", BIG_VALUE)

        val request = server.received.single { it.params["marker"] == "big_compressed" }
        assertEquals("/i", request.path)
        assertEquals("content_encoding=gzip", request.query)
        assertTrue(request.gzipped)
        assertEquals("application/x-www-form-urlencoded", request.headers["Content-Type"])
        assertEquals(TestUtils.commonAppKey, request.params["app_key"])
        assertEquals(BIG_VALUE, request.params["payload"])
        assertTrue(countly.countlyStore!!.getRequests().isEmpty())
        countly.halt()
    }

    /**
     * The onion URL names the server of the server URL, so what that server said about reading gzip holds on both: a
     * proxy change leaves the grant, and a big request to the onion URL goes compressed.
     */
    @Test
    fun compressionOn_proxyChangeKeepsTheGrant_alsoOnTheOnionUrl() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val countly = Countly().init(countlyConfig(server).enableRequestCompression().setServerURLOnion("http://sdktestonionaddress.onion"))
        runCurrent()
        assertTrue(countly.moduleConfiguration!!.getRequestCompressionEnabled())

        countly.requestQueue().setProxy("socks5://127.0.0.1:9050", useOnionUrl = true)
        runCurrent()
        addDirectRequest(countly, "big_through_socks", BIG_VALUE)

        assertTrue(countly.moduleConfiguration!!.getRequestCompressionEnabled())
        assertEquals(1, server.settingsRequests().size)
        val request = server.received.single { it.params["marker"] == "big_through_socks" }
        assertEquals("http://sdktestonionaddress.onion", request.server)
        assertEquals("content_encoding=gzip", request.query)
        assertTrue(request.gzipped)
        countly.halt()
    }

    /** A server whose settings answer has no "gzip" key gets plain requests, so servers that do not read gzip keep working. */
    @Test
    fun compressionOn_serverDoesNotSayGzip_requestsArePlain() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = false)
        val countly = Countly().init(countlyConfig(server).enableRequestCompression())
        runCurrent()
        assertEquals("1", server.settingsRequests().single().params["gzip"])

        addDirectRequest(countly, "big_server_without_gzip", BIG_VALUE)

        val request = server.received.single { it.params["marker"] == "big_server_without_gzip" }
        assertEquals("/i", request.path)
        assertFalse(request.gzipped)
        assertFalse(countly.moduleConfiguration!!.getRequestCompressionEnabled())
        countly.halt()
    }

    /**
     * After a refusal stopped compression, a settings answer without "gzip" leaves it stopped, and the next one with
     * "gzip": true turns it on again.
     */
    @Test
    fun compressedRequestRefused_nextGzipAnswerTurnsCompressionOnAgain() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val config = countlyConfig(server).enableRequestCompression()
        val countly = Countly().init(config)
        runCurrent()
        //queued once init's health check was answered, so the refusal reaches the queue's request
        server.respond("/i", status = 400, body = """{"result":"Missing parameter \"app_key\" or \"device_id\""}""")
        server.respond("/i")
        val configuration = countly.moduleConfiguration!!
        assertTrue(configuration.getRequestCompressionEnabled())

        addDirectRequest(countly, "big_refused", BIG_VALUE)
        assertTrue(server.received.single { it.params["marker"] == "big_refused" }.gzipped)
        assertTrue(configuration.requestCompressionBlocked)
        assertFalse(configuration.getRequestCompressionEnabled())

        server.answerSettings(readsGzip = false)
        configuration.fetchConfigFromServer(config)
        runCurrent()
        assertNull(configuration.gzipAcceptingServerUrl)
        assertTrue(configuration.requestCompressionBlocked)

        server.answerSettings(readsGzip = true)
        configuration.fetchConfigFromServer(config)
        runCurrent()
        assertTrue(configuration.getRequestCompressionEnabled())
        assertFalse(configuration.requestCompressionBlocked)

        addDirectRequest(countly, "big_after_the_gzip_answer", BIG_VALUE)
        assertTrue(server.received.single { it.params["marker"] == "big_after_the_gzip_answer" }.gzipped)
        countly.halt()
    }

    /** The "gzip" answer is read live and never stored with the behavior settings. */
    @Test
    fun gzipAnswer_isNotStored() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val countly = Countly().init(countlyConfig(server).enableRequestCompression())
        runCurrent()
        assertTrue(countly.moduleConfiguration!!.getRequestCompressionEnabled())

        val stored = countly.countlyStore!!.getServerConfig()
        assertNotNull(stored)
        assertFalse(JSONObject(stored).has("gzip"), stored)
        countly.halt()
    }

    /** After the server URL changes, requests go plain until the new server says it reads gzip. */
    @Test
    fun serverUrlChange_newServerWithoutGzipGetsPlainRequests() = runCountlyTest {
        val server = schedulerServer()
        server.answerSettings(readsGzip = true)
        val countly = Countly().init(countlyConfig(server).enableRequestCompression())
        runCurrent()
        assertTrue(countly.moduleConfiguration!!.getRequestCompressionEnabled())

        server.answerSettings(readsGzip = false)
        countly.requestQueue().changeServerUrl(SERVER_B)
        assertFalse(countly.moduleConfiguration!!.getRequestCompressionEnabled())
        addDirectRequest(countly, "big_server_b", BIG_VALUE)

        assertEquals("1", server.settingsRequests().single { it.server == SERVER_B }.params["gzip"])
        assertFalse(countly.moduleConfiguration!!.getRequestCompressionEnabled())
        val request = server.received.single { it.params["marker"] == "big_server_b" }
        assertEquals(SERVER_B, request.server)
        assertEquals("/i", request.path)
        assertFalse(request.gzipped)
        countly.halt()
    }

    /** Only "gzip": true turns compression on, and the key is removed from the answer it was read from. */
    @Test
    fun extractGzipFlag_onlyTrueCounts() {
        val on = JSONObject("""{"v":2,"t":1,"c":{},"gzip":true}""")
        assertTrue(ModuleConfiguration.extractGzipFlag(on))
        assertFalse(on.has("gzip"))

        assertFalse(ModuleConfiguration.extractGzipFlag(JSONObject("""{"gzip":"true"}""")))
        assertFalse(ModuleConfiguration.extractGzipFlag(JSONObject("""{"gzip":1}""")))
        assertFalse(ModuleConfiguration.extractGzipFlag(JSONObject("""{"gzip":false}""")))
        assertFalse(ModuleConfiguration.extractGzipFlag(JSONObject("""{"v":2}""")))
        assertFalse(ModuleConfiguration.extractGzipFlag(null))
    }

    /** A server answering on the test scheduler, for the cases that run on an initialised instance. */
    private fun TestScope.schedulerServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** A config whose requests reach [server] as POST, with sessions left to the app. */
    private fun TestScope.countlyConfig(server: TestServer): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler, server).setHttpPostForced(true).enableManualSessionControl()

    /** Answers the settings requests with empty settings, which say that the server reads gzip when [readsGzip]. */
    private fun TestServer.answerSettings(readsGzip: Boolean) {
        val settings = ServerConfigBuilder()
        if (readsGzip) {
            settings.topLevelKey(ModuleConfiguration.keyRGzip, true)
        }
        respond("/o/sdk", body = settings.build())
    }

    private fun TestServer.settingsRequests(): List<ReceivedRequest> = received.filter { it.params["method"] == "sc" }

    /** Queues a direct request that carries [marker] and [payload], and lets the queue send it. */
    private fun TestScope.addDirectRequest(countly: Countly, marker: String, payload: String) {
        countly.requestQueue().addDirectRequest(mapOf("marker" to marker, "payload" to payload))
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()
    }

    /** Sends a 2 KB request through the SDK's immediate request path and waits until its answer was handled. */
    private suspend fun TestScope.sendImmediateRequest(endpoint: String, marker: String) {
        val answered = CompletableDeferred<JSONObject?>()
        val data = "app_key=k&marker=$marker&payload=$BIG_VALUE"
        ImmediateRequestMaker(backgroundScope).doWork(data, endpoint, processor(), false, true, { answered.complete(it) }, log)
        answered.await()
    }

    private companion object {
        val BIG_VALUE = "a".repeat(2000)
        const val SERVER_B = "https://b.count.ly"
    }
}
