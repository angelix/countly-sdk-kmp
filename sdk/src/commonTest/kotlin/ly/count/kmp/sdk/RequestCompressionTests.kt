// Tests for request compression in the transport: with compression active, a POST body between 1 KB
// and 1 MB goes gzip-compressed to the endpoint with "content_encoding=gzip", and a compressed request
// the server does not accept stops compression. Ported from the transport cases of the Countly Android
// SDK's RequestCompressionTests; the cases about the server's behavior settings answer run with them.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RequestCompressionTests {
    private val server = TestServer()
    private val httpClient = createHttpClient(server.engine, HttpClientSettings(30_000))
    private val log = ModuleLog()
    private val store = CountlyStore(InMemoryKeyValueStorage(), log)
    private val configProvider = DefaultsConfigurationProvider().apply { requestCompressionEnabled = true }
    private val requestInfo = FixedRequestInfoProvider(httpPostForced = true)

    private fun processor(): ConnectionProcessor =
        ConnectionProcessor("http://server", store, FixedDeviceIdProvider("123"), configProvider, requestInfo, httpClient, null, log, HealthCheckCounter(store, log), {}, RequestCallbacks())

    @AfterTest
    fun tearDown() {
        httpClient.close()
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

    /** Sends a 2 KB request through the SDK's immediate request path and waits until its answer was handled. */
    private suspend fun TestScope.sendImmediateRequest(endpoint: String, marker: String) {
        val answered = CompletableDeferred<JSONObject?>()
        val data = "app_key=k&marker=$marker&payload=$BIG_VALUE"
        ImmediateRequestMaker(backgroundScope).doWork(data, endpoint, processor(), false, true, { answered.complete(it) }, log)
        answered.await()
    }

    private companion object {
        val BIG_VALUE = "a".repeat(2000)
    }
}
