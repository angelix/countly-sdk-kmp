// Tests for the request queue when the HTTP call itself fails: an I/O error, a timeout, an unknown host
// or any other error is a failed connection that leaves the request queued for the next try, while the
// cancellation of the sending coroutine is passed on.
package ly.count.kmp.sdk

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.util.network.UnresolvedAddressException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NetworkFailureTests {
    private val server = TestServer()
    private val httpClient = createHttpClient(server.engine, HttpClientSettings(30_000))
    private val log = ModuleLog()
    private val store = CountlyStore(InMemoryKeyValueStorage(), log)
    private val results = mutableListOf<Pair<String?, Boolean>>()
    private val callbacks = mutableMapOf<String, InternalRequestCallback>(
        "first" to object : InternalRequestCallback {
            override fun onRequestCompleted(response: String?, success: Boolean) {
                results += response to success
            }
        },
    )

    private fun processor(): ConnectionProcessor =
        ConnectionProcessor("http://server", store, FixedDeviceIdProvider("123"), DefaultsConfigurationProvider(), FixedRequestInfoProvider(), httpClient, null, log, HealthCheckCounter(store, log), {}, callbacks)

    @AfterTest
    fun tearDown() {
        httpClient.close()
    }

    /** Runs the queue of two requests against a server that fails with [error], and checks that nothing was lost or skipped. */
    private suspend fun assertFailedConnection(error: Throwable) {
        server.fail("/i", error)
        store.addRequest("a=1&callback_id=first", false)
        store.addRequest("b=2", false)

        processor().run()

        assertEquals(1, server.received.size)
        assertEquals(listOf("a=1&callback_id=first", "b=2"), store.getRequests().toList())
        assertEquals(listOf<Pair<String?, Boolean>>(error.message to false), results)
    }

    @Test
    fun ioErrorIsFailedConnection() = runTest {
        assertFailedConnection(IOException("x"))
    }

    @Test
    fun timeoutIsFailedConnection() = runTest {
        assertFailedConnection(HttpRequestTimeoutException("http://server/i", 30_000L))
    }

    @Test
    fun unresolvedHostIsFailedConnection() = runTest {
        assertFailedConnection(UnresolvedAddressException())
    }

    @Test
    fun unknownThrowableIsFailedConnection() = runTest {
        assertFailedConnection(IllegalStateException("x"))
    }

    @Test
    fun cancellationPropagates() = runTest {
        server.fail("/i", CancellationException("stopped"))
        store.addRequest("a=1", false)

        val thrown = assertFailsWith<CancellationException> { processor().run() }

        assertEquals("stopped", thrown.message)
        assertEquals(listOf("a=1"), store.getRequests().toList())
    }
}
