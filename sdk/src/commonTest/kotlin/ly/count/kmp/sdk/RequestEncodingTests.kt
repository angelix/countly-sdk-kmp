// Tests that what the SDK queues reaches the server intact: reserved and non-ASCII characters in event
// keys, segmentation and the device ID survive the encoding, the checksum covers exactly what was sent,
// and a request that could not be sent keeps its place in the queue.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RequestEncodingTests {
    private val env = QueueTestEnvironment()

    @AfterTest
    fun tearDown() {
        env.close()
    }

    /** Characters that mean something in a query string, and characters outside ASCII, reach the server as recorded, sent as a query or as a body. */
    @Test
    fun reservedAndUnicodeCharactersArriveIntact() = runTest(env.dispatcher) {
        val key = "a&b=c+d%e/f\"g 😀ü"
        env.deviceIdProvider.id = "id&=+ü"
        val queue = env.queue()

        for (post in listOf(false, true)) {
            env.requestInfo.httpPostForced = post
            val instant = UtilsTime.getCurrentInstant()
            env.store.recordEventToEventQueue(key, mutableMapOf("k&=" to "v+%/ \""), 1, 0.0, 0.0, instant.timestampMs, instant.hour, instant.dow, null, null, null, null)
            queue.recordEvents(env.store.getEventsForRequestAndEmptyEventQueue())
            advanceUntilIdle()

            val request = env.server.received.last()
            assertEquals(if (post) "POST" else "GET", request.method)
            val event = JSONArray(request.params.getValue("events")).getJSONObject(0)
            assertEquals(key, event.getString("key"))
            assertEquals("v+%/ \"", event.getJSONObject("segmentation").getString("k&="))
            assertEquals("id&=+ü", request.params["device_id"])
        }
    }

    /** The checksum is the SHA-256 of the parameters exactly as sent, before the checksum, followed by the salt. */
    @Test
    fun checksumMatchesSentParameters() = runTest(env.dispatcher) {
        env.requestInfo.requestSalt = "s"
        val queue = env.queue()

        for (post in listOf(false, true)) {
            env.requestInfo.httpPostForced = post
            queue.updateSession(5)
            advanceUntilIdle()

            val request = env.server.received.last()
            val sent = if (post) request.body.decodeToString() else request.query
            assertTrue(sent.contains("&checksum256="), sent)
            val withoutChecksum = sent.substringBefore("&checksum256=")
            assertEquals(UtilsNetworking.sha256Hash(withoutChecksum + "s", env.log), request.params["checksum256"])
        }
    }

    /** A request that could not be sent stays first in the queue, and the next tick sends it. */
    @Test
    fun failedRequestStaysQueued() = runTest(env.dispatcher) {
        env.server.fail("/i", IOException("no route"))
        val queue = env.queue()

        queue.updateSession(5)
        queue.updateSession(6)
        advanceUntilIdle()
        assertEquals(listOf("5", "6"), env.storedParams().map { it["session_duration"] })

        env.server.respond("/i")
        queue.tick()
        advanceUntilIdle()
        assertTrue(env.store.getRequests().isEmpty())
        assertEquals(listOf("5", "5", "6"), env.server.received.map { it.params["session_duration"] })
    }
}
