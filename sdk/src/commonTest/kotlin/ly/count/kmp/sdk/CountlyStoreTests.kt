// Tests for the persistent store: the request queue and its size and age limits, the event queue and
// its ordering, and the stored values for device ID, ratings, remote config, server config and the
// schema version. Ported from the Countly Android SDK's CountlyStoreTests, on in-memory storage.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountlyStoreTests {
    private lateinit var storage: InMemoryKeyValueStorage
    private lateinit var log: ModuleLog
    private lateinit var store: CountlyStore
    private lateinit var sp: StorageProvider
    private val eKeys = TestUtils.eKeys
    private val requestEntries = TestUtils.requestEntries
    private val oldRequestEntries = TestUtils.tooOldRequestEntries

    @BeforeTest
    fun setUp() {
        storage = InMemoryKeyValueStorage()
        log = ModuleLog()
        store = CountlyStore(storage, log)
        sp = store
        store.clear()
    }

    @AfterTest
    fun tearDown() {
        store.clear()
    }

    /**
     * Convenience function for recording event to countly store and generating a current timestamp
     * This wraps the messy recording function
     */
    private fun RecordEvent(eventKey: String, cs: CountlyStore) {
        val instant = UtilsTime.getCurrentInstant()
        cs.recordEventToEventQueue(eventKey, null, 1, 0.0, 10.0, instant.timestampMs, instant.hour, instant.dow, null, null, null, null)
    }

    /**
     * Convenience function for tests
     * Uses the event object to record an event to EQ
     * This wraps the messy recording function
     */
    private fun RecordEvent(e: Event, cs: CountlyStore) {
        cs.recordEventToEventQueue(e.key!!, e.segmentation, e.count, e.sum, e.dur, e.timestamp, e.hour, e.dow, e.id, e.pvid, e.cvid, e.peid)
    }

    /**
     * Convenience function for creating an event with just a event key
     * It populates other fields
     */
    private fun CreateEvent(eventKey: String): Event = Event().apply {
        key = eventKey
        hour = 3
        dow = 5
        cvid = "a"
        pvid = "t"
        peid = "o"
    }

    /**
     * When store is cleared, it should still return empty array
     */
    @Test
    fun getRequests_InitialState() {
        assertContentEquals(arrayOf(), store.getRequests())
    }

    /**
     * Adding and removing the same requests should produce an empty queue that is returned as empty array
     */
    @Test
    fun getRequests_AddRemoveRequest() {
        store.addRequest(requestEntries[0], false)
        store.removeRequest(requestEntries[0])
        assertContentEquals(arrayOf(), store.getRequests())
    }

    /**
     * Adding a single entry to the request queue should work as intended
     */
    @Test
    fun getRequests_AddSingleEntry() {
        store.addRequest(requestEntries[0], false)
        assertContentEquals(arrayOf(requestEntries[0]), store.getRequests())
    }

    /**
     * Adding two entries to the request queue should work as intended
     */
    @Test
    fun getRequests_AddTwoEntries() {
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1]), store.getRequests())
    }

    /**
     * An empty request is not added
     */
    @Test
    fun addRequest_emptyIsIgnored() {
        store.addRequest("", false)
        assertContentEquals(arrayOf(), store.getRequests())
        assertFalse(storage.contains("CONNECTIONS"))
    }

    /**
     * When store is cleared, it should still return empty array
     */
    @Test
    fun getEvents_InitialState() {
        assertContentEquals(arrayOf(), store.getEvents())
    }

    /**
     * Adding an event and then removing the whole list of events should result in an empty String array when requesting the list again.
     * This should not return 'null'
     */
    @Test
    fun getEvents_addEventRemoveAll() {
        RecordEvent(eKeys[0], store)
        store.removeEvents(store.getEventList())
        assertContentEquals(arrayOf(), store.getEvents())
    }

    @Test
    fun getEvents_addSingleEntry() {
        RecordEvent(eKeys[0], store)
        val eventJSONStrings = store.getEvents()
        assertEquals(eKeys[0], JSONObject(eventJSONStrings[0]).getString("key"))
        // this is good enough, we verify the entire JSON content is written in later unit tests
    }

    @Test
    fun getEvents_addTwoEntries() {
        RecordEvent(eKeys[0], store)
        RecordEvent(eKeys[1], store)
        val eventJSONStrs = store.getEvents()
        assertEquals(eKeys[0], JSONObject(eventJSONStrs[0]).getString("key"))
        assertEquals(eKeys[1], JSONObject(eventJSONStrs[1]).getString("key"))
        // this is good enough, we verify the entire JSON content is written in later unit tests
    }

    @Test
    fun getEventList_InitialState() {
        assertEquals(emptyList(), store.getEventList())
    }

    @Test
    fun getEventList_singleEvent() {
        val event1 = CreateEvent(eKeys[1])
        RecordEvent(event1, store)
        assertEquals(listOf(event1), store.getEventList())
    }

    /**
     * Event keys and segmentation values holding the event queue's delimiter, or a part of it, come back as recorded
     */
    @Test
    fun getEventList_eventTextHoldingTheDelimiter() {
        val event1 = CreateEvent("a:::b")
        event1.segmentation = mutableMapOf("url" to "x::::y", "address" to "fe80::1:::")
        val event2 = CreateEvent("::")
        val event3 = CreateEvent("c:")
        RecordEvent(event1, store)
        RecordEvent(event2, store)
        RecordEvent(event3, store)

        assertEquals(listOf(event1, event2, event3), store.getEventList())
    }

    /**
     * Validating 'getEventList' to make sure events are correctly ordered by their timestamp
     */
    @Test
    fun getEventList_sortingOfMultipleEvents() {
        val event1 = CreateEvent(eKeys[0])
        event1.timestamp = UtilsTime.currentTimestampMs()
        val event2 = CreateEvent(eKeys[1])
        event2.timestamp = UtilsTime.currentTimestampMs() - 60_000
        val event3 = CreateEvent(eKeys[2])
        event3.timestamp = UtilsTime.currentTimestampMs() - 30_000
        RecordEvent(event1, store)
        RecordEvent(event2, store)
        RecordEvent(event3, store)

        assertEquals(listOf(event2, event3, event1), store.getEventList())
    }

    /**
     * Events further apart than an Int can count in milliseconds, about 25 days, are still ordered by timestamp
     */
    @Test
    fun getEventList_sortsTimestampsFarApart() {
        val later = CreateEvent(eKeys[0]).apply { timestamp = 3_000_000_000L }
        val earlier = CreateEvent(eKeys[1]).apply { timestamp = 0L }
        RecordEvent(later, store)
        RecordEvent(earlier, store)

        assertEquals(listOf(earlier, later), store.getEventList())
    }

    /**
     * Store events with a bad string snippet in the middle.
     * The list should correctly return the correct entries and bad entry should be skipped
     */
    @Test
    fun getEventList_badJSONStored() {
        val event1 = CreateEvent(eKeys[0])
        event1.timestamp = UtilsTime.getCurrentInstant().timestampMs
        val event2 = CreateEvent(eKeys[1])
        event2.timestamp = UtilsTime.getCurrentInstant().timestampMs - 60_000

        //insert bad entry
        val joinedEventsWithBadJSON = event1.toJSON(ModuleLog()).toString() + ":::blah:::" + event2.toJSON(ModuleLog()).toString()
        storage.putString("EVENTS", joinedEventsWithBadJSON)

        assertEquals(listOf(event2, event1), store.getEventList())
    }

    /**
     * Store events with a null entry in the middle.
     * The list should correctly return the correct entries and bad entry should be skipped
     */
    @Test
    fun getEventList_nullEntryStored() {
        val event1 = CreateEvent(eKeys[2])
        event1.timestamp = UtilsTime.getCurrentInstant().timestampMs
        val event2 = CreateEvent(eKeys[3])
        event2.timestamp = UtilsTime.getCurrentInstant().timestampMs - 60_000

        //insert null entry
        val joinedEventsWithBadJSON = event1.toJSON(ModuleLog()).toString() + ":::{\"key\":null}:::" + event2.toJSON(ModuleLog()).toString()
        storage.putString("EVENTS", joinedEventsWithBadJSON)

        assertEquals(listOf(event2, event1), store.getEventList())
    }

    @Test
    fun removeRequest_notFirstConn() {
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        assertEquals(2, store.getRequests().size)
        store.removeRequest(requestEntries[1])
        assertEquals(1, store.getRequests().size)
    }

    @Test
    fun removeRequest_onlyRemovesFirstMatchingOne() {
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        store.addRequest(requestEntries[0], false)
        assertEquals(3, store.getRequests().size)
        store.removeRequest(requestEntries[0])
        assertContentEquals(arrayOf(requestEntries[1], requestEntries[0]), store.getRequests())
    }

    @Test
    fun recordEventToEventQueue() {
        val event = CreateEvent(eKeys[3])
        event.segmentation = HashMap<String, Any>(2).apply {
            put("segKey1", "segValue1")
            put("segKey2", "segValue2")
        }

        RecordEvent(event, store)

        val addedEvents = store.getEventList()
        assertEquals(1, addedEvents.size)
        val addedEvent = addedEvents[0]
        assertEquals(event, addedEvent)
        assertEquals(event.count, addedEvent.count)
        assertEquals(event.sum, addedEvent.sum, 0.000_000_1)
    }

    /**
     * The event queue holds at most 1000 events; later events are dropped
     */
    @Test
    fun recordEventToEventQueue_dropsEventsPastTheLimit() {
        val joined = (0 until 1000).joinToString(CountlyStore.DELIMITER) { CreateEvent("k$it").toJSON(ModuleLog()).toString() }
        store.writeEventDataToStorage(joined)
        assertEquals(1000, store.getEventQueueSize())

        RecordEvent(eKeys[0], store)

        assertEquals(1000, store.getEventQueueSize())
        assertTrue(store.getEventList().none { it.key == eKeys[0] })
    }

    @Test
    fun testRemoveEvents() {
        val event1 = CreateEvent(eKeys[1])
        event1.timestamp = UtilsTime.currentTimestampMs() - 60_000
        val event2 = CreateEvent(eKeys[2])
        event2.timestamp = UtilsTime.currentTimestampMs() - 30_000
        val event3 = CreateEvent(eKeys[3])
        event3.timestamp = UtilsTime.currentTimestampMs()

        RecordEvent(event1, store)
        RecordEvent(event2, store)

        val eventsToRemove = store.getEventList()

        RecordEvent(event3, store)

        store.removeEvents(eventsToRemove)

        val events = store.getEventList()
        assertEquals(1, events.size)
        assertEquals(event3, events[0])
    }

    @Test
    fun testClear() {
        assertFalse(storage.contains("EVENTS"))
        assertFalse(storage.contains("CONNECTIONS"))
        store.addRequest("blah", false)
        RecordEvent(eKeys[0], store)
        assertTrue(storage.contains("EVENTS"))
        assertTrue(storage.contains("CONNECTIONS"))
        store.clear()
        assertFalse(storage.contains("EVENTS"))
        assertFalse(storage.contains("CONNECTIONS"))
    }

    /**
     * Validate that the setter and getter for cached advertising ID is working as expected
     */
    @Test
    fun setGetAdvertisingId() {
        assertEquals("", sp.getCachedAdvertisingId())
        sp.setCachedAdvertisingId("qwe")
        assertEquals("qwe", store.getCachedAdvertisingId())
        sp.setCachedAdvertisingId("")
        assertEquals("", sp.getCachedAdvertisingId())
        sp.setCachedAdvertisingId("123")
        assertEquals("123", sp.getCachedAdvertisingId())
    }

    /**
     * Validate that the setter and getter for remote config preferences is working as expected
     */
    @Test
    fun setGetRemoteConfigValues() {
        assertEquals("", sp.getRemoteConfigValues())
        sp.setRemoteConfigValues("qwe")
        assertEquals("qwe", sp.getRemoteConfigValues())
        sp.setRemoteConfigValues("")
        assertEquals("", sp.getRemoteConfigValues())
        sp.setRemoteConfigValues("123")
        assertEquals("123", sp.getRemoteConfigValues())
    }

    /**
     * Validate that the setter and getter for star rating preferences is working as expected
     */
    @Test
    fun setGetStarRatingPreferences() {
        assertEquals("", sp.getStarRatingPreferences())
        sp.setStarRatingPreferences("abc")
        assertEquals("abc", sp.getStarRatingPreferences())
        sp.setStarRatingPreferences("")
        assertEquals("", sp.getStarRatingPreferences())
        sp.setStarRatingPreferences("123")
        assertEquals("123", sp.getStarRatingPreferences())
    }

    /**
     * Removing a non existing request should cause no problems or changes
     */
    @Test
    fun removeRequest_nonExisting() {
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        assertEquals(2, store.getRequests().size)
        store.removeRequest(requestEntries[2])
        assertEquals(2, store.getRequests().size)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1]), store.getRequests())
    }

    /** A request being sent that an update rewrites in its place is removed as the update left it. */
    @Test
    fun removeSentRequest_rewrittenInItsPlace_removesTheRewrite() {
        store.addRequest("a=1", false)
        store.addRequest("b=1", false)
        assertTrue(store.markRequestBeingSent("a=1"))

        store.updateRequests { requests -> requests.map { it.replace("=1", "=2") } }
        store.removeSentRequest("a=1")

        assertContentEquals(arrayOf("b=2"), store.getRequests())
    }

    /** An update that leaves out a request before the one being sent does not move the removal to another request. */
    @Test
    fun removeSentRequest_anEarlierRequestLeftOut_removesTheRequestItself() {
        store.addRequest("a=1", false)
        store.addRequest("b=1", false)
        store.addRequest("c=1", false)
        assertTrue(store.markRequestBeingSent("b=1"))

        store.updateRequests { requests -> requests.filter { it != "a=1" } }
        store.removeSentRequest("b=1")

        assertContentEquals(arrayOf("c=1"), store.getRequests())
    }

    /** A request being sent that an update leaves out is gone, and its removal removes nothing else. */
    @Test
    fun removeSentRequest_leftOut_removesNothingElse() {
        store.addRequest("a=1", false)
        store.addRequest("b=1", false)
        assertTrue(store.markRequestBeingSent("a=1"))

        store.updateRequests { requests -> requests.filter { it != "a=1" } }
        store.addRequest("a=1", false)
        store.removeSentRequest("a=1")

        assertContentEquals(arrayOf("b=1", "a=1"), store.getRequests())
    }

    /** A request the queue no longer holds can not be marked as being sent. */
    @Test
    fun markRequestBeingSent_notQueued_isRefused() {
        store.addRequest("a=1", false)

        assertFalse(store.markRequestBeingSent("b=1"))
    }

    /**
     * Validating that 'replaceRequests' and 'replaceRequestList' work as intended
     */
    @Test
    fun replaceRequestQueue() {
        //add initial requests
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1]), store.getRequests())

        //replace with a new queue in array form
        store.replaceRequests(arrayOf(requestEntries[2], requestEntries[3], requestEntries[4]))
        assertContentEquals(arrayOf(requestEntries[2], requestEntries[3], requestEntries[4]), store.getRequests())

        //replace with a new queue in List form
        store.replaceRequestList(listOf(requestEntries[5], requestEntries[6]))
        assertContentEquals(arrayOf(requestEntries[5], requestEntries[6]), store.getRequests())
    }

    /**
     * Validating that 'deleteOldestRequest' deletes the oldest request
     */
    @Test
    fun deleteOldestRequest() {
        store.maxRequestQueueSize = 5
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        store.addRequest(requestEntries[2], false)
        store.addRequest(requestEntries[3], false)
        store.addRequest(requestEntries[4], false)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1], requestEntries[2], requestEntries[3], requestEntries[4]), store.getRequests())

        store.maxRequestQueueSize = 3
        store.addRequest(requestEntries[5], false)
        assertContentEquals(arrayOf(requestEntries[3], requestEntries[4], requestEntries[5]), store.getRequests())
        assertEquals(mapOf("w310" to 3), log.pendingLogCodes())
    }

    /**
     * Validating that 'checkAndRemoveTooOldRequests' would delete old requests
     */
    @Test
    fun deleteOldRequests() {
        // add requests with old timestamps and a new/weird one
        store.addRequest(oldRequestEntries[0], false)
        store.addRequest(requestEntries[0], false)
        store.addRequest(oldRequestEntries[1], false)
        store.addRequest(oldRequestEntries[2], false)

        // nothing erased as no age limit set
        assertContentEquals(arrayOf(oldRequestEntries[0], requestEntries[0], oldRequestEntries[1], oldRequestEntries[2]), store.getRequests())
        val requests = store.getRequests().toMutableList()
        val beforeQueueSize = requests.size
        store.checkAndRemoveTooOldRequests(requests)
        assertEquals(beforeQueueSize, requests.size)
        assertEquals(listOf(oldRequestEntries[0], requestEntries[0], oldRequestEntries[1], oldRequestEntries[2]), requests)

        // with age limit, all but weird/new one removed
        store.setRequestAgeLimit(1)
        store.checkAndRemoveTooOldRequests(requests)
        assertEquals(beforeQueueSize, 3 + requests.size)
        assertEquals(listOf(requestEntries[0]), requests)
        assertEquals(mapOf("w330" to 3), log.pendingLogCodes())
    }

    @Test
    fun deleteOldRequests_emptyQueue() {
        val queue = store.getRequests().toMutableList()
        val beforeQueueSize = queue.size
        store.checkAndRemoveTooOldRequests(queue)
        assertEquals(beforeQueueSize, queue.size)
    }

    @Test
    fun addRequest_MaxQueueLimit_requestAge() {
        store.setLimits(3)
        store.setRequestAgeLimit(1)
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        store.addRequest(requestEntries[2], false)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1], requestEntries[2]), store.getRequests())

        store.addRequest(oldRequestEntries[0], false)
        assertContentEquals(arrayOf(requestEntries[1], requestEntries[2], oldRequestEntries[0]), store.getRequests())

        store.addRequest(oldRequestEntries[1], false)
        assertContentEquals(arrayOf(requestEntries[1], requestEntries[2], oldRequestEntries[1]), store.getRequests())

        store.addRequest(requestEntries[3], false)
        assertContentEquals(arrayOf(requestEntries[1], requestEntries[2], requestEntries[3]), store.getRequests())
        assertEquals(mapOf("w310" to 1, "w330" to 2), log.pendingLogCodes())
    }

    /**
     * Validating that the max request queue size is respected,
     * And that it removes the oldest entry when it is about to be exceeded
     */
    @Test
    fun addRequest_MaxQueueLimit() {
        store.setLimits(2)
        store.addRequest(requestEntries[0], false)
        store.addRequest(requestEntries[1], false)
        assertContentEquals(arrayOf(requestEntries[0], requestEntries[1]), store.getRequests())
        store.addRequest(requestEntries[2], false)
        assertContentEquals(arrayOf(requestEntries[1], requestEntries[2]), store.getRequests())
        store.addRequest(requestEntries[3], false)
        assertContentEquals(arrayOf(requestEntries[2], requestEntries[3]), store.getRequests())
        store.addRequest(requestEntries[4], false)
        assertContentEquals(arrayOf(requestEntries[3], requestEntries[4]), store.getRequests())
        assertEquals(2, sp.maxRequestQueueSize)
        assertEquals(mapOf("w310" to 3), log.pendingLogCodes())
    }

    /**
     * A request written in sync reaches storage before addRequest returns
     */
    @Test
    fun addRequest_writeInSyncFlushes() {
        store.addRequest(requestEntries[0], false)
        assertEquals(0, storage.flushCount)
        store.addRequest(requestEntries[1], true)
        assertEquals(1, storage.flushCount)
    }

    /**
     * Validate that setting and retrieving device ID and device ID type works as intended
     */
    @Test
    fun testDeviceIDStorage() {
        val values = arrayOf("aa", null, "bb", "", "cc")
        val values2 = arrayOf("11", "22", null, "33", "")

        assertNull(sp.getDeviceID())
        assertNull(sp.getDeviceIDType())

        for (a in values.indices) {
            sp.setDeviceID(values[a])
            assertEquals(values[a], sp.getDeviceID())
            assertNotEquals(values[a], sp.getDeviceIDType())

            sp.setDeviceIDType(values2[a])
            assertEquals(values2[a], sp.getDeviceIDType())
            assertEquals(values[a], sp.getDeviceID())
        }
    }

    /**
     * Validating basic functionality of setting and retrieving schema version
     */
    @Test
    fun settingRetrievingSchemaVersion() {
        //test default
        assertEquals(-1, sp.getDataSchemaVersion())

        sp.setDataSchemaVersion(0)
        assertEquals(0, sp.getDataSchemaVersion())

        sp.setDataSchemaVersion(5)
        assertEquals(5, sp.getDataSchemaVersion())

        sp.setDataSchemaVersion(100)
        assertEquals(100, sp.getDataSchemaVersion())
    }

    /**
     * Validating 'anythingSetInStorage' separately
     */
    @Test
    fun validatingAnythingSetInStorageSeparate() {
        assertFalse(sp.anythingSetInStorage())

        sp.addRequest("234ff", false)
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.replaceRequestList(ArrayList())
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        store.recordEventToEventQueue("dfdf", null, 5, 5.0, 3.0, 34_545L, 4, 2, null, null, null, null)
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setStarRatingPreferences("dfg")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setCachedAdvertisingId("iop")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setDataSchemaVersion(44)
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setDeviceID("fdf")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setRemoteConfigValues("yui")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setDeviceIDType("bb")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setServerConfig("qwe")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        sp.setHealthCheckCounterState("{}")
        assertTrue(sp.anythingSetInStorage())
        store.clear()

        assertFalse(sp.anythingSetInStorage())
    }

    /**
     * Validating 'anythingSetInStorage' by adding all possible storage entries
     */
    @Test
    fun validatingAnythingSetInStorageAggregate() {
        assertFalse(sp.anythingSetInStorage())

        sp.addRequest("234ff", false)
        assertTrue(sp.anythingSetInStorage())

        sp.replaceRequestList(ArrayList())
        assertTrue(sp.anythingSetInStorage())

        store.recordEventToEventQueue("dfdf", null, 5, 5.0, 3.0, 34_545L, 4, 2, null, null, null, null)
        assertTrue(sp.anythingSetInStorage())

        sp.setStarRatingPreferences("dfg")
        assertTrue(sp.anythingSetInStorage())

        sp.setCachedAdvertisingId("iop")
        assertTrue(sp.anythingSetInStorage())

        sp.setRemoteConfigValues("yui")
        assertTrue(sp.anythingSetInStorage())

        sp.setDeviceID("fdf")
        assertTrue(sp.anythingSetInStorage())

        sp.setDeviceIDType("bb")
        assertTrue(sp.anythingSetInStorage())

        sp.setDataSchemaVersion(44)
        assertTrue(sp.anythingSetInStorage())

        sp.setServerConfig("qwe")
        assertTrue(sp.anythingSetInStorage())
    }

    /**
     * Testing 'getEventQueueSize' in a scenario where the event queue is an empty string
     */
    @Test
    fun getEventQueueSizeEmpty() {
        store.writeEventDataToStorage("")
        assertEquals(0, sp.getEventQueueSize())
    }

    /**
     * Testing 'getEventQueueSize' in a scenario where the event queue contains 2 "events"
     */
    @Test
    fun getEventQueueSizeSimple() {
        store.writeEventDataToStorage("a" + CountlyStore.DELIMITER + "b")
        assertEquals(2, sp.getEventQueueSize())
    }

    /**
     * Validate 'getEventsForRequestAndEmptyEventQueue' in a situation where there are no events
     * This should return an empty array
     */
    @Test
    fun getEventsForRequestAndEmptyEventQueueWithNoEvents() {
        store.writeEventDataToStorage("")
        assertEquals("%5B%5D", sp.getEventsForRequestAndEmptyEventQueue())
        assertEquals(0, sp.getEventQueueSize())
    }

    /**
     * Validate 'getEventsForRequestAndEmptyEventQueue' in a situation where there are 2 events
     * Both event should be added to the return value
     */
    @Test
    fun getEventsForRequestAndEmptyEventQueueWithSimpleEvents() {
        val event1 = CreateEvent(eKeys[0])
        store.addEvent(event1)
        val event2 = CreateEvent(eKeys[1])
        store.addEvent(event2)

        val jsonToEncode = "[" + event1.toJSON(ModuleLog()).toString() + "," + event2.toJSON(ModuleLog()).toString() + "]"
        val expected = UtilsNetworking.urlEncodeString(jsonToEncode)
        assertEquals(expected, sp.getEventsForRequestAndEmptyEventQueue())
        assertEquals(0, sp.getEventQueueSize())
    }

    @Test
    fun getSetServerConfig() {
        store.clear()
        assertNull(sp.getServerConfig())
        sp.setServerConfig("qwe")
        assertEquals("qwe", sp.getServerConfig())
    }

    @Test
    fun getSetContentTriggerGaps() {
        assertEquals("", sp.getContentTriggerGaps())
        sp.setContentTriggerGaps("[1,2]")
        assertEquals("[1,2]", sp.getContentTriggerGaps())
    }

    @Test
    fun getSetHealthCheckCounterState() {
        assertEquals("", sp.getHealthCheckCounterState())
        sp.setHealthCheckCounterState("{\"el\":1}")
        assertEquals("{\"el\":1}", sp.getHealthCheckCounterState())
    }

    /**
     * With a performance counter collector set, the store's operations add their durations to it
     */
    @Test
    fun performanceCountersTrackStoreOperations() {
        val pcc = PerformanceCounterCollector()
        store.pcc = pcc
        store.addRequest(requestEntries[0], false)
        store.removeRequest(requestEntries[0])
        RecordEvent(eKeys[0], store)
        sp.getEventsForRequestAndEmptyEventQueue()

        val counters = pcc.ReturnResults().lines().filter { it.isNotEmpty() }.map { it.substringBefore(" - ") }
        assertTrue(counters.containsAll(listOf(
            "CountlyStore_addRequest",
            "CountlyStore_removeRequest",
            "CountlyStore_getRequests",
            "CountlyStore_storageReadRequestQueue",
            "CountlyStore_storageWriteRequestQueue",
            "CountlyStore_recordEventToEventQueue",
            "CountlyStore_addEvent",
            "CountlyStore_getEventList",
            "CountlyStore_getEvents",
            "CountlyStore_joinEvents",
            "CountlyStore_storageReadEventQueue",
            "CountlyStore_storageWriteEventQueue",
            "CountlyStore_getEventsForRequestAndEmptyEventQueue",
            "CountlyStore_removeEvents",
        )), "counters: $counters")
    }

    /**
     * The automatic crash count grows by one per crash and is reset when taken
     */
    @Test
    fun automaticCrashCount() {
        assertEquals(0, sp.takeAutomaticCrashCount())
        sp.incrementAutomaticCrashCount()
        sp.incrementAutomaticCrashCount()
        assertEquals(2, sp.takeAutomaticCrashCount())
        assertEquals(0, sp.takeAutomaticCrashCount())
        assertFalse(storage.contains("HEALTH_CHECK_AUTOMATIC_CRASHES"))
    }

    /** With tracking turned off in the behavior settings, no request is queued. */
    @Test
    fun addRequest_trackingDisabled_requestIsNotAdded() {
        val warnings = mutableListOf<String>()
        log.SetListener { message, level -> if (level == ModuleLog.LogLevel.Warning) warnings += message }
        val configProvider = DefaultsConfigurationProvider().apply { trackingEnabled = false }
        store.setConfigurationProvider(configProvider)

        store.addRequest("abc", false)

        assertEquals(0, store.getRequests().size)
        assertEquals(listOf("[CountlyStore] addRequest, Tracking config is disabled, request will not be added to the request queue."), warnings)
        assertEquals(mapOf("w505" to 1), log.pendingLogCodes())

        configProvider.trackingEnabled = true
        store.addRequest("abc", false)
        assertEquals(listOf("abc"), store.getRequests().toList())
    }

    /** With tracking turned off in the behavior settings, no event is queued. */
    @Test
    fun addEvent_trackingDisabled_eventIsNotAdded() {
        val warnings = mutableListOf<String>()
        log.SetListener { message, level -> if (level == ModuleLog.LogLevel.Warning) warnings += message }
        val configProvider = DefaultsConfigurationProvider().apply { trackingEnabled = false }
        store.setConfigurationProvider(configProvider)

        RecordEvent(eKeys[0], store)

        assertEquals(0, store.getEventQueueSize())
        assertEquals(listOf("[CountlyStore] addEvent, Tracking config is disabled, event will not be added to the request queue."), warnings)
        assertEquals(mapOf("w505" to 1), log.pendingLogCodes())

        configProvider.trackingEnabled = true
        RecordEvent(eKeys[0], store)
        assertEquals(1, store.getEventQueueSize())
    }

    /**
     * A queue filled under one request queue size and then used by an instance with a smaller one: nothing is dropped
     * until a request is added, then the gradual cleaner drops at most 100 requests per added request, until the queue
     * fits the smaller size.
     */
    @Test
    fun addRequest_maxQueueSizeLimit_Scenario() = runCountlyTest {
        val first = Countly().init(TestUtils.createBaseConfig(testScheduler).setMaxRequestQueueSize(250).also { it.storageOverride = storage })
        assertEquals(0, store.getRequests().size)

        addRequests(300, first.countlyStore!!)
        assertEquals(250, store.getRequests().size)

        val second = Countly().init(TestUtils.createBaseConfig(testScheduler).setMaxRequestQueueSize(10).also { it.storageOverride = storage })
        assertEquals(250, store.getRequests().size)

        addRequests(1, second.countlyStore!!)
        assertEquals(150, store.getRequests().size)

        addRequests(1, second.countlyStore!!)
        assertEquals(50, store.getRequests().size)

        addRequests(1, second.countlyStore!!)
        assertEquals(10, store.getRequests().size)

        addRequests(17, second.countlyStore!!)
        assertEquals(10, store.getRequests().size)
        first.stop()
        second.halt()
    }

    private fun addRequests(count: Int, countlyStore: CountlyStore) {
        for (i in 0 until count) {
            countlyStore.addRequest("request$i", false)
        }
    }

    /** A long instance name gives a namespace well inside file name limits, and two such names stay apart. */
    @Test
    fun sanitizeNamespace_capsTheFileNameLength() {
        val longName = "x".repeat(400)

        val sanitized = CountlyStore.sanitizeNamespace(longName)

        assertTrue(sanitized.length < 200, "the namespace must stay well inside file name limits, was ${sanitized.length}")
        assertNotEquals(sanitized, CountlyStore.sanitizeNamespace("$longName-other"))
    }

    /** Namespaces hold only file-safe characters, are the same for the same name, and differ for names spelled apart. */
    @Test
    fun sanitizeNamespace_isFileSafeAndCollisionResistant() {
        assertEquals("", CountlyStore.sanitizeNamespace(null))
        assertEquals("", CountlyStore.sanitizeNamespace(""))

        val sanitized = CountlyStore.sanitizeNamespace("My App/Prod:1")
        assertTrue(sanitized.matches(Regex("[A-Za-z0-9_]+")), sanitized)
        assertEquals(sanitized, CountlyStore.sanitizeNamespace("My App/Prod:1"))
        assertNotEquals(CountlyStore.sanitizeNamespace("a.b"), CountlyStore.sanitizeNamespace("a-b"))
    }

    /** The namespace is the readable part of the name and the name's FNV-1a hash, as upstream names its files. */
    @Test
    fun sanitizeNamespace_matchesUpstreamFileNames() {
        assertEquals("first_" + upstreamHash("first"), CountlyStore.sanitizeNamespace("first"))
        assertEquals("a_b_" + upstreamHash("a.b"), CountlyStore.sanitizeNamespace("a.b"))
    }

    /** Two stored request queues join into one that holds the requests of the first, then those of the second. */
    @Test
    fun joinedRequestQueues_holdsTheEarlierRequestsThenTheLater() {
        assertEquals("a:::b:::c", CountlyStore.joinedRequestQueues("a:::b", "c"))
        assertEquals("c", CountlyStore.joinedRequestQueues("", "c"))
        assertEquals("a:::b", CountlyStore.joinedRequestQueues("a:::b", ""))
        assertEquals("", CountlyStore.joinedRequestQueues("", ""))
    }

    /** FNV-1a over the UTF-16 units of [name], printed as Java's Integer.toHexString does. */
    private fun upstreamHash(name: String): String {
        var hash = 0x811C9DC5.toInt()
        for (c in name) {
            hash = hash xor c.code
            hash *= 0x01000193
        }
        return hash.toUInt().toString(16)
    }
}
