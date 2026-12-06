// Tests for several instances in one process: the shared instance and named ones from Countly.instance(name), each
// with its own request queue, device ID, logging, timed events, pins and headers, the registry that hands them out,
// removal from it, handles kept past removal or teardown, and two stores over one namespace written at once. Ported
// from the Countly Android SDK's MultiInstanceTests. Each instance here keeps its data in a storage of its own, given
// through its config; the cases that need the SDK to pick the storage by namespace run on the JVM's file storage, in
// MultiInstanceStorageJvmTest. The push and native crash cases are not ported, as neither feature is, and the crash
// handler and lifecycle cases are ported with the crash and lifecycle tests.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withContext
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MultiInstanceTests {
    @AfterTest
    fun tearDown() {
        Countly.haltAllInstances()
        Countly.listInstances().filter { it != Countly.DEFAULT_NAME }.forEach { Countly.removeInstance(it) }
    }

    /** A config for [appKey] and [deviceId] with manual sessions, keeping its data in [storage] and sending to [server]. */
    private fun TestScope.config(
        appKey: String,
        deviceId: String?,
        storage: KeyValueStorage = InMemoryKeyValueStorage(),
        server: TestServer = TestServer(StandardTestDispatcher(testScheduler)),
    ): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler, server, deviceId).setAppKey(appKey).enableManualSessionControl()
        config.storageOverride = storage
        return config
    }

    /** The requests stored in [storage], as their parameters. */
    private fun storedRequests(storage: KeyValueStorage): List<Map<String, String>> =
        CountlyStore(storage, ModuleLog()).getRequests().map(TestUtils::requestParams)

    private fun countRequestsWithKey(requests: List<Map<String, String>>, key: String): Int = requests.count { key in it }

    private fun assertAllRequestsCarryAppKey(requests: List<Map<String, String>>, appKey: String) {
        for (request in requests) {
            assertEquals(appKey, request["app_key"], "a request leaked from or into another instance")
        }
    }

    /**
     * The shared instance and a named one, with different app keys and device IDs, keep separate request queues and
     * device IDs; the shared one keeps its data under the empty namespace, the named one under its own.
     */
    @Test
    fun namedAndDefaultInstances_isolateRequestQueuesAndDeviceId() = runCountlyTest {
        val def = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A))
        val named = Countly.instance("instB").init(config(APP_KEY_B, DEVICE_B))

        def.sessions().beginSession()
        named.sessions().beginSession()

        val rqDefault = TestUtils.getCurrentRQ(def)
        val rqNamed = TestUtils.getCurrentRQ(named)
        val beginDefault = rqDefault.first { "begin_session" in it }
        val beginNamed = rqNamed.first { "begin_session" in it }
        assertEquals(APP_KEY_A, beginDefault["app_key"])
        assertEquals(DEVICE_A, beginDefault["device_id"])
        assertEquals(APP_KEY_B, beginNamed["app_key"])
        assertEquals(DEVICE_B, beginNamed["device_id"])
        assertAllRequestsCarryAppKey(rqDefault, APP_KEY_A)
        assertAllRequestsCarryAppKey(rqNamed, APP_KEY_B)

        assertEquals(DEVICE_A, def.countlyStore!!.getDeviceID())
        assertEquals(DEVICE_B, named.countlyStore!!.getDeviceID())

        assertEquals("", def.storageNamespace)
        assertNotEquals("", named.storageNamespace)
        assertTrue(named.storageNamespace.startsWith("instB"))
    }

    /** A named instance's connection processor reads its own store, and removing from it leaves the shared instance's queue. */
    @Test
    fun namedInstanceConnectionProcessor_readsAndRemovesFromItsOwnStore() = runCountlyTest {
        val def = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A))
        def.sessions().beginSession()
        val named = Countly.instance("instB").init(config(APP_KEY_B, DEVICE_B))
        named.sessions().beginSession()

        val namedProcessor = named.connectionQueue!!.createConnectionProcessor()
        val defaultProcessor = def.connectionQueue!!.createConnectionProcessor()

        assertSame<StorageProvider?>(named.countlyStore, namedProcessor.storageProvider, "a named instance's processor must read its own store")
        assertSame<StorageProvider?>(def.countlyStore, defaultProcessor.storageProvider)
        assertNotSame(namedProcessor.storageProvider, defaultProcessor.storageProvider)

        val namedRequests = namedProcessor.storageProvider.getRequests()
        val defaultRequests = defaultProcessor.storageProvider.getRequests()
        assertEquals(1, namedRequests.size)
        assertEquals(1, defaultRequests.size)
        assertTrue(namedRequests[0].contains("app_key=$APP_KEY_B"), "the named processor must see only its own app key's request")
        assertTrue(defaultRequests[0].contains("app_key=$APP_KEY_A"))

        namedProcessor.storageProvider.removeRequest(namedRequests[0])
        assertEquals(0, TestUtils.getCurrentRQ(named).size)
        assertEquals(1, TestUtils.getCurrentRQ(def).size, "draining a named instance must never delete the shared instance's requests")
    }

    /** A name gives the same object each time, every name of the shared instance gives it, and an instance outlives halt. */
    @Test
    fun instanceRegistry_returnsStableObjectsAndDefaultAliases() = runCountlyTest {
        val a = Countly.instance("instB")
        assertSame(a, Countly.instance("instB"), "same name must return the same object")

        val def = Countly.sharedInstance()
        assertSame(def, Countly.instance(null), "null name is the shared instance")
        assertSame(def, Countly.instance(""), "empty name is the shared instance")
        assertSame(def, Countly.instance(Countly.DEFAULT_NAME), "DEFAULT_NAME is the shared instance")
        assertNotSame(def, a, "a named instance is not the shared one")

        a.init(config(APP_KEY_B, DEVICE_B))
        a.halt()
        assertSame(a, Countly.instance("instB"), "instance identity survives halt()")
    }

    /**
     * removeInstance stops a named instance and takes it out of the registry, keeping what it stored and ending the
     * session it left open; the name then gives a new object, which resumes from that data. The shared instance can
     * not be removed.
     */
    @Test
    fun removeInstance_deregistersAndHalts_defaultCannotBeRemoved() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        val named = Countly.instance("instRemove").init(config(APP_KEY_B, DEVICE_B, storage))
        named.sessions().beginSession()
        assertTrue(named.isInitialized())
        assertSame(named, Countly.getInstance("instRemove"), "registered before removal")
        assertTrue(Countly.listInstances().contains("instRemove"), "listed before removal")
        assertEquals(1, TestUtils.getCurrentRQ(named).size)

        Countly.removeInstance("instRemove")

        assertNull(Countly.getInstance("instRemove"), "getInstance must be null after removal")
        assertFalse(Countly.listInstances().contains("instRemove"), "must not be listed after removal")
        assertFalse(named.isInitialized(), "removed instance must be stopped")

        val rqAfterRemoval = storedRequests(storage)
        assertEquals(1, countRequestsWithKey(rqAfterRemoval, "begin_session"), "removeInstance must not discard unsent requests")
        assertEquals(1, countRequestsWithKey(rqAfterRemoval, "end_session"), "removeInstance must end the session it leaves behind")
        assertEquals(DEVICE_B, CountlyStore(storage, ModuleLog()).getDeviceID(), "removeInstance must not discard the stored device id")

        val recreated = Countly.instance("instRemove")
        assertNotSame(named, recreated, "instance(name) after removal must create a new object")
        assertFalse(recreated.isInitialized(), "recreated instance is uninitialized until init()")

        recreated.init(config(APP_KEY_B, DEVICE_B, storage))
        assertEquals(1, countRequestsWithKey(TestUtils.getCurrentRQ(recreated), "begin_session"), "re-initialising a removed name must resume from its kept queue")

        recreated.halt()
        assertEquals(0, storedRequests(storage).size, "halt() must still clear the instance's storage")

        val def = Countly.sharedInstance()
        Countly.removeInstance(null)
        Countly.removeInstance(Countly.DEFAULT_NAME)
        assertSame(def, Countly.sharedInstance(), "the shared instance survives removeInstance")
    }

    /**
     * A handle kept across removeInstance shares its storage with the object instance(name) hands out next, so its halt()
     * and stop() are refused. A deviceId() handle kept across stop() and init() belongs to a torn down module and must not
     * write a device ID the running instance never announces.
     */
    @Test
    fun detachedHandles_areRefusedAndLeaveTheLiveInstanceUntouched() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        val detached = Countly.instance("instRemove").init(config(APP_KEY_B, DEVICE_B, storage))
        Countly.removeInstance("instRemove")

        val live = Countly.instance("instRemove").init(config(APP_KEY_B, DEVICE_B, storage))
        live.sessions().beginSession()
        assertEquals(1, countRequestsWithKey(TestUtils.getCurrentRQ(live), "begin_session"))

        detached.halt()
        assertTrue(live.isInitialized(), "a detached handle's halt() must not stop the live instance")
        assertEquals(1, countRequestsWithKey(TestUtils.getCurrentRQ(live), "begin_session"), "a detached handle's halt() must not erase the live instance's queue")
        assertEquals(DEVICE_B, live.countlyStore!!.getDeviceID())

        detached.stop()
        assertTrue(live.isInitialized(), "a detached handle's stop() must not stop the live instance")

        val staleDeviceId = live.deviceId()
        live.stop()
        staleDeviceId.changeWithoutMerge("deviceFromStoppedHandle")
        assertEquals(DEVICE_B, CountlyStore(storage, ModuleLog()).getDeviceID(), "a handle of a stopped instance must not write a device ID")

        live.init(config(APP_KEY_B, DEVICE_B, storage))
        staleDeviceId.changeWithoutMerge("deviceFromStaleHandle")
        staleDeviceId.changeWithMerge("deviceFromStaleHandle")
        staleDeviceId.setID("deviceFromStaleHandle")
        staleDeviceId.enableTemporaryIdMode()

        assertEquals(DEVICE_B, live.deviceId().getID(), "a stale handle must not change the device ID")
        assertEquals(DEVICE_B, live.countlyStore!!.getDeviceID())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, live.deviceId().getType())
        assertEquals(0, countRequestsWithKey(TestUtils.getCurrentRQ(live), "old_device_id"), "a stale handle must not queue a device ID change")
    }

    /** A module whose halt() throws does not stop the teardown half way: the instance starts again afterwards. */
    @Test
    fun moduleFailingToHalt_doesNotLeaveTheInstanceUnableToStart() = runCountlyTest {
        val instance = Countly.instance("instHaltFail")
        val config = config(APP_KEY_B, DEVICE_B)
        config.testModuleListener = object : ModuleBase(instance, config) {
            override fun halt() {
                throw IllegalStateException("module halt failure")
            }
        }
        instance.init(config)
        assertTrue(instance.isInitialized())

        instance.halt()
        assertFalse(instance.isInitialized())
        assertTrue(instance.modules.isEmpty(), "the teardown must run past the failing module")
        assertNull(instance.moduleSessions)

        instance.init(config(APP_KEY_B, DEVICE_B))
        assertTrue(instance.isInitialized(), "the instance must start again after a module failed to halt")
        instance.sessions().beginSession()
        assertEquals(1, countRequestsWithKey(TestUtils.getCurrentRQ(instance), "begin_session"))
    }

    /** Console logging is switched per instance: turning it on or off for one leaves another as it was. */
    @Test
    fun perInstanceLogging_isIndependent() {
        val loud = Countly.instance("instLoud")
        val quiet = Countly.instance("instLog")
        val loudLog = LogRecorder()
        loud.L.SetListener(loudLog)

        loud.setLoggingEnabled(true)
        assertTrue(loudLog.has(ModuleLog.LogLevel.Debug, "Enabling logging"))
        assertTrue(loud.isLoggingEnabled())
        assertFalse(quiet.isLoggingEnabled())
        assertFalse(quiet.L.logEnabled())

        quiet.setLoggingEnabled(false)
        assertTrue(loud.isLoggingEnabled(), "switching one instance's logging must leave the other's as it was")

        loud.setLoggingEnabled(false)
        loud.L.SetListener(null)
    }

    /** A timed event started on one instance lives only there: the other can not end it. */
    @Test
    fun timedEvents_areIsolatedPerInstance() = runCountlyTest {
        val one = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A))
        val two = Countly.instance("instTimed").init(config(APP_KEY_B, DEVICE_B))

        assertTrue(one.events().startEvent("timer_one"))

        assertEquals(1, one.moduleEvents!!.timedEvents.size)
        assertTrue(one.moduleEvents!!.timedEvents.containsKey("timer_one"))
        assertEquals(0, two.moduleEvents!!.timedEvents.size)

        assertFalse(two.events().endEvent("timer_one"))
        assertEquals(1, one.moduleEvents!!.timedEvents.size)
    }

    /**
     * instance(name) creates a handle without initialising it and getInstance never creates one; listInstances names
     * every registered instance, the shared one included once it was asked for; haltAllInstances halts them all and
     * keeps them registered.
     */
    @Test
    fun registryApi_accessIsLazyAndUninitialized_listAndHaltAll() = runCountlyTest {
        assertNull(Countly.getInstance("instCreateA"))

        val handle = Countly.instance("instCreateA")
        assertFalse(handle.isInitialized(), "instance(name) must not auto-initialize")
        assertSame(handle, Countly.getInstance("instCreateA"), "instance(name) is just an accessor - same object each call")

        handle.init(config(APP_KEY_B, DEVICE_B))
        assertTrue(handle.isInitialized())
        assertEquals(CountlyStore.sanitizeNamespace("instCreateA"), handle.storageNamespace)

        val byAppKey = Countly.instance("instCreateB").init(config("instCreateB", DEVICE_A))
        assertEquals(CountlyStore.sanitizeNamespace("instCreateB"), byAppKey.storageNamespace)

        Countly.sharedInstance()
        val names = Countly.listInstances()
        assertTrue(names.contains("instCreateA"))
        assertTrue(names.contains("instCreateB"))
        assertTrue(names.contains(Countly.DEFAULT_NAME), "the shared instance is registered and must be listed too")

        Countly.haltAllInstances()
        assertFalse(handle.isInitialized())
        assertFalse(byAppKey.isInitialized())
        assertSame(handle, Countly.instance("instCreateA"))
    }

    /** Each instance's queue holds its own pins: a pinned instance does not pass them to an unpinned one. */
    @Test
    fun sslPinning_isIsolatedPerInstance() = runCountlyTest {
        val pins = arrayOf(TestCertificates.SERVER)
        val pinned = Countly.instance("instB").init(config(APP_KEY_B, DEVICE_B).setServerURL("https://pinned.count.ly").enablePublicKeyPinning(pins))
        val plain = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A))

        assertContentEquals(pins, pinned.connectionQueue!!.publicKeyPinCertificates)
        assertNull(plain.connectionQueue!!.publicKeyPinCertificates, "the unpinned instance must not inherit another instance's pins")
    }

    /** Without a device ID in their configs, two instances each generate their own. */
    @Test
    fun generatedOpenUdidDeviceId_isIsolatedPerInstance() = runCountlyTest {
        val def = Countly.sharedInstance().init(config(APP_KEY_A, null))
        val named = Countly.instance("instB").init(config(APP_KEY_B, null))

        val defId = def.countlyStore!!.getDeviceID()
        val namedId = named.countlyStore!!.getDeviceID()
        assertNotNull(defId)
        assertNotNull(namedId)
        assertNotEquals(defId, namedId, "each instance must generate its own device id, not share one")
        assertEquals(DeviceIdType.OPEN_UDID, def.deviceId().getType())
        assertEquals(DeviceIdType.OPEN_UDID, named.deviceId().getType())
    }

    /** Parsing a widget list logs to the logger it is given, never to the shared instance's. */
    @Test
    fun feedbackWidgetParsing_reportsToTheOwningInstancesLogger() {
        val namedLog = LogRecorder()
        val namedLogger = ModuleLog()
        namedLogger.SetListener(namedLog)
        val defaultLog = LogRecorder()
        Countly.sharedInstance().L.SetListener(defaultLog)
        try {
            val response = JSONObject().put("result", JSONArray().put(JSONObject().put("_id", "").put("type", "nps")))
            ModuleFeedback.parseFeedbackList(response, namedLogger)

            val allLevels = ModuleLog.LogLevel.entries
            assertTrue(allLevels.flatMap { namedLog.messages(it) }.any { "parseFeedbackList" in it }, "widget parsing diagnostics must reach the logger they were given")
            assertTrue(allLevels.flatMap { defaultLog.messages(it) }.none { "parseFeedbackList" in it }, "another instance's widget parsing must never reach the shared instance's log listener")
        } finally {
            Countly.sharedInstance().L.SetListener(null)
        }
    }

    /** Headers added at runtime to one instance reach neither another instance configured from the same map nor that map. */
    @Test
    fun customNetworkRequestHeaders_areNotSharedBetweenInstances() = runCountlyTest {
        val developerMap = mutableMapOf("X-Env" to "prod")
        val def = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A).addCustomNetworkRequestHeaders(developerMap))
        val named = Countly.instance("instCfgA").init(config(APP_KEY_B, DEVICE_B).addCustomNetworkRequestHeaders(developerMap))

        assertEquals("prod", def.requestHeaderCustomValues!!["X-Env"])
        assertEquals("prod", named.requestHeaderCustomValues!!["X-Env"])

        def.requestQueue().addCustomNetworkRequestHeaders(mapOf("Authorization" to "Bearer tenant-a-token"))

        assertEquals("Bearer tenant-a-token", def.requestHeaderCustomValues!!["Authorization"])
        assertFalse(named.requestHeaderCustomValues!!.containsKey("Authorization"), "one instance's credentials must never reach another instance's requests")
        assertFalse(developerMap.containsKey("Authorization"), "the SDK must not change the map the developer gave the config")
    }

    /** halt erases a generated device ID with the rest, so the next init is a new user. */
    @Test
    fun halt_clearsGeneratedOpenUdid_nextInitIsANewUser() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        val def = Countly.sharedInstance().init(config(APP_KEY_A, null, storage))
        val firstId = def.countlyStore!!.getDeviceID()
        assertNotNull(firstId)

        def.halt()
        assertNull(CountlyStore(storage, ModuleLog()).getDeviceID(), "halt must erase the generated device ID")

        def.init(config(APP_KEY_A, null, storage))
        val secondId = def.countlyStore!!.getDeviceID()
        assertNotNull(secondId)
        assertNotEquals(firstId, secondId, "after halt the next init must start as a new user, not bring back the old id")
    }

    /** An instance initialised again from the config it was halted with sends through a new queue, not the one halt discarded. */
    @Test
    fun reusedConfigObject_isRebuiltWhenTheSameInstanceIsReinitialised() = runCountlyTest {
        val shared = config(APP_KEY_B, DEVICE_B)
        val named = Countly.instance("instB").init(shared)
        val firstQueue = shared.requestQueueProvider
        assertNotNull(firstQueue)

        named.halt()
        named.init(shared)

        assertNotSame(firstQueue, shared.requestQueueProvider, "a re-initialised instance must not keep the queue halt() discarded")
        named.sessions().beginSession()
        val rq = TestUtils.getCurrentRQ(named)
        assertEquals(1, countRequestsWithKey(rq, "begin_session"), "the re-initialised instance must record through its live queue")
        assertAllRequestsCarryAppKey(rq, APP_KEY_B)
    }

    /**
     * Two stores over one namespace, the one of an instance removeInstance stopped and the one of the instance the name
     * gives next, written at once from two threads, lose and duplicate no request: stores over one namespace share one
     * lock. The next instance's queue sends what they write meanwhile, so each request is either still queued or was
     * sent, once.
     */
    @Test
    fun concurrentStoresOverOneNamespace_loseNoRequests() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val first = Countly.instance("instB").init(config(APP_KEY_B, DEVICE_B, storage, server)).countlyStore!!
        Countly.removeInstance("instB")
        val second = Countly.instance("instB").init(config(APP_KEY_B, DEVICE_B, storage, server)).countlyStore!!
        assertNotSame(first, second)
        val perWriter = 40

        withContext(Dispatchers.Default) {
            launch {
                for (i in 0 until perWriter) {
                    first.addRequest("a_$i", false)
                }
            }
            launch {
                for (i in 0 until perWriter) {
                    second.addRequest("b_$i", false)
                }
            }
        }

        //finishes a send under way, so no request counts as both sent and still queued
        testScheduler.runCurrent()

        val written = (0 until perWriter).flatMap { listOf("a_$it", "b_$it") }
        val queued = CountlyStore(storage, ModuleLog()).getRequests().toList()
        val sent = server.received.flatMap { it.params.keys }.filter { it in written }
        for (request in written) {
            assertEquals(1, queued.count { it == request } + sent.count { it == request }, "request $request must be queued or sent exactly once")
        }
    }

    private companion object {
        const val APP_KEY_A = "appKeyA"
        const val APP_KEY_B = "appKeyB"
        const val DEVICE_A = "deviceA"
        const val DEVICE_B = "deviceB"
    }
}
