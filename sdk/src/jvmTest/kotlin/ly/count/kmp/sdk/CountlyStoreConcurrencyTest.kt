// Checks that requests and events added from several threads at once are all kept: each add reads
// the stored queue, changes it and writes it back, so unguarded adds would lose each other's entries.
package ly.count.kmp.sdk

import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class CountlyStoreConcurrencyTest {
    private val threads = 4
    private val addsPerThread = 50

    /** Runs [add] [addsPerThread] times on each of [threads] threads, started together. */
    private fun addConcurrently(add: (thread: Int, index: Int) -> Unit) {
        val start = CountDownLatch(1)
        val workers = (0 until threads).map { t ->
            thread {
                start.await()
                repeat(addsPerThread) { add(t, it) }
            }
        }
        start.countDown()
        workers.forEach { it.join() }
    }

    @Test
    fun concurrentRequestsAreAllKept() {
        val store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
        addConcurrently { t, i -> store.addRequest("r_${t}_$i", false) }
        assertEquals(threads * addsPerThread, store.getRequests().toSet().size)
    }

    @Test
    fun concurrentEventsAreAllKept() {
        val store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
        addConcurrently { t, i -> store.recordEventToEventQueue("e_${t}_$i", null, 1, 0.0, 0.0, 1_000L, 0, 0, null, null, null, null) }
        assertEquals(threads * addsPerThread, store.getEventList().map { it.key }.toSet().size)
    }
}
