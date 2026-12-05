// Tests for the immediate requests, which the SDK sends outside the queue because it needs their answer:
// what reaches the callback for each kind of answer, the delayed and serial modes, and the preflight
// check that a URL can be reached.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImmediateRequestMakerTests {
    private val server = TestServer()
    private val httpClient = createHttpClient(server.engine, HttpClientSettings(30_000))
    private val logLock = SynchronizedObject()
    private val logLines = mutableListOf<Pair<ModuleLog.LogLevel, String>>()
    private val log = ModuleLog().apply { SetListener { message, level -> synchronized(logLock) { logLines += level to message } } }
    private val store = CountlyStore(InMemoryKeyValueStorage(), log)
    private val requestInfo = FixedRequestInfoProvider(requestSalt = "salt")

    private fun processor(headers: Map<String, String>? = null): ConnectionProcessor =
        ConnectionProcessor("http://server", store, FixedDeviceIdProvider("123"), DefaultsConfigurationProvider(), requestInfo, httpClient, headers, log, HealthCheckCounter(store, log), {}, RequestCallbacks())

    @AfterTest
    fun tearDown() {
        httpClient.close()
    }

    /** Makes an immediate request and returns what its callback received. */
    private suspend fun TestScope.immediate(
        requestData: String = "a=1",
        endpoint: String? = "/o/sdk",
        delayed: Boolean = false,
        networkingEnabled: Boolean = true,
    ): JSONObject? {
        val answer = CompletableDeferred<JSONObject?>()
        ImmediateRequestMaker(backgroundScope).doWork(requestData, endpoint, processor(), delayed, networkingEnabled, { answer.complete(it) }, log)
        return answer.await()
    }

    @Test
    fun jsonObjectAnswer_reachesTheCallback() = runTest {
        server.respond("/o/sdk", body = """{"a":1}""")

        val answer = immediate("method=fetch")

        assertEquals(1, answer?.getInt("a"))
        val request = server.received.single()
        assertEquals("/o/sdk", request.path)
        assertEquals("method=fetch&checksum256=" + UtilsNetworking.sha256Hash("method=fetchsalt", log), request.query)
    }

    /** An array answer reaches the callback inside an object, under "jsonArray". */
    @Test
    fun jsonArrayAnswer_isWrappedInAnObject() = runTest {
        server.respond("/o/sdk", body = """[1,{"b":2}]""")

        val answer = immediate()

        assertEquals("""{"jsonArray":[1,{"b":2}]}""", answer.toString())
    }

    /** Without an endpoint, the request goes to "/i". */
    @Test
    fun noEndpoint_goesToTheIngestionEndpoint() = runTest {
        immediate(endpoint = null)
        assertEquals("/i", server.received.single().path)
    }

    @Test
    fun answersThatAreNotAnObjectOrArray_giveNull() = runTest {
        for (body in listOf("", "   ", "<html></html>", "12")) {
            server.respond("/o/sdk", body = body)
            assertNull(immediate(), body)
        }
    }

    @Test
    fun errorAnswer_givesNull() = runTest {
        server.respond("/o/sdk", status = 404, body = """{"result":"Not found"}""")
        assertNull(immediate())
        server.respond("/o/sdk", status = 500, body = "")
        assertNull(immediate())
    }

    @Test
    fun networkError_givesNull() = runTest {
        server.fail("/o/sdk", IOException("no route"))
        assertNull(immediate())
        assertTrue(logLines.any { (level, line) -> level == ModuleLog.LogLevel.Debug && line.startsWith("[ImmediateRequestMaker] Received exception while making a immediate server request, [") && line.endsWith("IOException: no route]") })
    }

    @Test
    fun networkingDisabled_givesNullWithoutARequest() = runTest {
        assertNull(immediate(networkingEnabled = false))
        assertTrue(server.received.isEmpty())
    }

    /** A delayed request waits half a second before it is sent. */
    @Test
    fun delayedRequest_waitsHalfASecond() = runTest {
        var sentAtMs = -1L
        server.onRequest = { sentAtMs = testScheduler.currentTime }

        assertNotNull(immediate(delayed = true))

        assertEquals(500L, sentAtMs)
    }

    /** Immediate requests run side by side, unless the SDK was set to run them one after another. */
    @Test
    fun requestsRunSideBySide() = runTest {
        val bothArrived = CompletableDeferred<Unit>()
        server.onRequest = {
            if (server.received.size == 2) bothArrived.complete(Unit)
            withTimeout(10_000) { bothArrived.await() }
        }
        val answers = List(2) { CompletableDeferred<JSONObject?>() }

        answers.forEach { answer -> ImmediateRequestMaker(backgroundScope).doWork("a=1", "/o/sdk", processor(), false, true, { answer.complete(it) }, log) }

        answers.forEach { assertNotNull(it.await()) }
    }

    @Test
    fun serialRequests_runOneAfterAnother() = runTest {
        val serial = Mutex()
        var inFlight = 0
        var mostInFlight = 0
        server.onRequest = {
            mostInFlight = maxOf(mostInFlight, ++inFlight)
            delay(20)
            inFlight--
        }
        val answers = List(3) { CompletableDeferred<JSONObject?>() }

        answers.forEach { answer -> ImmediateRequestMaker(backgroundScope, serial).doWork("a=1", "/o/sdk", processor(), false, true, { answer.complete(it) }, log) }

        answers.forEach { assertNotNull(it.await()) }
        assertEquals(3, server.received.size)
        assertEquals(1, mostInFlight)
        assertTrue(logLines.contains(ModuleLog.LogLevel.Debug to "[ImmediateRequestMaker] Using serial executor"))
    }

    /** Makes a preflight request and returns what its callback received. */
    private suspend fun TestScope.preflight(url: String, headers: Map<String, String>? = null): JSONObject? {
        val answer = CompletableDeferred<JSONObject?>()
        PreflightRequestMaker(backgroundScope).doWork(url, null, processor(headers), false, true, { answer.complete(it) }, log)
        return answer.await()
    }

    /** A preflight check asks for the URL's head with the custom headers, and passes when the answer is a success or a redirect. */
    @Test
    fun preflight_successOrRedirect_passes() = runTest {
        server.respond("/feedback", status = 200, body = "")
        server.respond("/feedback", status = 300, body = "")

        assertEquals("{}", preflight("http://server/feedback?widget_id=1", mapOf("h" to "v")).toString())
        assertEquals("{}", preflight("http://server/feedback?widget_id=1").toString())

        val request = server.received.first()
        assertEquals("HEAD", request.method)
        assertEquals("widget_id=1", request.query)
        assertEquals("v", request.headers["h"])
    }

    /** A preflight check follows a redirect and judges the answer at its end. */
    @Test
    fun preflight_followsRedirects() = runTest {
        server.respond("/moved", status = 302, body = "", headers = mapOf("Location" to "http://server/feedback"))
        server.respond("/feedback", status = 404, body = "")

        assertNull(preflight("http://server/moved"))

        assertEquals(listOf("HEAD /moved", "HEAD /feedback"), server.received.map { it.method + " " + it.path })
    }

    @Test
    fun preflight_clientOrServerError_fails() = runTest {
        server.respond("/feedback", status = 404, body = "")
        assertNull(preflight("http://server/feedback"))
        server.respond("/feedback", status = 503, body = "")
        assertNull(preflight("http://server/feedback"))
    }

    @Test
    fun preflight_networkError_fails() = runTest {
        server.fail("/feedback", IOException("no route"))

        assertNull(preflight("http://server/feedback"))

        assertTrue(logLines.any { it.first == ModuleLog.LogLevel.Error && it.second.startsWith("[PreflightRequestMaker] doPreflightRequest, Received exception while making a immediate server request") })
    }
}
