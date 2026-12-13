// Tests for the timestamp offset of an SDK instance: every time the instance sends is moved back by the offset
// (requests, events, the time inside event and view IDs, performance traces, past events), durations and the time
// zone are not, the request age check reads the moved clock, and one instance's offset does not reach another.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimestampOffsetTests {
    private val hourMs = 3_600_000L
    private val clock = TestClock(1_700_000_000_000L)

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** An instance with manual sessions from the base config, changed by [configure], with the test clock in use. */
    private fun TestScope.initCountly(
        server: TestServer = TestServer(StandardTestDispatcher(testScheduler)),
        configure: CountlyConfig.() -> Unit = {},
    ): Countly {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl()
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

    /** The events of every events request [countly]'s queue holds, after its recorded events were queued. */
    private fun queuedEvents(countly: Countly): List<JSONObject> {
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)
        return TestUtils.getCurrentRQ(countly, "&events=").flatMap { request ->
            val events = JSONArray(request.getValue("events"))
            (0 until events.length()).map { events.getJSONObject(it) }
        }
    }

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
