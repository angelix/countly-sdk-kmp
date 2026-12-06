// Tests for the callbacks a request waits on, from the request queue through its processor: each request's callback
// hears how its request ended, once, a request whose callback is missing is sent as any other, and a request the
// connection fails stays queued. Ported from the Countly Android SDK's InternalRequestCallbackTests onto a real queue,
// store and stand-in server, where upstream mocks the store and the connection. Its cases for a single success or
// failure, for an old request and an app crawler's are ConnectionProcessorTests', and its cases for the actions run
// when the queue is empty are ConnectionQueueIntegrationTests'.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InternalRequestCallbackTests {
    private val env = QueueTestEnvironment()

    @AfterTest
    fun tearDown() {
        env.close()
    }

    /** A callback that records each result it hears. */
    private class RecordingCallback : InternalRequestCallback {
        val results = mutableListOf<Pair<String?, Boolean>>()

        override fun onRequestCompleted(response: String?, success: Boolean) {
            results += response to success
        }
    }

    /** Has [queue] send what it holds, until its processor stops. */
    private fun TestScope.send(queue: ConnectionQueue) {
        queue.tick()
        advanceUntilIdle()
    }

    /** Three requests sent in one run each tell their own callback of their success. */
    @Test
    fun integration_multipleSuccessfulRequests_allCallbacksInvoked() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callbacks = List(3) { RecordingCallback() }
        callbacks.forEachIndexed { index, callback -> queue.addRequestToQueue("app_key=test&device_id=123&n=$index", false, callback) }

        send(queue)

        assertEquals(listOf("0", "1", "2"), env.server.received.map { it.params["n"] })
        for (callback in callbacks) {
            assertEquals(listOf<Pair<String?, Boolean>>(null to true), callback.results)
        }
        assertTrue(env.store.getRequests().isEmpty())
    }

    /** A request whose connection fails tells its callback of the failure, with the error's message, and stays queued. */
    @Test
    fun integration_connectionException_callbackInvokedWithFailure() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callback = RecordingCallback()
        queue.addRequestToQueue("app_key=test&device_id=123", false, callback)
        env.server.fail("/i", IOException("no route"))

        send(queue)

        assertEquals(listOf<Pair<String?, Boolean>>("no route" to false), callback.results)
        assertEquals(1, env.store.getRequests().size, "a request the connection failed is sent again later")
    }

    /** A request without a callback whose connection fails ends the queue run and stays queued for the next attempt. */
    @Test
    fun integration_connectionExceptionWithoutCallback_keepsRequestQueued() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.addRequestToQueue("app_key=test&device_id=123", false, null)
        queue.addRequestToQueue("app_key=test&device_id=123&second=1", false, null)
        env.server.fail("/i", IOException("no route"))

        send(queue)

        assertEquals(1, env.server.received.size, "the run ends at the failed request")
        assertEquals(listOf("app_key=test&device_id=123", "app_key=test&device_id=123&second=1"), env.store.getRequests().toList())
    }

    /** A request without a callback is sent and removed. */
    @Test
    fun integration_requestWithoutCallback_processesNormally() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.addRequestToQueue("app_key=test&device_id=123", false, null)

        send(queue)

        assertEquals(1, env.server.received.size)
        assertTrue(env.store.getRequests().isEmpty())
    }

    /**
     * A callback hears its request's first result only: when the server refuses the request, the callback is told and
     * let go, and the request sent again on the next run tells it nothing more.
     */
    @Test
    fun integration_callback_invokedOnlyOnce() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callback = RecordingCallback()
        queue.addRequestToQueue("app_key=test&device_id=123", false, callback)
        env.server.respond("/i", status = 500, body = "down")

        send(queue)
        assertEquals(listOf<Pair<String?, Boolean>>("down" to false), callback.results)
        assertEquals(1, env.store.getRequests().size)

        env.server.respond("/i")
        send(queue)

        assertEquals(2, env.server.received.size)
        assertTrue(env.store.getRequests().isEmpty())
        assertEquals(listOf<Pair<String?, Boolean>>("down" to false), callback.results, "the callback is told once")
    }

    /** A request naming a callback that is not waiting, as one stored before the app restarted, is sent and removed. */
    @Test
    fun integration_callbackNotInMap_handlesGracefully() = runTest(env.dispatcher) {
        val queue = env.queue()
        env.store.addRequest("app_key=test&device_id=123&callback_id=non-existent-callback", false)

        send(queue)

        assertEquals(1, env.server.received.size)
        assertEquals(null, env.server.received.single().params["callback_id"], "the callback ID is not sent")
        assertTrue(env.store.getRequests().isEmpty())
    }
}
