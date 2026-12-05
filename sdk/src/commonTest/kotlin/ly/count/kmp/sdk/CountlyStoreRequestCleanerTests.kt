// Tests for the request queue cleaning behavior with and without the gradual cleaner disabled.
// Ported from the Countly Android SDK's CountlyStoreRequestCleanerTests, on in-memory storage.
package ly.count.kmp.sdk

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CountlyStoreRequestCleanerTests {
    private lateinit var log: ModuleLog
    private lateinit var store: CountlyStore

    @BeforeTest
    fun setUp() {
        log = ModuleLog()
        store = CountlyStore(InMemoryKeyValueStorage(), log)
        store.clear()
    }

    private fun fillRequests(count: Int) {
        for (i in 0 until count) {
            store.addRequest("req_$i", false)
        }
    }

    @Test
    fun testDefaultGradualCleanerRemovesUpToLoopLimit() {
        store.maxRequestQueueSize = 1000
        fillRequests(200)
        assertEquals(200, store.getRequests().size)

        // Reduce max to force clean on next add
        store.maxRequestQueueSize = 50 // new limit
        store.addRequest("req_new_default", false)

        // With gradual cleaner: removed min(100, overflow(150)) + 1 = 101 before adding new
        // Remaining after removal: 99, after adding new: 100
        val requests = store.getRequests()
        assertEquals(100, requests.size)
        // First remaining element should be the original index 101 (req_101)
        assertEquals("req_101", requests[0])
        // Last element should be the newly added one
        assertEquals("req_new_default", requests[requests.size - 1])
        assertEquals(mapOf("w310" to 101), log.pendingLogCodes())
    }

    @Test
    fun testDisableGradualRequestCleanerRemovesAllOverflow() {
        store.maxRequestQueueSize = 1000
        fillRequests(200)
        assertEquals(200, store.getRequests().size)

        // Enable new mode
        store.setDisableGradualRequestCleaner(true)

        // Reduce max to force clean on next add
        store.maxRequestQueueSize = 50 // new limit
        store.addRequest("req_new_disabled", false)

        // With disabled gradual cleaner: removed overflow (150) + 1 = 151 before add
        // Remaining after removal: 49, after adding new: 50
        val requests = store.getRequests()
        assertEquals(50, requests.size)
        // First remaining element should be original index 151 (req_151)
        assertEquals("req_151", requests[0])
        // Last element should be the newly added one
        assertEquals("req_new_disabled", requests[requests.size - 1])
        assertEquals(mapOf("w310" to 151), log.pendingLogCodes())
    }
}
