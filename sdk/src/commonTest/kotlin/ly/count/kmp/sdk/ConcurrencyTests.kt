// Tests for an instance used from many threads at once: events recorded from several threads while others send the
// request queue and change consent reach the server, each exactly once. The recording, the sending and the instance's
// own background work run on Dispatchers.Default, on real threads, not on the test dispatcher.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class ConcurrencyTests {
    /**
     * Eight threads record 250 events each, with unique keys, while two send the stored requests over and over and one
     * gives and removes a consent other than the events'. Once the queue is sent to the end, every key has reached the
     * server exactly once.
     */
    @Test
    fun concurrentRecordingLosesAndDuplicatesNothing() = runCountlyTest {
        val server = TestServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
            .setRequiresConsent(true)
            .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.events))
        config.backgroundDispatcher = Dispatchers.Default
        val countly = Countly().init(config)
        val store = countly.countlyStore!!

        try {
            withContext(Dispatchers.Default) {
                val recorders = List(RECORDERS) { recorder ->
                    launch {
                        repeat(EVENTS_PER_RECORDER) { index -> countly.events().recordEvent("k_${recorder}_$index") }
                    }
                }
                val senders = List(SENDERS) {
                    launch {
                        while (recorders.any { it.isActive }) {
                            countly.requestQueue().attemptToSendStoredRequests()
                            delay(1)
                        }
                    }
                }
                val consentToggler = launch {
                    var give = true
                    while (recorders.any { it.isActive }) {
                        if (give) {
                            countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
                        } else {
                            countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.views))
                        }
                        give = !give
                        delay(1)
                    }
                }
                (recorders + senders + consentToggler).joinAll()

                //sends to the end: a request leaves the store only once the server accepted it
                withTimeout(30.seconds) {
                    while (store.getEventQueueSize() > 0 || store.getRequests().isNotEmpty()) {
                        countly.requestQueue().attemptToSendStoredRequests()
                        delay(10)
                    }
                }
            }
        } finally {
            countly.halt()
        }

        val sentKeys = server.received.mapNotNull { it.params["events"] }.flatMap { events ->
            val array = JSONArray(events)
            (0 until array.length()).map { array.getJSONObject(it).getString("key") }
        }
        val expectedKeys = (0 until RECORDERS).flatMap { recorder -> (0 until EVENTS_PER_RECORDER).map { index -> "k_${recorder}_$index" } }
        val timesSent = sentKeys.groupingBy { it }.eachCount()
        assertEquals(expectedKeys.toSet(), timesSent.keys, "every recorded key reaches the server, and nothing else")
        assertEquals(emptyMap(), timesSent.filterValues { it != 1 }, "no key is sent more than once")
    }

    private companion object {
        const val RECORDERS = 8
        const val EVENTS_PER_RECORDER = 250
        const val SENDERS = 2
    }
}
