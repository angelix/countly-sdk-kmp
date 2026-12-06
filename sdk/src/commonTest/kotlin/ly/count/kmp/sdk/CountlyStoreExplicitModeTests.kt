// Tests for explicit storage mode, where the store keeps the request queue, event queue and health
// check state in memory until it is told to write them to storage. Each test pairs a regular store
// with an explicit-mode store over the same storage, so the regular one shows what was written; the
// last one runs an instance in explicit mode over that storage. Ported from the Countly Android SDK's
// CountlyStoreExplicitModeTests, on in-memory storage.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountlyStoreExplicitModeTests {
    private lateinit var storage: InMemoryKeyValueStorage
    private lateinit var store: CountlyStore
    private lateinit var sp: StorageProvider

    @BeforeTest
    fun setUp() {
        storage = InMemoryKeyValueStorage()
        store = CountlyStore(storage, ModuleLog(), false)
        sp = store
        store.clear()
    }

    @AfterTest
    fun tearDown() {
        store.clear()
    }

    private fun explicitStore(): CountlyStore = CountlyStore(storage, ModuleLog(), true)

    private fun validateRQArrays(targetReqArray: Array<String>, targetESArray: Array<String>, storeRegular: CountlyStore, storeExplicit: CountlyStore) {
        val targetReg = Utils.joinCountlyStore(targetReqArray.asList(), CountlyStore.DELIMITER)
        val targetES = Utils.joinCountlyStore(targetESArray.asList(), CountlyStore.DELIMITER)

        assertEquals(targetReg, storeRegular.getRequestQueueRaw())
        assertContentEquals(targetReqArray, storeRegular.getRequests())

        assertEquals(targetES, storeExplicit.getRequestQueueRaw())
        assertContentEquals(targetESArray, storeExplicit.getRequests())
    }

    @Test
    fun rqAddRequestSetGetWriteCache() {
        val emStore = explicitStore()
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf(), arrayOf(), store, emStore)

        //a synchronous add is a fatal crash report and the process ends right after, so it reaches storage at once
        emStore.addRequest("abc", true)
        validateRQArrays(arrayOf("abc"), arrayOf("abc"), store, emStore)
        assertEquals(1, storage.flushCount)

        emStore.addRequest("123", false)
        validateRQArrays(arrayOf("abc"), arrayOf("abc", "123"), store, emStore)

        esWriteCacheToStorageValidateWrite(emStore, true)
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("abc", "123"), arrayOf("abc", "123"), store, emStore)
        assertEquals(2, storage.flushCount)
    }

    @Test
    fun rqDeleteOldestRequest() {
        store.addRequest("a", true)
        store.addRequest("b", false)
        store.addRequest("c", false)

        val emStore = explicitStore()
        emStore.maxRequestQueueSize = 1
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("a", "b", "c"), store, emStore)

        emStore.addRequest("d", false)
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("d"), store, emStore)

        esWriteCacheToStorageValidateWrite(emStore, true)
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("d"), arrayOf("d"), store, emStore)
    }

    @Test
    fun rqRemoveRequest() {
        store.addRequest("a", true)
        store.addRequest("b", false)
        store.addRequest("c", false)

        val emStore = explicitStore()
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("a", "b", "c"), store, emStore)

        emStore.removeRequest("b")
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("a", "c"), store, emStore)

        esWriteCacheToStorageValidateWrite(emStore, true)
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("a", "c"), arrayOf("a", "c"), store, emStore)
    }

    @Test
    fun rqReplaceRequestList() {
        store.addRequest("a", true)
        store.addRequest("b", false)
        store.addRequest("c", false)

        val emStore = explicitStore()
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("a", "b", "c"), store, emStore)

        emStore.replaceRequestList(listOf("1", "2", "3", "4"))
        validateRQArrays(arrayOf("a", "b", "c"), arrayOf("1", "2", "3", "4"), store, emStore)

        esWriteCacheToStorageValidateWrite(emStore, true)
        esWriteCacheToStorageValidateWrite(emStore, false) //this should perform no write
        validateRQArrays(arrayOf("1", "2", "3", "4"), arrayOf("1", "2", "3", "4"), store, emStore)
    }

    /**
     * Writes the explicit store's cache and checks whether it reported a write. The callback must be called.
     */
    private fun esWriteCacheToStorageValidateWrite(emStore: CountlyStore, valueWritten: Boolean) {
        var reported: Boolean? = null
        emStore.esWriteCacheToStorage { writeWasPerformed -> reported = writeWasPerformed }
        assertEquals(valueWritten, reported)
    }

    /**
     * A regular store writes straight to storage, so it never calls back
     */
    @Test
    fun esWriteCacheToStorage_regularStoreDoesNotCallBack() {
        store.addRequest("a", false)
        var reported: Boolean? = null
        store.esWriteCacheToStorage { writeWasPerformed -> reported = writeWasPerformed }
        assertNull(reported)
    }

    private fun populateEvents(events: Array<String>, store: CountlyStore) {
        store.writeEventDataToStorage(events.joinToString(CountlyStore.DELIMITER))
    }

    private fun validateEQArrays(targetRegArray: Array<String>, targetESArray: Array<String>, storeRegular: CountlyStore, storeExplicit: CountlyStore) {
        assertContentEquals(targetRegArray, storeRegular.getEvents())
        assertContentEquals(targetESArray, storeExplicit.getEvents())
    }

    @Test
    fun eqGetEvents() {
        populateEvents(arrayOf("1", "2", "3"), store)
        val emStore = explicitStore()

        validateEQArrays(arrayOf("1", "2", "3"), arrayOf("1", "2", "3"), store, emStore)

        populateEvents(arrayOf("a", "b", "c"), emStore)
        validateEQArrays(arrayOf("1", "2", "3"), arrayOf("a", "b", "c"), store, emStore)

        esWriteCacheToStorageValidateWrite(emStore, true)
        validateEQArrays(arrayOf("a", "b", "c"), arrayOf("a", "b", "c"), store, emStore)
    }

    /**
     * The health check state stays in the cache until the cache is written
     */
    @Test
    fun healthCheckStateIsCached() {
        sp.setHealthCheckCounterState("stored")
        val emStore = explicitStore()
        assertEquals("stored", emStore.getHealthCheckCounterState())

        emStore.setHealthCheckCounterState("cached")
        assertEquals("cached", emStore.getHealthCheckCounterState())
        assertEquals("stored", sp.getHealthCheckCounterState())

        emStore.addRequest("a", false) //marks the cache as changed
        esWriteCacheToStorageValidateWrite(emStore, true)
        assertEquals("cached", sp.getHealthCheckCounterState())
    }

    /**
     * A health check state is a change of the cache on its own: writing the cache stores it, as after a failed request
     * that changed the health check and left the queue as it was
     */
    @Test
    fun healthCheckStateAlone_isWrittenWithTheCache() {
        val emStore = explicitStore()
        emStore.setHealthCheckCounterState("cached")

        esWriteCacheToStorageValidateWrite(emStore, true)
        assertEquals("cached", sp.getHealthCheckCounterState())
    }

    /**
     * Clearing the store forgets every cached value, so nothing stale is read or written afterwards
     */
    @Test
    fun clearForgetsTheCache() {
        val emStore = explicitStore()
        emStore.addRequest("a", false)
        populateEvents(arrayOf("e"), emStore)
        emStore.setHealthCheckCounterState("cached")

        emStore.clear()

        assertContentEquals(arrayOf(), emStore.getRequests())
        assertContentEquals(arrayOf(), emStore.getEvents())
        assertEquals("", emStore.getHealthCheckCounterState())
        esWriteCacheToStorageValidateWrite(emStore, false)
    }

    /** Writes [countly]'s caches and checks whether it reported a write. The callback must be called. */
    private fun esWriteCachesToPersistenceValidateWrite(countly: Countly, valueWritten: Boolean) {
        var reported: Boolean? = null
        countly.requestQueue().esWriteCachesToPersistence { writeWasPerformed -> reported = writeWasPerformed }
        assertEquals(valueWritten, reported)
    }

    /**
     * An instance in explicit mode keeps its recorded events, and the request made of them, in memory until its
     * caches are written; a write with nothing new performs none.
     */
    @Test
    fun basicFlow() = runCountlyTest {
        assertEquals(0, store.getEvents().size)
        assertEquals(0, store.getRequests().size)

        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode()
        config.storageOverride = storage
        val countly = Countly().init(config)

        esWriteCachesToPersistenceValidateWrite(countly, false) //this should perform no write

        countly.events().recordEvent("aa")
        countly.events().recordEvent("aabb")
        countly.events().recordEvent("aabbcc")

        assertEquals(0, store.getEvents().size)
        assertEquals(0, store.getRequests().size)

        countly.requestQueue().attemptToSendStoredRequests()

        countly.events().recordEvent("2aabb")
        countly.events().recordEvent("3aabbcc")

        assertEquals(0, store.getEvents().size)
        assertEquals(0, store.getRequests().size)

        esWriteCachesToPersistenceValidateWrite(countly, true)
        esWriteCachesToPersistenceValidateWrite(countly, false) //this should perform no write

        assertEquals(2, store.getEvents().size)
        assertEquals(1, store.getRequests().size)

        countly.requestQueue().attemptToSendStoredRequests()

        assertEquals(2, store.getEvents().size)
        assertEquals(1, store.getRequests().size)

        esWriteCachesToPersistenceValidateWrite(countly, true)
        esWriteCachesToPersistenceValidateWrite(countly, false) //this should perform no write

        assertEquals(0, store.getEvents().size)
        assertEquals(2, store.getRequests().size)
        countly.halt()
    }

    /**
     * A store that erase emptied writes no cache: what the next store over the storage put in the cache they share
     * still waits to be written.
     */
    @Test
    fun erasedStore_writingTheCacheLeavesTheNextStoresChangesToWrite() {
        val shared = SharedStoreState()
        val erased = CountlyStore(storage, ModuleLog(), true, shared)
        erased.erase()
        val next = CountlyStore(storage, ModuleLog(), true, shared)
        next.addRequest("abc", false)

        esWriteCacheToStorageValidateWrite(erased, false)
        validateRQArrays(arrayOf(), arrayOf("abc"), store, next)

        esWriteCacheToStorageValidateWrite(next, true)
        validateRQArrays(arrayOf("abc"), arrayOf("abc"), store, next)
    }

    /** The write of the cache logs whether the cache holds changes. */
    @Test
    fun writingTheCache_logsWhetherItHoldsChanges() {
        val log = LogRecorder()
        val storeExplicit = CountlyStore(storage, ModuleLog().apply { SetListener(log) }, true)
        storeExplicit.addRequest("a", false)

        storeExplicit.esWriteCacheToStorage(null)

        assertTrue(log.has(ModuleLog.LogLevel.Verbose, "[CountlyStore] Trying to write ES cache to storage[true], is dirty flag:[true]"), log.lines.toString())
    }
}
