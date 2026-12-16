// Tests for the migration from the platform's official Countly SDK. The store takes the device ID, the queued
// requests and the recorded events that the official SDK stored: before its own, once, written to storage before the
// official SDK's queues are removed, and without a second copy of anything when an earlier run ended in the middle.
// Storage that can not be read changes nothing. An init migrates only with the config's option and only for the
// default instance, and what it took is sent as it was queued.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MigrationFromOfficialSdkTests {
    private val storage = InMemoryKeyValueStorage()
    private val log = LogRecorder()
    private val L = ModuleLog().also { it.SetListener(log) }

    private val officialRequests = listOf(
        "app_key=key&timestamp=1700000000001&device_id=official-id&begin_session=1",
        "app_key=key&timestamp=1700000000002&device_id=official-id&events=%5B%5D",
    )

    /** An event as an official SDK recorded it, at [timestamp]. */
    private fun event(key: String, timestamp: Long): Event {
        val event = Event()
        event.key = key
        event.count = 1
        event.timestamp = timestamp
        event.hour = 10
        event.dow = 2
        return event
    }

    private val officialEvents = listOf(event("first", 1_700_000_000_003L), event("second", 1_700_000_000_004L))

    /** The storage of an official SDK with a device ID it generated, two queued requests and two recorded events. */
    private fun officialStorage() = InMemoryOfficialSdkStorage("official-id", DeviceIdType.OPEN_UDID, officialRequests, officialEvents)

    @Test
    fun migration_takesTheDeviceIdTheRequestsAndTheEvents() {
        val store = CountlyStore(storage, L)

        store.migrateFromOfficialSdk(officialStorage(), customDeviceIdProvided = false, L)

        assertEquals("official-id", store.getDeviceID())
        assertEquals("OPEN_UDID", store.getDeviceIDType())
        assertEquals(officialRequests, store.getRequests().toList())
        assertEquals(officialEvents, store.getEventList())
    }

    @Test
    fun migration_putsWhatItTakesBeforeTheQueued() {
        val store = CountlyStore(storage, L)
        store.addRequest("app_key=key&timestamp=1700000000009&device_id=own-id&end_session=1", false)
        val ownEvent = event("own", 1_700_000_000_008L)
        store.addEvent(ownEvent)

        store.migrateFromOfficialSdk(officialStorage(), customDeviceIdProvided = false, L)

        assertEquals(officialRequests + "app_key=key&timestamp=1700000000009&device_id=own-id&end_session=1", store.getRequests().toList())
        assertEquals(officialEvents + ownEvent, store.getEventList())
    }

    @Test
    fun migration_keepsADeviceIdOfThisSdk() {
        val store = CountlyStore(storage, L)
        store.setDeviceID("own-id")
        store.setDeviceIDType(DeviceIdType.DEVELOPER_SUPPLIED.name)

        store.migrateFromOfficialSdk(officialStorage(), customDeviceIdProvided = true, L)

        assertEquals("own-id", store.getDeviceID())
        assertEquals("DEVELOPER_SUPPLIED", store.getDeviceIDType())
        assertEquals(officialRequests, store.getRequests().toList())
    }

    @Test
    fun migration_tellsTheOfficialStorageWhetherTheConfigGivesADeviceId() {
        val official = officialStorage()

        CountlyStore(storage, L).migrateFromOfficialSdk(official, customDeviceIdProvided = true, L)

        assertEquals(true, official.customDeviceIdProvided)
    }

    @Test
    fun migration_marksTheOfficialStorage_andASecondOneTakesNothing() {
        val store = CountlyStore(storage, L)
        val official = officialStorage()
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)
        assertTrue(official.migrated)
        store.replaceRequestList(emptyList())

        //the official SDK ran once more: what it stored after the migration stays where it is
        official.requests = listOf("app_key=key&timestamp=1700000000010&device_id=official-id&end_session=1")
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(emptyList(), store.getRequests().toList())
    }

    /** What the migration took is in storage, where it outlives the process, before the official SDK's queues go. */
    @Test
    fun migration_writesToStorageBeforeTheOfficialQueuesAreRemoved() {
        val official = officialStorage()
        var requestsInStorage: List<String>? = null
        var deviceIdInStorage: String? = null
        official.beforeMarkedMigrated = {
            val afterTheProcessEnded = CountlyStore(storage.persisted(), L)
            requestsInStorage = afterTheProcessEnded.getRequests().toList()
            deviceIdInStorage = afterTheProcessEnded.getDeviceID()
        }

        CountlyStore(storage, L).migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, requestsInStorage)
        assertEquals("official-id", deviceIdInStorage)
    }

    /** In explicit storage mode the queues wait in memory for the app's word; what the migration took does not. */
    @Test
    fun migrationInExplicitStorageMode_writesToStorageBeforeTheOfficialQueuesAreRemoved() {
        val official = officialStorage()
        var requestsInStorage: List<String>? = null
        var eventsInStorage: List<Event>? = null
        official.beforeMarkedMigrated = {
            val afterTheProcessEnded = CountlyStore(storage.persisted(), L)
            requestsInStorage = afterTheProcessEnded.getRequests().toList()
            eventsInStorage = afterTheProcessEnded.getEventList()
        }

        CountlyStore(storage, L, explicitStorageMode = true).migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, requestsInStorage)
        assertEquals(officialEvents, eventsInStorage)
    }

    /**
     * The process ended after the store wrote what it took and before the official SDK's queues were removed: the next
     * run finds both, and takes nothing a second time.
     */
    @Test
    fun migrationAfterOneThatEndedBeforeTheOfficialQueuesWereRemoved_takesNothingTwice() {
        val official = officialStorage()
        var storageWhenTheProcessEnded: InMemoryKeyValueStorage? = null
        official.beforeMarkedMigrated = { storageWhenTheProcessEnded = storage.persisted() }
        CountlyStore(storage, L).migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        val nextStart = CountlyStore(storageWhenTheProcessEnded!!, L)
        val officialAsItWas = officialStorage()
        nextStart.migrateFromOfficialSdk(officialAsItWas, customDeviceIdProvided = false, L)

        assertEquals("official-id", nextStart.getDeviceID())
        assertEquals(officialRequests, nextStart.getRequests().toList())
        assertEquals(officialEvents, nextStart.getEventList())
        assertTrue(officialAsItWas.migrated)
    }

    /** A request the official SDK queued twice is taken twice: only what the queue already holds is left out. */
    @Test
    fun migration_takesARequestTheOfficialSdkQueuedTwice_twice() {
        val store = CountlyStore(storage, L)
        val official = InMemoryOfficialSdkStorage(requests = listOf(officialRequests[0], officialRequests[0]))

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(listOf(officialRequests[0], officialRequests[0]), store.getRequests().toList())
    }

    @Test
    fun migrationOfStorageThatCanNotBeReadYet_changesNothing_andTheNextOneTakesIt() {
        val store = CountlyStore(storage, L)
        val official = officialStorage()
        official.readable = false

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertNull(store.getDeviceID())
        assertEquals(emptyList(), store.getRequests().toList())
        assertFalse(official.migrated)

        official.readable = true
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals("official-id", store.getDeviceID())
        assertEquals(officialRequests, store.getRequests().toList())
    }

    /**
     * While this SDK's own request queue can not be read, as on iOS before the device's first unlock, storage writes
     * nothing of it and the queued requests are not known: what was taken would be lost with the process, or taken
     * a second time.
     */
    @Test
    fun migrationWhileTheOwnRequestQueueCanNotBeReadYet_changesNothing_andTheNextOneTakesIt() {
        var requestQueueRead = false
        val storageWithUnreadQueue = object : KeyValueStorage by storage {
            override fun holdsUnreadValue(key: String): Boolean = key == CountlyStore.REQUEST_PREFERENCE && !requestQueueRead
        }
        val store = CountlyStore(storageWithUnreadQueue, L)
        val official = officialStorage()

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertNull(store.getDeviceID())
        assertEquals(emptyList(), store.getRequests().toList())
        assertEquals(0, official.readCount)
        assertFalse(official.migrated)
        assertEquals(officialRequests, official.requests)
        assertEquals(
            listOf("[MigrationFromOfficialSdk] The request queue can not be read yet, the official SDK's data is left for the next init"),
            log.messages(ModuleLog.LogLevel.Warning),
        )

        requestQueueRead = true
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals("official-id", store.getDeviceID())
        assertEquals(officialRequests, store.getRequests().toList())
        assertTrue(official.migrated)
    }

    @Test
    fun migrationOfStorageThatFailsToRead_changesNothing_andSaysSo() {
        val store = CountlyStore(storage, L)
        val official = officialStorage()
        official.readFailure = IllegalStateException("damaged")

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertNull(store.getDeviceID())
        assertEquals(emptyList(), store.getRequests().toList())
        assertEquals(emptyList(), store.getEventList())
        assertFalse(official.migrated)
        val errors = log.messages(ModuleLog.LogLevel.Error)
        assertEquals(1, errors.size, "$errors")
        assertTrue(errors[0].startsWith("[MigrationFromOfficialSdk] The official SDK's storage could not be read, nothing of it is migrated, ["), errors[0])
        assertTrue(errors[0].endsWith("IllegalStateException: damaged]"), errors[0])
    }

    /** The store keeps what it took, and the next run finds it there and takes nothing twice. */
    @Test
    fun migrationWhoseOfficialStorageFailsToBeMarked_keepsWhatItTook_andSaysSo() {
        val store = CountlyStore(storage, L)
        val official = officialStorage()
        official.beforeMarkedMigrated = { throw IllegalStateException("read-only") }

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, store.getRequests().toList())
        assertFalse(official.migrated)
        val errors = log.messages(ModuleLog.LogLevel.Error)
        assertEquals(1, errors.size, "$errors")
        assertTrue(errors[0].startsWith("[MigrationFromOfficialSdk] The official SDK's storage could not be marked as migrated, the next init tries again, ["), errors[0])
        assertTrue(errors[0].endsWith("IllegalStateException: read-only]"), errors[0])

        official.beforeMarkedMigrated = {}
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, store.getRequests().toList())
        assertTrue(official.migrated)
    }

    /**
     * What was taken is in the store, where this run sends it, and the official storage keeps its data: a process
     * that ended now would otherwise leave neither storage with the device ID and the requests.
     */
    @Test
    fun migrationWhoseOwnStorageFailsToBeWritten_leavesTheOfficialStorageAsItIs_andSaysSo() {
        var storageCanBeWritten = false
        val storageThatFailsToWrite = object : KeyValueStorage by storage {
            override fun flush(): Boolean = storageCanBeWritten && storage.flush()
        }
        val store = CountlyStore(storageThatFailsToWrite, L)
        val official = officialStorage()

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals("official-id", store.getDeviceID())
        assertEquals(officialRequests, store.getRequests().toList())
        assertFalse(official.migrated)
        assertEquals(officialRequests, official.requests)
        assertEquals(
            listOf("[MigrationFromOfficialSdk] What was taken could not be written to storage, the official SDK's data is left for the next init"),
            log.messages(ModuleLog.LogLevel.Warning),
        )

        storageCanBeWritten = true
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, store.getRequests().toList())
        assertTrue(official.migrated)
    }

    /** As with a mark that fails with an exception: the store keeps what it took, and the next run takes nothing twice. */
    @Test
    fun migrationWhoseOfficialStorageCanNotWriteItsMark_keepsWhatItTook_andSaysSo() {
        val store = CountlyStore(storage, L)
        val official = officialStorage()
        official.markCanBeWritten = false

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, store.getRequests().toList())
        assertFalse(official.migrated)
        assertEquals(
            listOf("[MigrationFromOfficialSdk] The official SDK's storage could not be marked as migrated, the next init tries again"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Info).filter { it.startsWith("[MigrationFromOfficialSdk] Took") })

        official.markCanBeWritten = true
        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertEquals(officialRequests, store.getRequests().toList())
        assertTrue(official.migrated)
    }

    /** An official SDK that stored nothing leaves the store as it is, and its storage is marked all the same. */
    @Test
    fun migrationOfAnOfficialSdkThatStoredNothing_changesNothing() {
        val store = CountlyStore(storage, L)
        val official = InMemoryOfficialSdkStorage()

        store.migrateFromOfficialSdk(official, customDeviceIdProvided = false, L)

        assertNull(store.getDeviceID())
        assertNull(store.getDeviceIDType())
        assertEquals(emptyList(), store.getRequests().toList())
        assertEquals(emptyList(), store.getEventList())
        assertTrue(official.migrated)
    }

    @AfterTest
    fun removeNamedInstances() {
        Countly.removeInstance("other")
    }

    /**
     * An instance of the base config with manual sessions, changed by [configure], over [official] as the official
     * SDK's storage, that fetches no server configuration and sends no health check.
     */
    private fun TestScope.initCountly(
        official: InMemoryOfficialSdkStorage,
        server: TestServer = TestServer(StandardTestDispatcher(testScheduler)),
        deviceId: String? = null,
        countly: Countly = Countly(),
        configure: CountlyConfig.() -> Unit = {},
    ): Countly {
        val config = TestUtils.createBaseConfig(testScheduler, server, deviceId)
            .enableManualSessionControl()
            .disableSDKBehaviorSettingsUpdates()
            .disableHealthCheck()
        config.officialSdkStorageOverride = official
        config.configure()
        return countly.init(config)
    }

    @Test
    fun initWithoutTheOption_doesNotReadTheOfficialStorage() = runCountlyTest {
        val official = officialStorage()

        val countly = initCountly(official)

        assertEquals(0, official.readCount)
        assertFalse(official.migrated)
        assertEquals(emptyList(), countly.countlyStore!!.getRequests().toList())
        assertTrue(countly.deviceId().getID() != "official-id")
    }

    @Test
    fun initWithTheOption_takesTheOfficialSdksData() = runCountlyTest {
        val official = officialStorage()

        val countly = initCountly(official) { enableMigrationFromOfficialSdk() }

        assertEquals("official-id", countly.deviceId().getID())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
        assertEquals(officialRequests, countly.countlyStore!!.getRequests().toList())
        assertEquals(officialEvents, countly.countlyStore!!.getEventList())
        assertTrue(official.migrated)
        assertEquals(false, official.customDeviceIdProvided)
    }

    /** A stored device ID goes before the config's, and the official SDK's is a stored one. */
    @Test
    fun initWithTheOption_usesTheOfficialSdksDeviceIdAndNotTheConfigs() = runCountlyTest {
        val official = officialStorage()

        val countly = initCountly(official, deviceId = "config-id") { enableMigrationFromOfficialSdk() }

        assertEquals("official-id", countly.deviceId().getID())
        assertEquals(true, official.customDeviceIdProvided)
    }

    /** An instance with a name has storage of its own, and the official SDK's data belongs to the default one. */
    @Test
    fun initOfANamedInstanceWithTheOption_doesNotReadTheOfficialStorage() = runCountlyTest {
        val official = officialStorage()

        val countly = initCountly(official, countly = Countly.instance("other")) { enableMigrationFromOfficialSdk() }

        assertEquals(0, official.readCount)
        assertEquals(emptyList(), countly.countlyStore!!.getRequests().toList())
    }

    /** The official SDK stamped its requests; the instance's timestamp offset moves the times of its own only. */
    @Test
    fun migratedRequests_areSentAsTheyWereQueued_underATimestampOffset() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))

        initCountly(officialStorage(), server) {
            enableMigrationFromOfficialSdk()
            setTimestampOffset(3_600_000L)
        }
        advanceTimeBy(130_000)

        val sent = server.received.filter { it.params["device_id"] == "official-id" }
        assertEquals(listOf("1700000000001", "1700000000002"), sent.take(2).map { it.params["timestamp"] })
        assertEquals("1", sent[0].params["begin_session"])
        assertEquals("[]", sent[1].params["events"])
    }

    /** Consent is asked for what an SDK records, and these were recorded before: they are sent as queued requests are. */
    @Test
    fun migratedRequests_areSentWhenConsentIsRequiredAndNotGiven() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))

        initCountly(officialStorage(), server) {
            enableMigrationFromOfficialSdk()
            setRequiresConsent(true)
        }
        advanceTimeBy(130_000)

        assertEquals(listOf("1700000000001", "1700000000002"), server.received.filter { it.params["device_id"] == "official-id" }.take(2).map { it.params["timestamp"] })
    }

    /** The events the official SDK recorded had the consent of their time: they go out in a request as stored events do. */
    @Test
    fun migratedEvents_areSentWhenConsentIsRequiredAndNotGiven() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))

        val countly = initCountly(officialStorage(), server) {
            enableMigrationFromOfficialSdk()
            setRequiresConsent(true)
        }
        advanceTimeBy(130_000)

        val sentEvents = server.received.mapNotNull { it.params["events"] }.filter { it != "[]" }
        assertEquals(1, sentEvents.size, "requests with events: $sentEvents")
        assertTrue("\"key\":\"first\"" in sentEvents[0] && "\"key\":\"second\"" in sentEvents[0], sentEvents[0])
        assertEquals(emptyList(), countly.countlyStore!!.getEventList())
    }

    /** While the proxy text can not be read as a proxy nothing is sent, and what was migrated waits with the rest. */
    @Test
    fun migratedRequests_areHeldWhileTheProxyCanNotBeUsed() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val proxyLog = LogRecorder()

        val countly = initCountly(officialStorage(), server) {
            enableMigrationFromOfficialSdk()
            setProxy("not ready")
            setLogListener(proxyLog)
        }
        countly.requestQueue().attemptToSendStoredRequests()
        advanceTimeBy(130_000)

        assertEquals(emptyList(), server.received)
        assertEquals(officialRequests, countly.countlyStore!!.getRequests().toList().take(2))
        assertEquals(
            listOf("[Routes] The proxy text cannot be read as host:port, http://host:port or socks5://host:port, nothing is sent until a proxy that can be read, or none, is set"),
            proxyLog.messages(ModuleLog.LogLevel.Error),
        )
    }
}
