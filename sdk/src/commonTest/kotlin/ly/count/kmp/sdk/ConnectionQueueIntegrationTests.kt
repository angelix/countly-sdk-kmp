// Tests for how the request queue works with the store, the processor and the code waiting on it: requests
// with and without callbacks, the store's write modes, the actions that run once the queue is sent, and
// queueing from many threads at once. Ported from the Countly Android SDK's ConnectionQueueIntegrationTests
// onto a real store and a stand-in server.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConnectionQueueIntegrationTests {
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

    /** A request without a callback is stored as given. */
    @Test
    fun addRequestWithoutCallback_storesCorrectly() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.addRequestToQueue("app_key=test&device_id=123&event=test", false, null)

        assertEquals(listOf("app_key=test&device_id=123&event=test"), env.store.getRequests().toList())
    }

    /** A request with a callback names it with a "callback_id", and the callback hears the result once the request is sent. */
    @Test
    fun addRequestWithCallback_attachesCallbackId() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callback = RecordingCallback()

        queue.addRequestToQueue("app_key=test&device_id=123", false, callback)

        val stored = env.store.getRequests().single()
        assertTrue(Regex("""app_key=test&device_id=123&callback_id=[0-9a-f-]{36}""").matches(stored), stored)
        queue.tick()
        advanceUntilIdle()
        assertEquals(listOf<Pair<String?, Boolean>>(null to true), callback.results)
    }

    /** Each request is written with the write mode it was queued with: one written in sync reaches storage at once. */
    @Test
    fun addMultipleRequests_handlesWriteSyncModes() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.addRequestToQueue("request1", false, null)
        assertEquals(0, env.storage.flushCount)
        queue.addRequestToQueue("request2", true, null)
        assertEquals(1, env.storage.flushCount)
        queue.addRequestToQueue("request3", false, null)
        assertEquals(1, env.storage.flushCount)

        assertEquals(listOf("request1", "request2", "request3"), env.store.getRequests().toList())
    }

    /** An empty request goes to the store, which leaves it out. */
    @Test
    fun emptyRequestData_isLeftOutByTheStore() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.addRequestToQueue("", false, null)

        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(env.logLines.contains(ModuleLog.LogLevel.Warning to "[CountlyStore] addRequest, providing null or empty request string"))
    }

    /** The actions registered for the end of the queue run, in order, when a tick finds it empty, and not before. */
    @Test
    fun globalActions_registerAndExecute() = runTest(env.dispatcher) {
        val queue = env.queue()
        val ran = mutableListOf<Int>()

        queue.registerInternalGlobalRequestCallbackAction { ran += 1 }
        queue.registerInternalGlobalRequestCallbackAction { ran += 2 }
        queue.registerInternalGlobalRequestCallbackAction { ran += 3 }
        assertTrue(ran.isEmpty(), "actions do not run when they are registered")

        queue.tick()

        assertEquals(listOf(1, 2, 3), ran)
    }

    /** Each action runs once: the next time the queue is empty, it does not run again. */
    @Test
    fun globalActions_runOnce() = runTest(env.dispatcher) {
        val queue = env.queue()
        var runs = 0
        queue.registerInternalGlobalRequestCallbackAction { runs++ }

        queue.tick()
        queue.tick()

        assertEquals(1, runs)
    }

    /** The actions run once the processor has sent the queue, from the processor. */
    @Test
    fun globalActions_runWhenTheProcessorEmptiesTheQueue() = runTest(env.dispatcher) {
        val queue = env.queue()
        var sentWhenActionRan = -1
        queue.addRequestToQueue("a=1", false, null)
        queue.registerInternalGlobalRequestCallbackAction { sentWhenActionRan = env.server.received.size }

        queue.tick()
        assertEquals(-1, sentWhenActionRan)
        advanceUntilIdle()

        assertEquals(1, sentWhenActionRan)
    }

    /** Flushed actions do not run. */
    @Test
    fun flushGlobalActions_clearsAll() = runTest(env.dispatcher) {
        val queue = env.queue()
        var runs = 0
        repeat(3) { queue.registerInternalGlobalRequestCallbackAction { runs++ } }

        queue.flushInternalGlobalRequestCallbackActions()
        queue.tick()

        assertEquals(0, runs)
    }

    /** Flushing without actions does nothing, and actions registered afterwards still run. */
    @Test
    fun flushWithNoActions_handledGracefully() = runTest(env.dispatcher) {
        val queue = env.queue()
        var runs = 0

        queue.flushInternalGlobalRequestCallbackActions()
        queue.registerInternalGlobalRequestCallbackAction { runs++ }
        queue.tick()

        assertEquals(1, runs)
    }

    /** An action that throws is logged and does not keep the others from running. */
    @Test
    fun globalActions_exceptionHandling() = runTest(env.dispatcher) {
        val queue = env.queue()
        var runs = 0
        queue.registerInternalGlobalRequestCallbackAction {
            runs++
            throw RuntimeException("Test exception")
        }
        queue.registerInternalGlobalRequestCallbackAction { runs++ }

        queue.tick()

        assertEquals(2, runs)
        assertTrue(env.logLines.contains(ModuleLog.LogLevel.Error to "[ConnectionQueue] Exception while executing global request callback action: Test exception"))
    }

    /** An action registered while the actions run waits for the next time the queue is empty. */
    @Test
    fun globalActionRegisteredWhileActionsRun_runsOnTheNextEmptyQueue() = runTest(env.dispatcher) {
        val queue = env.queue()
        val ran = mutableListOf<String>()
        queue.registerInternalGlobalRequestCallbackAction {
            ran += "first"
            queue.registerInternalGlobalRequestCallbackAction { ran += "second" }
        }

        queue.tick()
        assertEquals(listOf("first"), ran)
        queue.tick()

        assertEquals(listOf("first", "second"), ran)
    }

    /**
     * Each request gets a callback ID of its own, and each callback hears only its own request, once: a request the
     * server did not accept reports the failure, and its retry reports nothing.
     */
    @Test
    fun multipleCallbacks_uniqueIds() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callbacks = List(3) { RecordingCallback() }
        env.server.respond("/i")
        env.server.respond("/i", status = 500)
        env.server.respond("/i")

        callbacks.forEachIndexed { index, callback -> queue.addRequestToQueue("request${index + 1}=1", false, callback) }

        assertEquals(3, env.storedParams().map { it["callback_id"] }.toSet().size)
        for (round in 1..2) {
            queue.tick()
            advanceUntilIdle()
        }
        assertEquals(listOf<Pair<String?, Boolean>>(null to true), callbacks[0].results)
        assertEquals(listOf<Pair<String?, Boolean>>(TestServer.SUCCESS to false), callbacks[1].results)
        assertEquals(listOf<Pair<String?, Boolean>>(null to true), callbacks[2].results)
        assertEquals(listOf("request1", "request2", "request2", "request3"), env.server.received.map { it.params.keys.first() })
    }

    @Test
    fun globalCallbackConstant_defined() {
        assertEquals("global_request_callback", InternalRequestCallback.GLOBAL_RC_CALLBACK)
    }

    /** A queue registers the callback that runs its actions when it is built, so its processors find it. */
    @Test
    fun constructor_initializesGlobalCallback() = runTest(env.dispatcher) {
        val queue = env.queue()
        var runs = 0
        queue.registerInternalGlobalRequestCallbackAction { runs++ }
        assertEquals(0, runs)

        queue.createConnectionProcessor().run()

        assertEquals(1, runs)
    }

    /** Actions registered from many threads at once are all kept. */
    @Test
    fun concurrentGlobalActions_threadSafe() = runTest(env.dispatcher) {
        val queue = env.queue()
        val lock = SynchronizedObject()
        var runs = 0

        withContext(Dispatchers.Default) {
            List(10) { async { queue.registerInternalGlobalRequestCallbackAction { synchronized(lock) { runs++ } } } }.awaitAll()
        }
        queue.tick()

        assertEquals(10, runs)
    }

    /** Requests queued from many threads at once are all stored, each callback under an ID of its own. */
    @Test
    fun concurrentRequests_threadSafe() = runTest(env.dispatcher) {
        val queue = env.queue()
        val callbacks = List(10) { RecordingCallback() }

        withContext(Dispatchers.Default) {
            List(10) { index -> async { queue.addRequestToQueue("request_$index=1", false, callbacks[index]) } }.awaitAll()
        }

        val stored = env.storedParams()
        assertEquals((0 until 10).map { "request_$it" }.toSet(), stored.map { it.keys.first() }.toSet())
        assertEquals(10, stored.map { it["callback_id"] }.toSet().size)
        queue.tick()
        advanceUntilIdle()
        assertTrue(callbacks.all { it.results == listOf<Pair<String?, Boolean>>(null to true) })
        assertFalse(env.server.received.any { "callback_id" in it.params })
    }
}
