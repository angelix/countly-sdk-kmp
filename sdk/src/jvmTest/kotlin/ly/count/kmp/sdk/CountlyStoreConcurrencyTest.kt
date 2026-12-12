// Checks that requests and events added from several threads at once are all kept: each add reads
// the stored queue, changes it and writes it back, so unguarded adds would lose each other's entries.
// An update of the stored requests, read and written the same way, does not undo a removal made meanwhile.
// The action of a tapped notification, two stored values, is read whole or not at all.
package ly.count.kmp.sdk

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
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

    /**
     * A request the processor removes, once sent, while the stored requests are being updated stays removed: the update
     * does not write it back.
     */
    @Test
    fun requestRemovedWhileTheRequestsUpdate_staysRemoved() {
        val store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
        store.addRequest("sent", false)
        store.addRequest("kept", false)
        val removal = thread(start = false) { store.removeRequest("sent") }

        store.updateRequests { requests ->
            removal.start()
            //an update that let the removal in would see it finish here
            removal.join(200)
            requests
        }
        removal.join()

        assertEquals(listOf("kept"), store.getRequests().toList())
    }

    /**
     * The push code keeps the action of a tapped notification as two values, while an init on another thread may read
     * them: half an action read there would be forgotten without being recorded.
     */
    @Test
    fun cachedPushAction_isNeverReadHalfWritten() {
        val push = InMemoryKeyValueStorage()
        val store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog(), pushStorage = push)
        val written = AtomicBoolean(false)
        var halvesRead = 0
        val reader = thread {
            while (!written.get()) {
                val (messageId, buttonIndex) = store.getCachedPushData()
                if ((messageId == null) != (buttonIndex == null)) {
                    halvesRead++
                }
            }
        }

        repeat(50_000) {
            CountlyStore.cachePushData("msgIdA", "0", push)
            store.clearCachedPushData()
        }
        written.set(true)
        reader.join()

        assertEquals(0, halvesRead)
    }
}
