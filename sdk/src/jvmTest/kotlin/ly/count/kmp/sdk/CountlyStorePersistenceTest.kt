// Checks that the store's request and event queues survive a process restart: a store over the JVM
// file storage is written and flushed, and a store over freshly opened storage reads the same queues.
package ly.count.kmp.sdk

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class CountlyStorePersistenceTest {
    private val directory = Files.createTempDirectory("countly-kmp-store-test").toFile()

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    private fun openStorage(): KeyValueStorage = createKeyValueStorage(PlatformContext(directory.path), "ns", TestUtils.commonAppKey, ModuleLog())

    @Test
    fun survivesProcessRestart() {
        val storage = openStorage()
        val store = CountlyStore(storage, ModuleLog())
        store.addRequest("r1", false)
        store.addRequest("r2", false)
        store.addRequest("r3", false)
        store.recordEventToEventQueue("e1", mutableMapOf("s" to "v"), 1, 2.5, 0.0, 1_000L, 3, 4, "id1", null, null, null)
        store.recordEventToEventQueue("e2", null, 2, 0.0, 1.5, 2_000L, 5, 6, "id2", "pv", "cv", "pe")
        val events = store.getEventList()
        storage.flush()

        val restarted = CountlyStore(openStorage(), ModuleLog())

        assertContentEquals(arrayOf("r1", "r2", "r3"), restarted.getRequests())
        assertEquals(events, restarted.getEventList())
        assertEquals(listOf(2.5, 0.0), restarted.getEventList().map { it.sum })
        assertEquals(listOf(0.0, 1.5), restarted.getEventList().map { it.dur })
    }
}
