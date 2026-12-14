// Tests for the timestamp offset of an SDK instance: every time the instance sends is moved back by the offset
// (requests, events, the time inside event and view IDs, performance traces, past events), durations and the time
// zone are not, the request age check reads the moved clock, one instance's offset does not reach another, and a
// device ID change without merge can name the offset of the next ID.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimestampOffsetTests {
    private val hourMs = 3_600_000L
    private val clock = TestClock(1_700_000_000_000L)

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** An instance with manual sessions from the base config for [deviceId], changed by [configure], with the test clock in use. */
    private fun TestScope.initCountly(
        server: TestServer = TestServer(StandardTestDispatcher(testScheduler)),
        deviceId: String? = TestUtils.commonDeviceId,
        configure: CountlyConfig.() -> Unit = {},
    ): Countly {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler, server, deviceId).enableManualSessionControl()
        config.configure()
        return Countly().init(config)
    }

    /**
     * Checks that [timestamp] is the clock's time moved back by [offsetMs]. A timestamp is unique among the SDK's
     * latest ones, so with the clock standing still it may be a few milliseconds past it.
     */
    private fun assertMoved(offsetMs: Long, timestamp: Long, what: String) {
        val moved = clock.nowMs - offsetMs
        assertTrue(timestamp in moved until moved + 50, "$what: [$timestamp] for a moved clock at [$moved]")
    }

    /**
     * The events of every events request [countly]'s queue holds, after its recorded events were queued; those under
     * [deviceId] when one is given.
     */
    private fun queuedEvents(countly: Countly, deviceId: String? = null): List<JSONObject> {
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)
        return TestUtils.getCurrentRQ(countly, "&events=").filter { deviceId == null || it["device_id"] == deviceId }.flatMap { request ->
            val events = JSONArray(request.getValue("events"))
            (0 until events.length()).map { events.getJSONObject(it) }
        }
    }

    /** Whether the view event [event] is the start of its view and not its end. */
    private fun startsAView(event: JSONObject): Boolean = event.getJSONObject("segmentation").has("visit")

    /** The APM data of every APM request [countly]'s queue holds. */
    private fun apmRequests(countly: Countly): List<JSONObject> =
        TestUtils.getCurrentRQ(countly, "&apm=").map { JSONObject(it.getValue("apm")) }

    @Test
    fun offset_movesRequestsAndEvents_withTheirHourAndDay() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.events().recordEvent("moved")
        val event = queuedEvents(countly).single { it.getString("key") == "moved" }
        val request = TestUtils.getCurrentRQ(countly, "&events=").single()

        val requestTime = request.getValue("timestamp").toLong()
        assertMoved(hourMs, requestTime, "the request")
        val requestInstant = UtilsTime.Instant.get(requestTime)
        assertEquals(requestInstant.hour.toString(), request["hour"])
        assertEquals(requestInstant.dow.toString(), request["dow"])

        val eventTime = event.getLong("timestamp")
        assertMoved(hourMs, eventTime, "the event")
        val eventInstant = UtilsTime.Instant.get(eventTime)
        assertEquals(eventInstant.hour, event.getInt("hour"))
        assertEquals(eventInstant.dow, event.getInt("dow"))
        countly.halt()
    }

    /** The time zone is the device's, whatever the offset. */
    @Test
    fun offset_keepsTz() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(26 * hourMs) }

        countly.requestQueue().addDirectRequest(mapOf("marker" to "a"))

        assertEquals(TestMetricProvider().getTimezoneOffset(), TestUtils.getCurrentRQ(countly).single()["tz"])
        countly.halt()
    }

    /** An event or view ID ends with the time it was made at, which is the moved time too. */
    @Test
    fun offset_movesTheTimeInEventAndViewIds() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.events().recordEvent("moved")
        countly.views().startView("screen")

        val ids = queuedEvents(countly).map { it.getString("id") }
        assertEquals(2, ids.size)
        for (id in ids) {
            //six random bytes in Base64, then the time
            assertMoved(hourMs, id.drop(8).toLong(), "the ID [$id]")
        }
        countly.halt()
    }

    @Test
    fun offset_movesTraces_andKeepsTheirDurations() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.apm().startTrace("trace")
        clock.advanceBy(1500)
        countly.apm().endTrace("trace", null)

        val apm = apmRequests(countly).single()
        assertMoved(hourMs, apm.getLong("etz"), "the end of the trace")
        assertEquals(apm.getLong("etz") - 1500, apm.getLong("stz"))
        assertEquals(1500, apm.getJSONObject("apm_metrics").getLong("duration"))
        countly.halt()
    }

    /** Both ends of the app start are readings of the clock: they move together, so the duration holds. */
    @Test
    fun offset_movesTheAppStartTrace() = runCountlyTest {
        val appStart = clock.nowMs - 2000
        val countly = initCountly {
            setTimestampOffset(hourMs)
            apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger().setAppStartTimestampOverride(appStart)
        }

        countly.apm().setAppIsLoaded()

        val apm = apmRequests(countly).single()
        assertEquals(appStart - hourMs, apm.getLong("stz"))
        assertEquals(clock.nowMs - hourMs, apm.getLong("etz"))
        assertEquals(2000, apm.getJSONObject("apm_metrics").getLong("duration"))
        countly.halt()
    }

    /** The times an app gives for a network request are times of the device's clock, and are moved as the SDK's own are. */
    @Test
    fun givenNetworkTraceTimes_areMovedToo() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }
        val start = clock.nowMs - 5000

        countly.apm().recordNetworkTrace("call", 200, 10, 20, start, start + 1200)

        val apm = apmRequests(countly).single()
        assertEquals(start - hourMs, apm.getLong("stz"))
        assertEquals(start + 1200 - hourMs, apm.getLong("etz"))
        assertEquals(1200, apm.getJSONObject("apm_metrics").getLong("response_time"))
        countly.halt()
    }

    /** The timestamp an app gives for a past event is a time of the device's clock, and is moved as the SDK's own are. */
    @Test
    fun pastEvent_isMovedToo() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }
        val past = clock.nowMs - 10_000

        countly.events().recordPastEvent("past", null, past)

        val event = queuedEvents(countly).single { it.getString("key") == "past" }
        assertEquals(past - hourMs, event.getLong("timestamp"))
        countly.halt()
    }

    @Test
    fun negativeOffset_isIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly {
            setLogListener(log)
            setTimestampOffset(-5)
        }

        countly.requestQueue().addDirectRequest(mapOf("marker" to "a"))

        assertEquals(0L, countly.reportedTime.offsetMs)
        assertMoved(0, TestUtils.getCurrentRQ(countly).single().getValue("timestamp").toLong(), "the request")
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Init] The timestamp offset [-5] is negative and is ignored"), log.messages(ModuleLog.LogLevel.Warning).toString())
        countly.halt()
    }

    /** Without an offset the times are the clock's. */
    @Test
    fun noOffset_sendsTheClocksTime() = runCountlyTest {
        val countly = initCountly()

        countly.requestQueue().addDirectRequest(mapOf("marker" to "a"))

        assertEquals(0L, countly.reportedTime.offsetMs)
        assertMoved(0, TestUtils.getCurrentRQ(countly).single().getValue("timestamp").toLong(), "the request")
        countly.halt()
    }

    /** A request stamped three hours back is not an hour old: its age is told on the clock it was stamped with. */
    @Test
    fun requestAgeCheck_readsTheMovedClock() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = initCountly(server) {
            setTimestampOffset(3 * hourMs)
            setRequestDropAgeHours(1)
        }

        countly.requestQueue().addDirectRequest(mapOf("marker" to "kept"))
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(listOf("kept"), server.received.mapNotNull { it.params["marker"] })
        countly.halt()
    }

    /** With an offset, a request older than the drop age on the moved clock is still dropped. */
    @Test
    fun requestAgeCheck_dropsWhatIsOldOnTheMovedClock() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/i", status = 503)
        val countly = initCountly(server) {
            setTimestampOffset(3 * hourMs)
            setRequestDropAgeHours(1)
        }
        countly.requestQueue().addDirectRequest(mapOf("marker" to "old"))
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)

        clock.advanceBy(2 * hourMs)
        server.respond("/i")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(1, server.received.count { it.params["marker"] == "old" })
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())
        countly.halt()
    }

    /** Checks that every request [countly]'s queue holds under [deviceId] is moved back by [offsetMs], and that there are [count] of them. */
    private fun assertRequestsMoved(countly: Countly, deviceId: String, offsetMs: Long, count: Int) {
        val requests = TestUtils.getCurrentRQ(countly).filter { it["device_id"] == deviceId }
        assertEquals(count, requests.size, "requests under [$deviceId]: $requests")
        for (request in requests) {
            assertMoved(offsetMs, request.getValue("timestamp").toLong(), "the request $request")
        }
    }

    /** What was recorded under the previous ID goes out with the previous offset, what follows under the next ID with the given one. */
    @Test
    fun changeWithoutMerge_previousIdKeepsItsOffset_nextIdTakesTheGivenOne() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }
        countly.events().recordEvent("before")

        countly.deviceId().changeWithoutMerge("next", 2 * hourMs)
        countly.requestQueue().addDirectRequest(mapOf("marker" to "after"))

        assertEquals("next", countly.deviceId().getID())
        assertEquals(2 * hourMs, countly.reportedTime.offsetMs)
        assertRequestsMoved(countly, TestUtils.commonDeviceId, hourMs, 1)
        val before = JSONArray(TestUtils.getCurrentRQ(countly, "&events=").single().getValue("events")).getJSONObject(0)
        assertMoved(hourMs, before.getLong("timestamp"), "the event recorded before the change")
        assertRequestsMoved(countly, "next", 2 * hourMs, 1)
        countly.halt()
    }

    /**
     * With an offset the next ID starts apart from the previous one: the views end under the ID they ran for, and
     * no event of the next ID names an event or a view of the previous one, by its ID or by its name.
     */
    @Test
    fun changeWithoutMerge_withAnOffset_nextIdNamesNothingOfThePreviousOne() = runCountlyTest {
        val countly = initCountly {
            setTimestampOffset(hourMs)
            experimental.enablePreviousNameRecording()
        }
        countly.views().startAutoStoppedView("screen first")
        countly.views().startView("screen before")
        countly.events().recordEvent("before")

        countly.deviceId().changeWithoutMerge("next", 2 * hourMs)
        countly.events().recordEvent("after")
        //a view event the app records itself names the view before the current one
        countly.events().recordEvent("[CLY]_view", mapOf("name" to "recorded"))
        countly.views().startView("screen after")

        val previous = queuedEvents(countly, TestUtils.commonDeviceId)
        val viewBefore = previous.filter { it.getString("key") == "[CLY]_view" && it.getJSONObject("segmentation").getString("name") == "screen before" }
        assertEquals(listOf(true, false), viewBefore.map(::startsAView), "the start and the end of the view: $viewBefore")
        assertEquals(viewBefore[0].getString("id"), viewBefore[1].getString("id"))

        val next = queuedEvents(countly, "next")
        val after = next.single { it.getString("key") == "after" }
        assertEquals("", after.optString("peid"))
        assertEquals("", after.optString("cvid"))
        assertEquals("", after.getJSONObject("segmentation").getString("cly_pen"))
        assertEquals("", after.getJSONObject("segmentation").getString("cly_cvn"))
        for (viewAfter in next.filter { it.getString("key") == "[CLY]_view" }) {
            assertEquals("", viewAfter.optString("pvid"), viewAfter.toString())
            assertEquals("", viewAfter.getJSONObject("segmentation").getString("cly_pvn"), viewAfter.toString())
        }
        assertEquals(2, next.count { it.getString("key") == "[CLY]_view" })
        val idsOfThePrevious = previous.map { it.getString("id") }.toSet()
        for (event in next) {
            for (name in listOf("id", "peid", "pvid", "cvid")) {
                assertTrue(event.optString(name) !in idsOfThePrevious, "[$name] of $event")
            }
        }
        countly.halt()
    }

    /**
     * A timed event that runs when the ID changes with an offset began under the previous ID: it is cancelled, so
     * that the next ID reports no time from before the change.
     */
    @Test
    fun changeWithoutMerge_withAnOffset_cancelsTheRunningTimedEvents() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly {
            setLogListener(log)
            setTimestampOffset(hourMs)
        }
        countly.events().startEvent("timed")
        countly.events().startEvent("timed too")
        //a platform can warn about its own setup at init
        val warningsBeforeTheChange = log.messages(ModuleLog.LogLevel.Warning).size

        countly.deviceId().changeWithoutMerge("next", 2 * hourMs)

        assertFalse(countly.events().endEvent("timed"))
        assertEquals(
            listOf(
                "[ModuleEvents] cancelTimedEventsAndForgetThePreviousEvent, cancelling the timed events that are running: [2]",
                "[ModuleEvents] endEventInternal, no timed event with this key is running, the call is ignored. Key:[timed]",
            ),
            log.messages(ModuleLog.LogLevel.Warning).drop(warningsBeforeTheChange),
        )
        assertEquals(emptyList(), queuedEvents(countly).map { it.getString("key") })
        countly.halt()
    }

    /**
     * Without an offset the change is the Android SDK's: a view and a timed event go on, and the next event names
     * the one before it.
     */
    @Test
    fun changeWithoutMerge_withoutAnOffset_keepsWhatRunsAndThePreviousEvent() = runCountlyTest {
        val countly = initCountly()
        val viewId = countly.views().startView("screen")
        countly.events().startEvent("timed")
        countly.events().recordEvent("before")

        countly.deviceId().changeWithoutMerge("next")
        countly.events().recordEvent("after")
        assertTrue(countly.events().endEvent("timed"))

        val previous = queuedEvents(countly, TestUtils.commonDeviceId)
        assertEquals(listOf(true), previous.filter { it.getString("key") == "[CLY]_view" }.map(::startsAView))
        val next = queuedEvents(countly, "next")
        val after = next.single { it.getString("key") == "after" }
        assertEquals(previous.single { it.getString("key") == "before" }.getString("id"), after.getString("peid"))
        assertEquals(viewId, after.getString("cvid"))
        assertEquals(1, next.count { it.getString("key") == "timed" })
        countly.halt()
    }

    /**
     * Leaving temporary ID mode is no other user, also with an offset: a view and a timed event go on, and the next
     * event names the one before it.
     */
    @Test
    fun changeWithoutMerge_leavingTemporaryModeWithAnOffset_keepsWhatRunsAndThePreviousEvent() = runCountlyTest {
        val countly = initCountly(deviceId = null) { enableTemporaryDeviceIdMode() }
        val viewId = countly.views().startView("screen")
        countly.events().startEvent("timed")
        countly.events().recordEvent("before")

        countly.deviceId().changeWithoutMerge("real", hourMs)
        countly.events().recordEvent("after")
        assertTrue(countly.events().endEvent("timed"))

        val events = queuedEvents(countly, "real")
        assertEquals(1, events.count { it.getString("key") == "timed" })
        assertEquals(listOf(true), events.filter { it.getString("key") == "[CLY]_view" }.map(::startsAView))
        val after = events.single { it.getString("key") == "after" }
        assertEquals(events.single { it.getString("key") == "before" }.getString("id"), after.getString("peid"))
        assertEquals(viewId, after.getString("cvid"))
        countly.halt()
    }

    /** An offset of zero is an offset: the next ID's times are the clock's. */
    @Test
    fun changeWithoutMerge_zeroOffset_stopsMovingTheTimes() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.deviceId().changeWithoutMerge("next", 0)
        countly.requestQueue().addDirectRequest(mapOf("marker" to "after"))

        assertEquals(0L, countly.reportedTime.offsetMs)
        assertRequestsMoved(countly, "next", 0, 1)
        countly.halt()
    }

    /** The change without an offset leaves the instance's offset as it is. */
    @Test
    fun changeWithoutMerge_withoutAnOffset_leavesTheOffset() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.deviceId().changeWithoutMerge("next")
        countly.requestQueue().addDirectRequest(mapOf("marker" to "after"))

        assertEquals(hourMs, countly.reportedTime.offsetMs)
        assertRequestsMoved(countly, "next", hourMs, 1)
        countly.halt()
    }

    /** A call that changes no ID changes no offset: the same ID, an empty one, none. */
    @Test
    fun changeWithoutMerge_idThatChangesNothing_leavesTheOffset() = runCountlyTest {
        val countly = initCountly { setTimestampOffset(hourMs) }

        countly.deviceId().changeWithoutMerge(TestUtils.commonDeviceId, 2 * hourMs)
        countly.deviceId().changeWithoutMerge("", 2 * hourMs)
        countly.deviceId().changeWithoutMerge(null, 2 * hourMs)

        assertEquals(TestUtils.commonDeviceId, countly.deviceId().getID())
        assertEquals(hourMs, countly.reportedTime.offsetMs)
        countly.halt()
    }

    /** In temporary ID mode, asking for the temporary ID again changes nothing, the offset included. */
    @Test
    fun changeWithoutMerge_temporaryIdInTemporaryMode_leavesTheOffset() = runCountlyTest {
        val countly = initCountly(deviceId = null) {
            enableTemporaryDeviceIdMode()
            setTimestampOffset(hourMs)
        }
        assertTrue(countly.moduleDeviceId!!.isTemporaryIdEnabled())

        countly.deviceId().changeWithoutMerge(DeviceId.temporaryCountlyDeviceId, 2 * hourMs)

        assertTrue(countly.moduleDeviceId!!.isTemporaryIdEnabled())
        assertEquals(hourMs, countly.reportedTime.offsetMs)
        countly.halt()
    }

    /**
     * Leaving temporary ID mode: the requests held under the temporary ID keep the times they were stamped with and
     * get the ID, and everything made for the ID from then on, the requests of the change itself included, is
     * moved by the given offset.
     */
    @Test
    fun changeWithoutMerge_leavingTemporaryMode_appliesTheOffset() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val countly = initCountly(server, deviceId = null) {
            enableTemporaryDeviceIdMode()
            setTimestampOffset(hourMs)
        }
        assertTrue(countly.moduleDeviceId!!.isTemporaryIdEnabled())
        countly.requestQueue().addDirectRequest(mapOf("marker" to "held"))
        runCurrent()
        assertTrue(server.received.none { it.params["marker"] == "held" }, "nothing is sent in temporary ID mode")

        countly.deviceId().changeWithoutMerge("real", 2 * hourMs)
        countly.requestQueue().addDirectRequest(mapOf("marker" to "after"))
        runCurrent()

        assertEquals(2 * hourMs, countly.reportedTime.offsetMs)
        val underTheId = server.received.filter { it.params["device_id"] == "real" }
        assertMoved(hourMs, underTheId.single { it.params["marker"] == "held" }.params.getValue("timestamp").toLong(), "the held request")
        val madeForTheId = underTheId.filter { it.params["marker"] != "held" }
        assertTrue(madeForTheId.any { it.params["marker"] == "after" }, madeForTheId.map { it.path + "?" + it.query }.toString())
        assertTrue(madeForTheId.size > 1, "the change's own requests reached the server: " + madeForTheId.map { it.path })
        for (request in madeForTheId) {
            assertMoved(2 * hourMs, request.params.getValue("timestamp").toLong(), "the request to ${request.path}")
        }
        countly.halt()
    }

    /** A negative offset is not an offset: the ID changes and the instance's offset stays. */
    @Test
    fun changeWithoutMerge_negativeOffset_changesTheIdOnly() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly {
            setLogListener(log)
            setTimestampOffset(hourMs)
        }

        countly.deviceId().changeWithoutMerge("next", -5)

        assertEquals("next", countly.deviceId().getID())
        assertEquals(hourMs, countly.reportedTime.offsetMs)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleDeviceId] The timestamp offset [-5] is negative and is ignored"), log.messages(ModuleLog.LogLevel.Warning).toString())
        countly.halt()
    }

    @Test
    fun twoInstances_offsetOfOneDoesNotReachTheOther() = runCountlyTest {
        clock.install()
        val moved = Countly.instance("offsetMoved").init(TestUtils.createBaseConfig(testScheduler, deviceId = "moved").enableManualSessionControl().setTimestampOffset(hourMs))
        val unmoved = Countly.instance("offsetUnmoved").init(TestUtils.createBaseConfig(testScheduler, deviceId = "unmoved").enableManualSessionControl())
        try {
            moved.requestQueue().addDirectRequest(mapOf("marker" to "a"))
            unmoved.requestQueue().addDirectRequest(mapOf("marker" to "b"))
            moved.requestQueue().addDirectRequest(mapOf("marker" to "c"))

            val movedTimes = TestUtils.getCurrentRQ(moved).map { it.getValue("timestamp").toLong() }
            val unmovedTimes = TestUtils.getCurrentRQ(unmoved).map { it.getValue("timestamp").toLong() }
            assertEquals(2, movedTimes.size)
            movedTimes.forEach { assertMoved(hourMs, it, "the moved instance's request") }
            assertTrue(movedTimes[0] < movedTimes[1], movedTimes.toString())
            assertMoved(0, unmovedTimes.single(), "the unmoved instance's request")
        } finally {
            Countly.removeInstance("offsetMoved")
            Countly.removeInstance("offsetUnmoved")
        }
    }
}
