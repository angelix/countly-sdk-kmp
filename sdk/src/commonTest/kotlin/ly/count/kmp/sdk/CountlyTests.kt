// Tests for the SDK instance: construction, init and its validation, a second init, halt, the registry of
// named instances, the accessors, the logging switch, the screens it counts as they start and stop, when it moves the
// recorded events into the request queue, and what its timer sends. Ported from the Countly Android SDK's CountlyTests
// and its multi-instance behavior; the starts and stops come through the lifecycle dispatcher, as the platform reports
// them, and the requests they queue are checked where upstream checks the calls made to a mocked queue.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountlyTests {
    /** The time of the tests that read session durations: its monotonic time starts at an hour, as on a device in use. */
    private val clock = TestClock(1_700_000_000_000L)

    /** The instances a test joined to the lifecycle dispatcher, halted after it so that they leave the dispatcher. */
    private val joined = mutableListOf<Countly>()

    @AfterTest
    fun tearDown() {
        joined.forEach { it.halt() }
        Countly.haltAllInstances()
        Countly.listInstances().filter { it != Countly.DEFAULT_NAME }.forEach { Countly.removeInstance(it) }
        restoreSystemTime()
    }

    private fun TestScope.initCountly(config: CountlyConfig = TestUtils.createBaseConfig(testScheduler)): Countly = Countly().init(config)

    /** An instance from [config] joined to the lifecycle dispatcher, as one whose platform reports the lifecycle. */
    private fun TestScope.joinedCountly(config: CountlyConfig = TestUtils.createBaseConfig(testScheduler)): Countly {
        val countly = initCountly(config)
        //where the platform reports the lifecycle by itself, init joined the instance already; joining again changes nothing
        CountlyLifecycleDispatcher.register(countly)
        joined += countly
        return countly
    }

    /**
     * Starts and stops screens through the lifecycle dispatcher, as the platform reports them. The dispatcher's screen
     * count is process-wide, so [close] stops the screens left started.
     */
    private class Screens : AutoCloseable {
        private var started = 0

        fun start() {
            started++
            CountlyLifecycleDispatcher.screenStarted(null)
        }

        fun stop() {
            started--
            CountlyLifecycleDispatcher.screenStopped(null)
        }

        override fun close() {
            repeat(started) { stop() }
        }
    }

    /**
     * Puts [count] events straight into [countly]'s event queue, as recording them would without moving them on, in the
     * order of their keys' numbers.
     */
    private fun queueEvents(countly: Countly, count: Int) {
        repeat(count) { index ->
            countly.countlyStore!!.addEvent(Event().apply { key = "queued_$index"; this.count = 1; timestamp = UtilsTime.currentTimestampMs() })
        }
    }

    /** The keys of the events in [request], in order. */
    private fun eventKeys(request: Map<String, String>): List<String> {
        val events = ly.count.kmp.sdk.internal.json.JSONArray(request.getValue("events"))
        return (0 until events.length()).map { events.getJSONObject(it).getString("key") }
    }

    @Test
    fun testConstructor() {
        val countly = Countly()

        assertNull(countly.connectionQueue)
        assertNull(countly.timerJob)
        assertNull(countly.countlyStore)
        assertTrue(countly.modules.isEmpty())
        assertFalse(countly.isLoggingEnabled())
        assertFalse(countly.isInitialized())
        assertEquals(SDK_NAME, countly.COUNTLY_SDK_NAME)
        assertEquals(SDK_VERSION, countly.COUNTLY_SDK_VERSION_STRING)
    }

    @Test
    fun testSharedInstance() {
        val sharedCountly = Countly.sharedInstance()
        assertSame(sharedCountly, Countly.sharedInstance())
        assertSame(sharedCountly, Countly.instance(""))
        assertSame(sharedCountly, Countly.getInstance(Countly.DEFAULT_NAME))
    }

    @Test
    fun testInitWithNoDeviceID() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler, deviceId = null))

        assertTrue(countly.isInitialized())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
        countly.halt()
    }

    @Test
    fun testInit_nullContext() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.platformContext = null

        val e = assertFailsWith<IllegalArgumentException> { Countly().init(config) }
        assertEquals("valid context is required in Countly init, but was provided 'null'", e.message)
    }

    @Test
    fun testInit_nullServerURL() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.serverURL = null

        val e = assertFailsWith<IllegalArgumentException> { Countly().init(config) }
        assertEquals("valid serverURL is required", e.message)
    }

    @Test
    fun testInit_emptyServerURL() = runCountlyTest {
        val e = assertFailsWith<IllegalArgumentException> { Countly().init(TestUtils.createBaseConfig(testScheduler).setServerURL("")) }
        assertEquals("valid serverURL is required", e.message)
    }

    @Test
    fun testInit_invalidServerURL() = runCountlyTest {
        assertFailsWith<IllegalArgumentException> { Countly().init(TestUtils.createBaseConfig(testScheduler).setServerURL("not-a-valid-server-url")) }
    }

    /** Pinned certificates that can not be read, or none at all, stop init before anything is set up. */
    @Test
    fun testInit_unreadablePinnedCertificates() = runCountlyTest {
        val unreadable = listOf<CountlyConfig.() -> Unit>(
            { enablePublicKeyPinning(arrayOf("not-a-real-certificate")) },
            { enableCertificatePinning(arrayOf(TestCertificates.SERVER_PUBLIC_KEY)) },
            { enableCertificatePinning(emptyArray()) },
        )
        for (pinning in unreadable) {
            val config = TestUtils.createBaseConfig(testScheduler).setServerURL("https://test.count.ly")
            config.pinning()
            val countly = Countly()

            val e = assertFailsWith<IllegalStateException> { countly.init(config) }
            assertIs<IllegalArgumentException>(e.cause)
            assertFalse(countly.isInitialized())
            assertNull(countly.connectionQueue)
        }
    }

    /** The pinned certificates reach the instance's request queue, which checks its server URL against them. */
    @Test
    fun testInit_pinning() = runCountlyTest {
        val log = LogRecorder()
        val pinned = Countly().init(
            TestUtils.createBaseConfig(testScheduler).setServerURL("https://test.count.ly").setLogListener(log)
                .enablePublicKeyPinning(arrayOf(TestCertificates.SERVER))
                .enableCertificatePinning(arrayOf(TestCertificates.SERVER_REISSUED)),
        )

        assertTrue(arrayOf(TestCertificates.SERVER).contentEquals(pinned.connectionQueue!!.publicKeyPinCertificates))
        assertTrue(arrayOf(TestCertificates.SERVER_REISSUED).contentEquals(pinned.connectionQueue!!.certificatePinCertificates))
        assertTrue(log.has(ModuleLog.LogLevel.Info, "[Init] Enabling public key pinning"))
        assertTrue(log.has(ModuleLog.LogLevel.Info, "[Init] Enabling certificate pinning"))
        pinned.halt()

        val plain = Countly().init(TestUtils.createBaseConfig(testScheduler))
        assertNull(plain.connectionQueue!!.publicKeyPinCertificates)
        assertNull(plain.connectionQueue!!.certificatePinCertificates)
        plain.halt()
    }

    @Test
    fun testInit_nullAppKey() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.appKey = null

        val e = assertFailsWith<IllegalArgumentException> { Countly().init(config) }
        assertEquals("valid appKey is required, but was provided either 'null' or empty String", e.message)
    }

    @Test
    fun testInit_emptyAppKey() = runCountlyTest {
        assertFailsWith<IllegalArgumentException> { Countly().init(TestUtils.createBaseConfig(testScheduler).setAppKey("")) }
    }

    /** An empty device ID is ignored with a warning and a w601, and the SDK generates one. */
    @Test
    fun testInit_emptyDeviceID_sdkGenerated() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler, deviceId = "").setLogListener(log))

        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Countly] init, Provided device ID is an empty string. It will be ignored. And a new one will be generated by the SDK."))
        assertEquals(1, TestUtils.logCode(countly, "w601"))
        countly.halt()
    }

    /** A trailing '/' of the server URL is removed. */
    @Test
    fun testInit_trailingSlashRemoved() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setServerURL(TestUtils.commonURL + "/"))

        assertEquals(TestUtils.commonURL, countly.connectionQueue!!.baseInfoProvider.getServerURL())
        countly.halt()
    }

    /** A second init keeps the running queue and store, and only warns. */
    @Test
    fun testInit_twiceWithSameParams() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setLogListener(log))
        val expectedConnectionQueue = assertNotNull(countly.connectionQueue)
        val expectedCountlyStore = expectedConnectionQueue.storageProvider

        countly.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        assertTrue(countly.isInitialized())
        assertSame(expectedConnectionQueue, countly.connectionQueue)
        assertSame(expectedCountlyStore, countly.connectionQueue!!.storageProvider)
        assertSame<StorageProvider?>(countly.countlyStore, countly.connectionQueue!!.storageProvider)
        assertEquals(TestUtils.commonURL, countly.connectionQueue!!.baseInfoProvider.getServerURL())
        assertEquals(TestUtils.commonAppKey, countly.connectionQueue!!.baseInfoProvider.getAppKey())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Init] init was called again after the SDK was started, only the application context is updated"))
        assertEquals(1, TestUtils.logCode(countly, "w110"))
        countly.halt()
    }

    @Test
    fun testInit_twiceWithDifferentServerURL() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setServerURL("http://test1.count.ly"))
        countly.init(TestUtils.createBaseConfig(testScheduler).setServerURL("http://test2.count.ly"))
        assertEquals("http://test1.count.ly", countly.connectionQueue!!.baseInfoProvider.getServerURL())
        countly.halt()
    }

    @Test
    fun testInit_twiceWithDifferentAppKey() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setAppKey("appkey1"))
        countly.init(TestUtils.createBaseConfig(testScheduler).setAppKey("appkey2"))
        assertEquals("appkey1", countly.connectionQueue!!.baseInfoProvider.getAppKey())
        countly.halt()
    }

    @Test
    fun testInit_twiceWithDifferentDeviceID() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler, deviceId = "1234"))
        countly.init(TestUtils.createBaseConfig(testScheduler, deviceId = "4321"))
        assertEquals("1234", countly.deviceId().getID())
        countly.halt()
    }

    @Test
    fun testInit_normal() = runCountlyTest {
        val countly = initCountly()
        val queue = assertNotNull(countly.connectionQueue)

        assertEquals(TestUtils.commonURL, queue.baseInfoProvider.getServerURL())
        assertEquals(TestUtils.commonAppKey, queue.baseInfoProvider.getAppKey())
        assertSame<StorageProvider?>(countly.countlyStore, queue.storageProvider)
        assertTrue(countly.isInitialized())
        assertNotNull(countly.timerJob)
        countly.halt()
    }

    /** The first init on an empty store records the layout of the stored data. */
    @Test
    fun testInit_writesTheDataSchemaVersionOnEmptyStorage() = runCountlyTest {
        val countly = initCountly()
        assertEquals(DATA_SCHEMA_VERSIONS, countly.countlyStore!!.getDataSchemaVersion())
        countly.halt()
    }

    /** Limits below 1 are raised to 1 with a warning and a w121 each, unset limits take the SDK defaults. */
    @Test
    fun testInit_limitsAreResolved() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxKeyLength(0)
        config.sdkInternalLimits.setMaxValueSize(-5)
        val log = LogRecorder()
        val countly = initCountly(config.setLogListener(log))

        val limits = countly.sdkInternalLimits
        assertEquals(1, limits.maxKeyLength)
        assertEquals(1, limits.maxValueSize)
        assertEquals(100, limits.maxSegmentationValues)
        assertEquals(100, limits.maxBreadcrumbCount)
        assertEquals(30, limits.maxStackTraceLinesPerThread)
        assertEquals(maxStackTraceLineLengthDefault, limits.maxStackTraceLineLength)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Init] provided 'maxKeyLength' is less than '1'. Setting it to '1'."))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Init] provided 'maxValueSize' is less than '1'. Setting it to '1'."))
        assertEquals(2, TestUtils.logCode(countly, "w121"))
        countly.halt()
    }

    @Test
    fun testHalt_notInitialized() {
        val countly = Countly()
        countly.halt()

        assertNull(countly.connectionQueue)
        assertNull(countly.timerJob)
        assertFalse(countly.isInitialized())
        assertTrue(countly.modules.isEmpty())
    }

    /** halt erases what the instance stored, stops its timer and drops its modules. */
    @Test
    fun testHalt_clearsStateAndStoredData() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        val countly = initCountly(config)
        val store = countly.countlyStore!!
        val timerJob = countly.timerJob!!
        countly.requestQueue().addDirectRequest(mapOf("a" to "b"))
        assertEquals(1, store.getRequests().size)

        countly.halt()

        assertFalse(countly.isInitialized())
        assertTrue(store.getRequests().isEmpty())
        assertNull(store.getDeviceID())
        assertFalse(timerJob.isActive)
        assertTrue(countly.modules.isEmpty())
        assertNull(countly.connectionQueue)
    }

    /** stop keeps what the instance stored, and the global timer of a later init sends it. */
    @Test
    fun testStop_keepsStoredData() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val config = TestUtils.createBaseConfig(testScheduler, server)
        server.respond("/i", status = 500)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("kept" to "yes"))
        runCurrent()

        countly.stop()

        assertFalse(countly.isInitialized())
        assertEquals(1, config.storageOverride!!.let { CountlyStore(it, ModuleLog()).getRequests().size })
        countly.init(config)
        runCurrent()
        assertEquals(listOf("yes"), server.received.mapNotNull { it.params["kept"] })
        advanceTimeBy(countly.timerPeriodMs)
        runCurrent()
        assertEquals(listOf("yes", "yes"), server.received.mapNotNull { it.params["kept"] })
        countly.halt()
    }

    /** halt after stop erases what the instance stored, the device ID included, as a halt alone does. */
    @Test
    fun testHaltAfterStop_erasesStoredData() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val config = TestUtils.createBaseConfig(testScheduler, server)
        server.respond("/i", status = 500)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("kept" to "yes"))
        runCurrent()
        countly.stop()

        countly.halt()

        val store = CountlyStore(config.storageOverride!!, ModuleLog())
        assertEquals(0, store.getRequests().size)
        assertNull(store.getDeviceID())
    }

    /** A request on its way at a halt that fails afterwards leaves no health check counters in the erased storage. */
    @Test
    fun testHalt_requestFailingAfterwardsLeavesNoHealthCounters() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.route = { request ->
            if (request.params["n"] == "on_its_way") {
                gate.await()
                respond("", HttpStatusCode.InternalServerError)
            } else {
                null
            }
        }
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.halt()
        gate.complete(Unit)
        runCurrent()

        assertEquals("", CountlyStore(config.storageOverride!!, ModuleLog()).getHealthCheckCounterState())
    }

    /**
     * In explicit storage mode, a request on its way at a halt that fails afterwards leaves no health check counters
     * in the cache the next init over the same storage reads.
     */
    @Test
    fun testHalt_explicitStorageModeRequestFailingAfterwardsLeavesNoHealthCounters() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.route = { request ->
            if (request.params["n"] == "on_its_way") {
                gate.await()
                respond("", HttpStatusCode.InternalServerError)
            } else {
                null
            }
        }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.halt()
        gate.complete(Unit)
        runCurrent()
        countly.init(config)

        assertFalse(countly.countlyStore!!.getHealthCheckCounterState().contains("RStatC"), countly.countlyStore!!.getHealthCheckCounterState())
        countly.halt()
    }

    /**
     * In explicit storage mode, a request on its way at a stop is sent once: the next init over the same storage does
     * not send it again after the stopped instance's processor sent it.
     */
    @Test
    fun testStop_explicitStorageModeSendsTheRequestOnItsWayOnce() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.stop()
        countly.init(config)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        advanceTimeBy(countly.timerPeriodMs)
        runCurrent()

        assertEquals(1, server.received.count { it.params["n"] == "on_its_way" })
        countly.halt()
    }

    /**
     * A request on its way at a stop is sent once when the init that follows over the same storage is in explicit
     * storage mode and the stopped one was not.
     */
    @Test
    fun testStop_requestOnItsWayIsSentOnceWhenTheNextInitEntersExplicitStorageMode() = runCountlyTest {
        assertRequestOnItsWayAtAStopIsSentOnce(stoppedInExplicitStorageMode = false, nextInExplicitStorageMode = true)
    }

    /**
     * A request on its way at a stop is sent once when the stopped instance was in explicit storage mode and the init
     * that follows over the same storage is not.
     */
    @Test
    fun testStop_requestOnItsWayIsSentOnceWhenTheNextInitLeavesExplicitStorageMode() = runCountlyTest {
        assertRequestOnItsWayAtAStopIsSentOnce(stoppedInExplicitStorageMode = true, nextInExplicitStorageMode = false)
    }

    /**
     * Stops an instance while its request is on its way, inits over the same storage, reads the queue there before
     * the request is answered, and checks that the server received the request once.
     */
    private fun TestScope.assertRequestOnItsWayAtAStopIsSentOnce(stoppedInExplicitStorageMode: Boolean, nextInExplicitStorageMode: Boolean) {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val stopped = TestUtils.createBaseConfig(testScheduler, server)
        val next = TestUtils.createBaseConfig(testScheduler, server)
        next.storageOverride = stopped.storageOverride
        if (stoppedInExplicitStorageMode) stopped.enableExplicitStorageMode()
        if (nextInExplicitStorageMode) next.enableExplicitStorageMode()
        val countly = initCountly(stopped)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.stop()
        countly.init(next)
        assertEquals(1, TestUtils.getCurrentRQ(countly, "n=on_its_way").size)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        advanceTimeBy(countly.timerPeriodMs)
        runCurrent()

        assertEquals(1, server.received.count { it.params["n"] == "on_its_way" })
        countly.halt()
    }

    /**
     * An init in explicit storage mode after a run over the same storage that was not in it holds what storage does:
     * the request that run queued, and not the one it sent.
     */
    @Test
    fun testInit_explicitStorageModeAfterARunOutOfItHoldsWhatStorageDoes() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val explicit = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val direct = TestUtils.createBaseConfig(testScheduler, server)
        direct.storageOverride = explicit.storageOverride
        val countly = initCountly(explicit)
        countly.requestQueue().addDirectRequest(mapOf("n" to "sent_by_the_run_between"))
        countly.stop()
        countly.init(direct)
        advanceTimeBy(countly.timerPeriodMs)
        runCurrent()
        assertEquals(1, server.received.count { it.params["n"] == "sent_by_the_run_between" })
        countly.requestQueue().addDirectRequest(mapOf("n" to "queued_by_the_run_between"))
        countly.stop()

        countly.init(explicit)

        assertEquals(0, TestUtils.getCurrentRQ(countly, "n=sent_by_the_run_between").size)
        assertEquals(1, TestUtils.getCurrentRQ(countly, "n=queued_by_the_run_between").size)
        countly.halt()
    }

    /**
     * In explicit storage mode, a request on its way at a stop is gone from storage once it was answered, though no
     * instance is there to be told to write the caches: the app's next launch does not send it again.
     */
    @Test
    fun testStop_explicitStorageMode_requestAnsweredAfterTheStopIsGoneFromStorage() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.stop()
        assertEquals(1, requestsANextLaunchFinds(config, "n=on_its_way"))
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, server.received.count { it.params["n"] == "on_its_way" })
        assertEquals(0, requestsANextLaunchFinds(config, "n=on_its_way"))
    }

    /**
     * The same when the storage's next instance was stopped as well before the answer: its stop wrote the caches while
     * the request was still on its way.
     */
    @Test
    fun testStop_explicitStorageMode_requestAnsweredAfterTheNextInstanceStoppedIsGoneFromStorage() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val next = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        next.storageOverride = config.storageOverride
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()
        countly.stop()
        countly.init(next)

        countly.stop()
        assertEquals(1, requestsANextLaunchFinds(config, "n=on_its_way"))
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, server.received.count { it.params["n"] == "on_its_way" })
        assertEquals(0, requestsANextLaunchFinds(config, "n=on_its_way"))
    }

    /**
     * While the storage's next instance runs in explicit storage mode, the answer to a request on its way at the stop
     * writes nothing: that instance's app says when its caches are written, and its next write takes the request out.
     */
    @Test
    fun testStop_explicitStorageMode_requestAnsweredWhileTheNextInstanceRunsIsWrittenWhenItsAppSays() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way" || it.params["n"] == "held_by_the_next") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        val next = TestUtils.createBaseConfig(testScheduler, server).enableExplicitStorageMode()
        next.storageOverride = config.storageOverride
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()
        countly.stop()
        countly.init(next)
        countly.requestQueue().addDirectRequest(mapOf("n" to "held_by_the_next"))

        gate.complete(Unit)
        runCurrent()
        assertEquals(1, requestsANextLaunchFinds(config, "n=on_its_way"))
        assertEquals(0, requestsANextLaunchFinds(config, "n=held_by_the_next"))
        countly.requestQueue().esWriteCachesToPersistence()

        assertEquals(0, requestsANextLaunchFinds(config, "n=on_its_way"))
        countly.halt()
    }

    /** How many requests holding [text] an instance of the app's next launch reads from the storage of [config]. */
    private fun requestsANextLaunchFinds(config: CountlyConfig, text: String): Int =
        CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().count { text in it }

    /** In explicit storage mode, stop writes the requests held in memory to storage, so a later init has them. */
    @Test
    fun testStop_explicitStorageModeWritesTheCaches() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode()
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("held" to "in_memory"))
        val storedBeforeStop = CountlyStore(config.storageOverride!!, ModuleLog()).getRequests()
        assertTrue(storedBeforeStop.none { it.contains("held=in_memory") })

        countly.stop()

        val stored = CountlyStore(config.storageOverride!!, ModuleLog()).getRequests()
        assertEquals(1, stored.count { it.contains("held=in_memory") })
    }

    /**
     * stop lets the request queue's running processor finish: the request on its way and the one queued behind it both
     * reach the server, and the queue is empty afterwards.
     */
    @Test
    fun testStop_runningProcessorFinishesTheQueue() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        countly.requestQueue().addDirectRequest(mapOf("n" to "queued_behind"))
        runCurrent()

        countly.stop()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("on_its_way", "queued_behind"), server.received.mapNotNull { it.params["n"] })
        assertEquals(0, CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().size)
    }

    /**
     * An init over another storage takes nothing over from the stopped instance's processor, which finishes the queue
     * of the storage it sends from.
     */
    @Test
    fun testStop_runningProcessorFinishesTheQueue_whenTheNextInitIsOverAnotherStorage() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val overAnotherStorage = TestUtils.createBaseConfig(testScheduler, server)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        countly.requestQueue().addDirectRequest(mapOf("n" to "queued_behind"))
        runCurrent()

        countly.stop()
        countly.init(overAnotherStorage)
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("on_its_way", "queued_behind"), server.received.mapNotNull { it.params["n"] })
        assertEquals(0, CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().size)
        countly.halt()
    }

    /** Nor does the instance over the other storage wait for that processor before it sends its own requests. */
    @Test
    fun testStop_theNextInitOverAnotherStorageSendsWhileTheStoppedInstancesProcessorDoes() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.params["n"] == "on_its_way") gate.await() }
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val overAnotherStorage = TestUtils.createBaseConfig(testScheduler, server)
        val countly = initCountly(config)
        countly.requestQueue().addDirectRequest(mapOf("n" to "on_its_way"))
        runCurrent()

        countly.stop()
        countly.init(overAnotherStorage)
        countly.requestQueue().addDirectRequest(mapOf("n" to "of_the_next_instance"))
        runCurrent()

        //the stopped instance's request reached the server and is not answered yet
        assertEquals(listOf("on_its_way", "of_the_next_instance"), server.received.mapNotNull { it.params["n"] })
        gate.complete(Unit)
        runCurrent()
        countly.halt()
    }

    /** Turning logging on logs "Enabling logging", which also goes to the console. */
    @Test
    fun testLoggingFlag() {
        val countly = Countly()
        val log = LogRecorder()
        countly.L.SetListener(log)
        assertFalse(countly.isLoggingEnabled())
        countly.setLoggingEnabled(true)
        assertTrue(countly.isLoggingEnabled())
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "Enabling logging"))
        countly.setLoggingEnabled(false)
        assertFalse(countly.isLoggingEnabled())
    }

    @Test
    fun featureNamesHaveTheUpstreamValues() {
        assertEquals("sessions", Countly.CountlyFeatureNames.sessions)
        assertEquals("events", Countly.CountlyFeatureNames.events)
        assertEquals("views", Countly.CountlyFeatureNames.views)
        assertEquals("scrolls", Countly.CountlyFeatureNames.scrolls)
        assertEquals("clicks", Countly.CountlyFeatureNames.clicks)
        assertEquals("location", Countly.CountlyFeatureNames.location)
        assertEquals("crashes", Countly.CountlyFeatureNames.crashes)
        assertEquals("attribution", Countly.CountlyFeatureNames.attribution)
        assertEquals("users", Countly.CountlyFeatureNames.users)
        assertEquals("push", Countly.CountlyFeatureNames.push)
        assertEquals("star-rating", Countly.CountlyFeatureNames.starRating)
        assertEquals("apm", Countly.CountlyFeatureNames.apm)
        assertEquals("feedback", Countly.CountlyFeatureNames.feedback)
        assertEquals("remote-config", Countly.CountlyFeatureNames.remoteConfig)
        assertEquals("content", Countly.CountlyFeatureNames.content)
        assertEquals("metrics", Countly.CountlyFeatureNames.metrics)
    }

    // NAMED INSTANCES

    /** A name gives the same instance each time, logs under its own tag and keeps its data under its own namespace. */
    @Test
    fun namedInstances_areRegisteredAndKeptApart() = runCountlyTest {
        val first = Countly.instance("first")
        assertSame(first, Countly.instance("first"))
        assertSame(first, Countly.getInstance("first"))
        assertNull(Countly.getInstance("never"))
        assertEquals("Countly-first", first.L.tag)
        assertEquals("Countly", Countly.sharedInstance().L.tag)
        assertTrue(Countly.listInstances().containsAll(listOf(Countly.DEFAULT_NAME, "first")))

        first.init(TestUtils.createBaseConfig(testScheduler))
        assertEquals(CountlyStore.sanitizeNamespace("first"), first.storageNamespace)
        assertEquals("", Countly.sharedInstance().storageNamespace)
        first.halt()
    }

    /** removeInstance stops the instance, keeps what it stored and forgets the name; a later instance(name) is a new object. */
    @Test
    fun removeInstance_stopsAndDeregisters() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        val named = Countly.instance("removed").init(config)
        named.requestQueue().addDirectRequest(mapOf("kept" to "yes"))

        Countly.removeInstance("removed")

        assertFalse(named.isInitialized())
        assertNull(Countly.getInstance("removed"))
        assertEquals(1, CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().size)
        assertNotSame(named, Countly.instance("removed"))
    }

    /** A handle whose name was removed refuses init and halt, as another object may own the name now. */
    @Test
    fun removedHandle_refusesInitAndHalt() = runCountlyTest {
        val log = LogRecorder()
        val stale = Countly.instance("stale")
        stale.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))
        Countly.removeInstance("stale")

        stale.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))
        stale.halt()

        assertFalse(stale.isInitialized())
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[Init] This handle for instance [stale] was removed from the registry and can not be initialised again; another object is registered under that name. Obtain a fresh handle with Countly.instance(name)."))
    }

    /** The default instance can not be removed, and removing an unknown name does nothing. */
    @Test
    fun removeInstance_defaultAndUnknownAreIgnored() {
        val shared = Countly.sharedInstance()
        Countly.removeInstance(Countly.DEFAULT_NAME)
        Countly.removeInstance("unknown")
        assertSame(shared, Countly.sharedInstance())
    }

    /** haltAllInstances halts every registered instance. */
    @Test
    fun haltAllInstances_haltsEveryRegisteredInstance() = runCountlyTest {
        val a = Countly.instance("a").init(TestUtils.createBaseConfig(testScheduler))
        val b = Countly.sharedInstance().init(TestUtils.createBaseConfig(testScheduler))

        Countly.haltAllInstances()

        assertFalse(a.isInitialized())
        assertFalse(b.isInitialized())
    }

    /** One config used for two instances warns, and each instance keeps its own store. */
    @Test
    fun sharedConfig_warnsAndKeepsInstancesApart() = runCountlyTest {
        val log = LogRecorder()
        val config = TestUtils.createBaseConfig(testScheduler).setLogListener(log)
        val first = Countly.instance("one").init(config)
        val second = Countly.instance("two").init(config)

        assertNotSame(first.countlyStore, second.countlyStore)
        assertNotSame(first.connectionQueue, second.connectionQueue)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Init] This CountlyConfig was already used to initialise another instance. Each instance keeps its own storage, device id and internal limits, but the values you set on this object apply to every instance built from it. Prefer a fresh CountlyConfig per instance."))
        first.halt()
        second.halt()
    }

    // ACCESSORS AND HEADERS

    /**
     * Each feature's accessor reached before init throws, and is counted as a w101 once the instance starts. The
     * device ID's accessor logs an error without a code, as upstream's does.
     */
    @Test
    fun accessors_beforeInit_eachCountAW101() = runCountlyTest {
        val countly = Countly()
        val accessors = listOf<() -> Any>(
            countly::consent, countly::sessions, countly::remoteConfig, countly::apm, countly::location,
            countly::attribution, countly::events, countly::crashes, countly::userProfile, countly::views,
            countly::requestQueue, countly::feedback, countly::ratings,
        )
        for (accessor in accessors) {
            assertFailsWith<IllegalStateException> { accessor() }
        }
        assertFailsWith<IllegalStateException> { countly.deviceId() }

        countly.init(TestUtils.createBaseConfig(testScheduler))

        assertEquals(accessors.size, TestUtils.logCode(countly, "w101"))
        countly.halt()
    }

    /** Custom headers given at init reach the queue as a copy, and can be added and overridden later. */
    @Test
    fun addCustomNetworkRequestHeaders_countsAddedAndOverridden() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).addCustomNetworkRequestHeaders(mapOf("X-A" to "1")).setLogListener(log))

        countly.requestQueue().addCustomNetworkRequestHeaders(mapOf("X-A" to "2", "X-B" to "3", "" to "skipped"))
        countly.requestQueue().addCustomNetworkRequestHeaders(emptyMap())

        assertTrue(log.has(ModuleLog.LogLevel.Info, "[addCustomNetworkRequestHeaders] Added:1 Overridden:1 TotalNow:2"))
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "[addCustomNetworkRequestHeaders] Provided map was null or empty, ignoring"))
        assertEquals<Map<String, String>?>(mapOf("X-A" to "2", "X-B" to "3"), countly.requestHeaderCustomValues)
        countly.halt()
    }

    /** The first screen to start is counted, starts the session's duration and begins the automatic session. */
    @Test
    fun testOnStart_firstCall() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()

            assertEquals(1, countly.getActivityCount())
            val prevSessionDurationStartTime = countly.moduleSessions!!.prevSessionDurationStartTime
            assertTrue(prevSessionDurationStartTime > 0)
            assertTrue(prevSessionDurationStartTime <= UtilsTime.monotonicTimeMs())
            assertEquals(1, TestUtils.getCurrentRQ(countly).count { "begin_session" in it })
        }
    }

    /** A second screen is counted and changes neither the session's duration start nor the session. */
    @Test
    fun testOnStart_subsequentCall() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            val prevSessionDurationStartTime = countly.moduleSessions!!.prevSessionDurationStartTime
            screens.start()

            assertEquals(2, countly.getActivityCount())
            assertEquals(prevSessionDurationStartTime, countly.moduleSessions!!.prevSessionDurationStartTime)
            assertEquals(1, TestUtils.getCurrentRQ(countly).count { "begin_session" in it })
        }
    }

    /** A stop with no screen started is ignored. */
    @Test
    fun testOnStop_unbalanced() = runCountlyTest {
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.stop()

            assertEquals(0, countly.getActivityCount())
            assertEquals(0, TestUtils.getCurrentRQ(countly).count { "end_session" in it })
        }
    }

    /** The last screen to stop ends the session; with no event queued, nothing but the session goes out. */
    @Test
    fun testOnStop_reallyStopping_emptyEventQueue() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            screens.stop()

            assertEquals(0, countly.getActivityCount())
            assertTrue(countly.moduleSessions!!.prevSessionDurationStartTime > 0)
            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(1, rq.count { "end_session" in it })
            assertEquals(0, rq.count { "events" in it })
        }
    }

    /** The last screen to stop sends the queued events, then ends the session. */
    @Test
    fun testOnStop_reallyStopping_nonEmptyEventQueue() = runCountlyTest {
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            countly.events().recordEvent("queued")
            screens.stop()

            assertEquals(0, countly.getActivityCount())
            val rq = TestUtils.getCurrentRQ(countly)
            val eventsAt = rq.indexOfFirst { "events" in it && "queued" in eventKeys(it) }
            val endAt = rq.indexOfFirst { "end_session" in it }
            assertTrue(eventsAt in 0 until endAt, "the events go out before the session ends: $rq")
            assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        }
    }

    /** A stop that leaves a screen started ends nothing and sends nothing. */
    @Test
    fun testOnStop_notStopping() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            screens.start()
            val prevSessionDurationStartTime = countly.moduleSessions!!.prevSessionDurationStartTime
            countly.events().recordEvent("queued")
            screens.stop()

            assertEquals(1, countly.getActivityCount())
            assertEquals(prevSessionDurationStartTime, countly.moduleSessions!!.prevSessionDurationStartTime)
            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(0, rq.count { "end_session" in it })
            assertEquals(0, rq.count { "events" in it })
        }
    }

    /** An empty event queue queues no request. */
    @Test
    fun testSendEventsIfNeeded_emptyQueue() = runCountlyTest {
        val countly = initCountly()
        val queued = TestUtils.getCurrentRQ(countly)

        countly.moduleRequestQueue!!.sendEventsIfNeeded(false)

        assertEquals(queued, TestUtils.getCurrentRQ(countly))
    }

    /** Fewer events than the threshold stay in the event queue. */
    @Test
    fun testSendEventsIfNeeded_lessThanThreshold() = runCountlyTest {
        val countly = initCountly()
        queueEvents(countly, 9)

        countly.moduleRequestQueue!!.sendEventsIfNeeded(false)

        assertEquals(0, TestUtils.getCurrentRQ(countly).count { "events" in it })
        assertEquals(9, countly.countlyStore!!.getEventQueueSize())
    }

    /** As many events as the threshold go out in one request. */
    @Test
    fun testSendEventsIfNeeded_equalToThreshold() = runCountlyTest {
        val countly = initCountly()
        queueEvents(countly, Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT)

        countly.moduleRequestQueue!!.sendEventsIfNeeded(false)

        val eventRequests = TestUtils.getCurrentRQ(countly).filter { "events" in it }
        assertEquals(1, eventRequests.size)
        assertEquals(List(100) { "queued_$it" }, eventKeys(eventRequests.single()))
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
    }

    /** More events than the threshold all go out in one request. */
    @Test
    fun testSendEventsIfNeeded_moreThanThreshold() = runCountlyTest {
        val countly = initCountly()
        queueEvents(countly, 120)

        countly.moduleRequestQueue!!.sendEventsIfNeeded(false)

        val eventRequests = TestUtils.getCurrentRQ(countly).filter { "events" in it }
        assertEquals(1, eventRequests.size)
        assertEquals(List(120) { "queued_$it" }, eventKeys(eventRequests.single()))
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
    }

    /** Without a session the timer still has the queue send what it holds. */
    @Test
    fun testOnTimer_noActiveSession() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler, server))
        runCurrent()
        countly.countlyStore!!.addRequest("timer_probe=1", false)

        countly.onTimer()
        runCurrent()

        assertEquals(listOf("1"), server.received.mapNotNull { it.params["timer_probe"] })
        assertTrue(countly.countlyStore!!.getRequests().isEmpty())
    }

    /** In a session the timer sends the time since the last update; with no event queued, nothing more. */
    @Test
    fun testOnTimer_activeSession_emptyEventQueue() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            clock.advanceBy(2000)

            countly.onTimer()

            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(listOf("2"), rq.mapNotNull { it["session_duration"] })
            assertEquals(0, rq.count { "events" in it })
        }
    }

    /** In a session the timer sends the queued events and the time since the last update. */
    @Test
    fun testOnTimer_activeSession_nonEmptyEventQueue() = runCountlyTest {
        clock.install()
        val countly = joinedCountly()
        Screens().use { screens ->
            screens.start()
            countly.events().recordEvent("queued")
            clock.advanceBy(2000)

            countly.onTimer()

            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(listOf("2"), rq.mapNotNull { it["session_duration"] })
            assertEquals(listOf(listOf("queued")), rq.filter { "events" in it }.map(::eventKeys))
        }
    }

    /** With session updates turned off, the timer sends no update; with no event queued, nothing at all. */
    @Test
    fun testOnTimer_activeSession_emptyEventQueue_sessionTimeUpdatesDisabled() = runCountlyTest {
        clock.install()
        val countly = joinedCountly(TestUtils.createBaseConfig(testScheduler).setDisableUpdateSessionRequests(true))
        Screens().use { screens ->
            screens.start()
            val queued = TestUtils.getCurrentRQ(countly)
            clock.advanceBy(2000)

            countly.onTimer()

            assertEquals(queued, TestUtils.getCurrentRQ(countly))
        }
    }

    /** With session updates turned off, the timer still sends the queued events. */
    @Test
    fun testOnTimer_activeSession_nonEmptyEventQueue_sessionTimeUpdatesDisabled() = runCountlyTest {
        clock.install()
        val countly = joinedCountly(TestUtils.createBaseConfig(testScheduler).setDisableUpdateSessionRequests(true))
        Screens().use { screens ->
            screens.start()
            countly.events().recordEvent("queued")
            clock.advanceBy(2000)

            countly.onTimer()

            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(0, rq.count { "session_duration" in it })
            assertEquals(listOf(listOf("queued")), rq.filter { "events" in it }.map(::eventKeys))
        }
    }
}
