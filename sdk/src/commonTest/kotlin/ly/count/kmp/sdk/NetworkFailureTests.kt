// Tests for the request queue when the HTTP call itself fails: an I/O error, a timeout, an unknown host
// or any other error is a failed connection that leaves the request queued for the next try, while the
// cancellation of the sending coroutine is passed on. A cancellation that is not the sending coroutine's own,
// as a closed client refuses a request with, is a failed connection too.
package ly.count.kmp.sdk

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.util.network.UnresolvedAddressException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class NetworkFailureTests {
    private val server = TestServer()
    private val routes = routesTo(server.engine)
    private val log = ModuleLog()
    private val store = CountlyStore(InMemoryKeyValueStorage(), log)
    private val results = mutableListOf<Pair<String?, Boolean>>()
    private val callbacks = RequestCallbacks().apply {
        this["first"] = object : InternalRequestCallback {
            override fun onRequestCompleted(response: String?, success: Boolean) {
                results += response to success
            }
        }
    }

    private fun processor(): ConnectionProcessor =
        ConnectionProcessor("http://server", store, FixedDeviceIdProvider("123"), DefaultsConfigurationProvider(), FixedRequestInfoProvider(), routes, null, log, HealthCheckCounter(store, log), {}, callbacks)

    @AfterTest
    fun tearDown() {
        routes.close()
    }

    /**
     * Runs the queue of two requests against a server that fails with [error], and checks that nothing was lost or
     * skipped and that the callback of the first request heard [heard], the message of the error unless given.
     */
    private suspend fun assertFailedConnection(error: Throwable, heard: String? = error.message) {
        server.fail("/i", error)
        store.addRequest("a=1&callback_id=first", false)
        store.addRequest("b=2", false)

        processor().run()

        assertEquals(1, server.received.size)
        assertEquals(listOf("a=1&callback_id=first", "b=2"), store.getRequests().toList())
        assertEquals(listOf<Pair<String?, Boolean>>(heard to false), results)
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

    /** The processor's coroutine is cancelled while its request waits for the answer. */
    @Test
    fun cancellationPropagates() = runTest {
        val waitsForTheAnswer = CompletableDeferred<Unit>()
        server.onRequest = {
            waitsForTheAnswer.complete(Unit)
            awaitCancellation()
        }
        store.addRequest("a=1", false)
        var thrown: Throwable? = null

        val running = launch {
            try {
                processor().run()
            } catch (e: Throwable) {
                thrown = e
                throw e
            }
        }
        waitsForTheAnswer.await()
        running.cancel(CancellationException("stopped"))
        running.join()

        assertEquals("stopped", assertIs<CancellationException>(thrown).message)
        assertEquals(listOf("a=1"), store.getRequests().toList())
    }

    /** The client ends the request with a cancellation while the processor's coroutine goes on. */
    @Test
    fun cancellationOfAnotherJobIsFailedConnection() = runTest {
        assertFailedConnection(CancellationException("refused"), heard = "the client refused the request, [refused]")
    }
}
