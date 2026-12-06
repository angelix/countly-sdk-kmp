// Tests for calls made from many threads at once: events, locations, views, crashes and ratings recorded by 250
// callers released together, on an instance initialised, halted and initialised again. Ported from the Countly Android
// SDK's MultiThreadingTests, with coroutines on Dispatchers.Default in place of threads. Upstream only checks that
// nothing throws; here every event, crash, rating and view start the callers record is also found exactly once,
// in the event queue, in a queued request or in a request the test server received.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.withContext
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.Test
import kotlin.test.assertEquals

class MultiThreadingTests {
    /** One call of a caller: its number, and the iteration it is in. */
    private fun interface ThreadCall {
        fun call(threadNumber: Int, iter: Int)
    }

    @Test
    fun busyThreads_1() = runCountlyTest {
        val countly = Countly()
        countly.halt()
        countly.init(TestUtils.createBaseConfig(testScheduler))
        countly.halt()
        val server = TestServer(StandardTestDispatcher(testScheduler))
        countly.init(TestUtils.createBaseConfig(testScheduler, server))

        val jobs = listOf(eventJob(countly), locationJob(countly), viewJob(countly), crashJob(countly), ratingsJob(countly))
        val gate = CompletableDeferred<Unit>()
        withContext(Dispatchers.Default) {
            for (job in jobs) {
                for (threadNumber in 0 until THREADS_PER_JOB) {
                    launch {
                        gate.await()
                        for (iter in 0 until ITERATIONS) {
                            job.call(threadNumber, iter)
                        }
                    }
                }
            }
            gate.complete(Unit)
        }
        //finishes an exchange the queue may be in the middle of, so that no request is both received and still stored
        testScheduler.runCurrent()

        val requests = TestUtils.getCurrentRQ(countly) + server.received.map { it.params }
        val events = recordedEvents(countly, requests)
        for (threadNumber in 0 until THREADS_PER_JOB) {
            for (iter in 0 until ITERATIONS) {
                assertEquals(1, events.count { it.first == "key__${threadNumber}__$iter" }, "event key__${threadNumber}__$iter")
            }
        }
        val calls = THREADS_PER_JOB * ITERATIONS
        assertEquals(calls, events.count { it.first == "[CLY]_star_rating" }, "rating events")
        assertEquals(calls, events.count { it.first == "[CLY]_view" && it.second == "1" }, "view starts")
        assertEquals(calls, requests.count { "crash" in it }, "crash requests")
    }

    /** The key and the "visit" segmentation value of every event in [countly]'s event queue and in [requests]. */
    private fun recordedEvents(countly: Countly, requests: List<Map<String, String>>): List<Pair<String?, String?>> {
        val queued = countly.countlyStore!!.getEventList().map { it.key to it.segmentation?.get("visit")?.toString() }
        val sent = requests.mapNotNull { it["events"] }.flatMap { events ->
            val array = JSONArray(events)
            (0 until array.length()).map { index ->
                val event = array.getJSONObject(index)
                event.getString("key") to event.optJSONObject("segmentation")?.opt("visit")?.toString()
            }
        }
        return queued + sent
    }

    private fun eventJob(countly: Countly) = ThreadCall { threadNumber, iter ->
        val segms = createSegmentation(iter)
        val key = "key__${threadNumber}__$iter"
        when ((threadNumber + iter) % 7) {
            0 -> countly.events().recordEvent(key)
            1 -> countly.events().recordEvent(key, iter + 21)
            2 -> countly.events().recordEvent(key, iter + 21, 66.66 + threadNumber)
            3 -> countly.events().recordEvent(key, segms)
            4 -> countly.events().recordEvent(key, segms, iter + 13)
            5 -> countly.events().recordEvent(key, segms, iter + 13, 123.345 + iter)
            6 -> countly.events().recordEvent(key, segms, iter + 1, 100.3 + iter, 1000.0 * iter)
        }
    }

    private fun locationJob(countly: Countly) = ThreadCall { threadNumber, iter ->
        when ((threadNumber + iter) % 3) {
            0 -> countly.location().setLocation("aa$iter", "vv$iter", null, null)
            1 -> countly.location().setLocation(null, null, "$iter,$iter", null)
            2 -> countly.location().setLocation("aa$iter", "vv$iter", "$iter,$iter", "$iter.$iter.$iter.$iter")
        }
    }

    private fun viewJob(countly: Countly) = ThreadCall { threadNumber, iter ->
        when ((threadNumber + iter) % 2) {
            0 -> countly.views().startAutoStoppedView("View Name:$threadNumber")
            1 -> countly.views().startAutoStoppedView("View Name:$threadNumber", createSegmentation(iter))
        }
    }

    private fun crashJob(countly: Countly) = ThreadCall { threadNumber, iter ->
        val segms = createSegmentation(iter)
        when ((threadNumber + iter) % 2) {
            0 -> {
                countly.crashes().addCrashBreadcrumb("Crash crumb $threadNumber $iter")
                countly.crashes().recordHandledException(Throwable("Some message"), segms)
            }
            1 -> {
                countly.crashes().addCrashBreadcrumb("Crash other crumb $threadNumber $iter")
                countly.crashes().recordUnhandledException(Throwable("Some Other message"), segms)
            }
        }
    }

    private fun ratingsJob(countly: Countly) = ThreadCall { threadNumber, iter ->
        countly.ratings().recordRatingWidgetWithID("widgetID: $threadNumber", threadNumber % 5, "email$threadNumber$iter", "comment$iter", true)
    }

    /** A segmentation whose one key, "sk[a]", was set four times, last to a double. */
    private fun createSegmentation(a: Int): Map<String, Any?> {
        val segms = HashMap<String, Any?>()
        segms["sk$a"] = "f$a"
        segms["sk$a"] = true
        segms["sk$a"] = a * 5
        segms["sk$a"] = a * 5.5
        return segms
    }

    private companion object {
        const val THREADS_PER_JOB = 50
        const val ITERATIONS = 3
    }
}
