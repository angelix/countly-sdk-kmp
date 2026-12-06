// Tests for the health check an instance sends once per init: when it is sent and when not, what it carries, how its
// answer changes the counters, and that the counters are stored when the app stops. Ported from the module cases of
// the Countly Android SDK's ModuleHealthCheckTests; its counter cases are HealthCheckCounterTests', and the case that
// counts the calls of the crash feature comes with the crash module.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleHealthCheckTests {
    private var testServer: TestServer? = null

    /** A test that installs a test clock does not leave it to the tests after it. */
    @AfterTest
    fun tearDown() {
        restoreSystemTime()
    }

    /** The server of this test. It answers the settings requests with empty settings, so they record nothing. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also {
        it.respond("/o/sdk", body = ServerConfigBuilder().build())
        testServer = it
    }

    /** The base config with sessions left to the test, so no session request joins the health check. */
    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server()).enableManualSessionControl()

    /** The health check requests the server received. */
    private fun TestScope.healthChecks(): List<ReceivedRequest> = server().received.filter { it.params.containsKey("hc") }

    /** How many times the health check module's own counters counted the log code [code]. */
    private fun healthCode(countly: Countly, code: String): Int =
        countly.moduleHealthCheck!!.hCounter!!.snapshot().getJSONObject(HealthCheckCounter.requestKeyLogCodes).optInt(code)

    /** Stores the counters a previous run left: 3 errors and 4 warnings. */
    private fun storePreviousCounters(config: CountlyConfig) {
        CountlyStore(config.storageOverride!!, ModuleLog()).setHealthCheckCounterState("""{"LErr":3,"LWar":4}""")
    }

    /**
     * A default init sends exactly one health check, to the "/i" endpoint, carrying the counters, and marks the module
     * as having sent it. Halt takes the module away.
     */
    @Test
    fun init_healthCheckEnabled_sendsSingleRequestToIEndpoint() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server()))
        runCurrent()

        val request = healthChecks().single()
        assertEquals("/i", request.path)
        val hc = JSONObject(request.params.getValue("hc"))
        assertTrue(hc.has(HealthCheckCounter.requestKeyLogCodes), hc.toString())
        assertTrue(countly.moduleHealthCheck!!.healthCheckSent)

        countly.halt()
        assertNull(countly.moduleHealthCheck)
    }

    /** With the health check disabled, init sends none, while the counters keep counting. */
    @Test
    fun init_healthCheckDisabled_doesNotSend() = runCountlyTest {
        val countly = Countly().init(config().disableHealthCheck())
        runCurrent()

        assertTrue(healthChecks().isEmpty())
        assertFalse(countly.moduleHealthCheck!!.healthCheckEnabled)
        assertFalse(countly.moduleHealthCheck!!.healthCheckSent)

        countly.requestQueue().changeServerUrl(null)
        assertEquals(1, healthCode(countly, "e102"))
        countly.events().recordEvent("counted_while_disabled")
        assertEquals(1, TestUtils.usage(countly, "events", "record"))
        countly.halt()
    }

    /**
     * While an automatic crash is reported, the module's counters count nothing: no warning, error or log code, and
     * no call of a feature.
     */
    @Test
    fun stopRecordingForCrash_ignoresEveryCount() = runCountlyTest {
        val countly = Countly().init(config())
        val counter = countly.moduleHealthCheck!!.hCounter!!
        counter.clearValues()

        counter.stopRecordingForCrash()
        counter.logWarning()
        counter.logError()
        counter.recordLogCode("w700")
        countly.events().recordEvent("during_crash")

        assertEquals(0L, counter.countLogWarning)
        assertEquals(0L, counter.countLogError)
        assertEquals(0, healthCode(countly, "w700"))
        assertEquals(0, TestUtils.usage(countly, "events", "record"))
        countly.halt()
    }

    /** A disabled health check is not sent when temporary device ID mode ends either. */
    @Test
    fun healthCheckDisabled_leavingTemporaryIdModeSendsNone() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode().disableHealthCheck()
        val countly = Countly().init(config)
        runCurrent()

        countly.deviceId().changeWithoutMerge("real_device_id")
        runCurrent()

        assertTrue(healthChecks().isEmpty())
        assertFalse(countly.moduleHealthCheck!!.healthCheckSent)
        countly.halt()
    }

    /** In temporary device ID mode the health check is not sent, and the module has not sent it. */
    @Test
    fun init_temporaryDeviceIdMode_doesNotSend() = runCountlyTest {
        //an explicit device ID would take precedence over temporary mode
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode()
        val countly = Countly().init(config)
        runCurrent()

        assertTrue(healthChecks().isEmpty())
        assertTrue(countly.moduleHealthCheck!!.healthCheckEnabled)
        assertFalse(countly.moduleHealthCheck!!.healthCheckSent)
        countly.halt()
    }

    /** Leaving temporary device ID mode sends the health check init held back, under the device ID it was left with. */
    @Test
    fun exitingTemporaryIdMode_sendsTheHealthCheck() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode()
        val countly = Countly().init(config)
        runCurrent()
        assertTrue(healthChecks().isEmpty())

        countly.deviceId().changeWithoutMerge("real_device_id")
        runCurrent()

        assertEquals("real_device_id", healthChecks().single().params["device_id"])
        assertTrue(countly.moduleHealthCheck!!.healthCheckSent)
        countly.halt()
    }

    /** With networking off in the behavior settings, the health check does not go out. */
    @Test
    fun networkingOff_healthCheckIsNotSent() = runCountlyTest {
        val config = config()
        CountlyStore(config.storageOverride!!, ModuleLog()).setServerConfig(ServerConfigBuilder().networking(false).build())
        val countly = Countly().init(config)
        runCurrent()

        assertTrue(server().received.any { it.params["method"] == "sc" })
        assertTrue(healthChecks().isEmpty())
        countly.halt()
    }

    /** Once sent, the health check is not sent again in the same init. */
    @Test
    fun sendHealthCheck_calledAgain_isNoOp() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server()))
        runCurrent()
        assertEquals(1, healthChecks().size)

        countly.moduleHealthCheck!!.sendHealthCheck()
        runCurrent()

        assertEquals(1, healthChecks().size)
        countly.halt()
    }

    /** An accepted answer takes away what the health check reported and keeps what was counted after it. */
    @Test
    fun successResponse_takesAwayWhatWasReported() = runCountlyTest {
        val config = config()
        storePreviousCounters(config)
        val countly = Countly().init(config)
        val counter = countly.moduleHealthCheck!!.hCounter!!
        counter.logError()

        runCurrent()

        assertEquals(1, healthChecks().size)
        assertEquals(1, counter.countLogError)
        assertEquals(0, counter.countLogWarning)
        countly.halt()
    }

    /**
     * Without an answer (no connection) the counters are kept for the next start, and the failure itself is not logged
     * as a warning or an error, so it does not count itself.
     */
    @Test
    fun nullResponse_keepsCounters() = runCountlyTest {
        server().fail("/i", IllegalStateException("no connection"))
        val config = config()
        storePreviousCounters(config)
        val countly = Countly().init(config)
        val counter = countly.moduleHealthCheck!!.hCounter!!
        val errors = counter.countLogError
        val warnings = counter.countLogWarning
        counter.logError()
        counter.logError()

        runCurrent()

        assertEquals(1, healthChecks().size)
        assertEquals(errors + 2, counter.countLogError)
        assertEquals(warnings, counter.countLogWarning)
        countly.halt()
    }

    /** An answer without "result" is not taken as accepted, so the counters are kept. */
    @Test
    fun responseWithoutResult_keepsCounters() = runCountlyTest {
        server().respond("/i", body = """{"foo":"bar"}""")
        val config = config()
        storePreviousCounters(config)
        val countly = Countly().init(config)
        val counter = countly.moduleHealthCheck!!.hCounter!!
        val errors = counter.countLogError
        counter.logError()

        runCurrent()

        assertEquals(1, healthChecks().size)
        assertEquals(errors + 1, counter.countLogError)
        countly.halt()
    }

    /** An accepted answer that arrives after the module halted neither fails nor takes anything away from the counters. */
    @Test
    fun successResponse_afterHalt_doesNotCrash() = runCountlyTest {
        val config = config()
        storePreviousCounters(config)
        val countly = Countly().init(config)
        val module = countly.moduleHealthCheck!!
        val counter = module.hCounter!!

        module.halt()
        assertNull(module.hCounter)
        runCurrent()

        assertEquals(1, healthChecks().size)
        assertEquals(3, counter.countLogError)
        countly.halt()
    }

    /** A stopped activity reported after the module halted does not fail. */
    @Test
    fun onActivityStopped_afterHalt_doesNotCrash() = runCountlyTest {
        val countly = Countly().init(config())
        val module = countly.moduleHealthCheck!!

        module.halt()
        assertNull(module.hCounter)

        module.onActivityStopped(0)
        countly.halt()
    }

    /** A stopped activity stores the current counters, so they survive a process death between sessions. */
    @Test
    fun onActivityStopped_persistsCounterState() = runCountlyTest {
        val countly = Countly().init(config())
        val counter = countly.moduleHealthCheck!!.hCounter!!
        counter.logWarning()
        val expected = counter.countLogWarning

        countly.moduleHealthCheck!!.onActivityStopped(0)

        val stored = countly.countlyStore!!.getHealthCheckCounterState()
        assertTrue(expected >= 1)
        assertEquals(expected, JSONObject(stored).getLong("LWar"))
        countly.halt()
    }

    /**
     * The session timer and the end of a session store the counters, so an app killed in the
     * foreground keeps what was counted.
     */
    @Test
    fun timerAndSessionEnd_persistCounterState() = runCountlyTest {
        val countly = Countly().init(config())
        val counter = countly.moduleHealthCheck!!.hCounter!!

        counter.recordLogCode("w700")
        countly.onTimer()
        assertEquals(1, JSONObject(countly.countlyStore!!.getHealthCheckCounterState()).getJSONObject("LC").getInt("w700"))

        countly.sessions().beginSession()
        counter.recordLogCode("w701")
        countly.sessions().endSession()
        assertEquals(1, JSONObject(countly.countlyStore!!.getHealthCheckCounterState()).getJSONObject("LC").getInt("w701"))
        countly.halt()
    }

    /**
     * A manual session call while the SDK tracks sessions automatically is ignored and reported as
     * w740.
     */
    @Test
    fun logCodes_manualSessionCallDuringAutomaticTrackingRecordsW740() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server()))
        countly.moduleHealthCheck!!.hCounter!!.clearValues()

        countly.sessions().beginSession()
        countly.sessions().endSession()

        assertEquals(2, healthCode(countly, "w740"))
        assertEquals(1, TestUtils.usage(countly, "sessions", "begin"))
        countly.halt()
    }

    /**
     * Every listed method of the session, event, view and crash features is counted once, at its
     * public entry point, whichever convenience form the app uses.
     */
    @Test
    fun methodUsage_publicCallsAreCounted() = runCountlyTest {
        val countly = Countly().init(config())
        countly.moduleHealthCheck!!.hCounter!!.clearValues()

        countly.sessions().beginSession()
        countly.sessions().updateSession()
        countly.sessions().endSession()

        countly.events().recordEvent("a")
        countly.events().recordEvent("b", 2)
        countly.events().recordEvent("c", HashMap(), 1, 0.0, 0.0)
        countly.events().startEvent("timed")
        countly.events().endEvent("timed")
        countly.events().startEvent("cancelled")
        countly.events().cancelEvent("cancelled")

        val viewId = countly.views().startView("screen")
        countly.views().pauseViewWithID(viewId)
        countly.views().resumeViewWithID(viewId)
        countly.views().stopViewWithID(viewId)
        countly.views().startAutoStoppedView("auto")
        countly.views().stopAllViews(null)

        countly.crashes().addCrashBreadcrumb("crumb")
        countly.crashes().recordHandledException(Exception("handled"))

        assertEquals(1, TestUtils.usage(countly, "sessions", "begin"))
        assertEquals(1, TestUtils.usage(countly, "sessions", "update"))
        assertEquals(1, TestUtils.usage(countly, "sessions", "end"))
        assertEquals(3, TestUtils.usage(countly, "events", "record"), "an ended timed event is not counted as a record call")
        assertEquals(2, TestUtils.usage(countly, "events", "start"))
        assertEquals(1, TestUtils.usage(countly, "events", "end"))
        assertEquals(1, TestUtils.usage(countly, "events", "cancel"))
        assertEquals(1, TestUtils.usage(countly, "views", "start"))
        assertEquals(1, TestUtils.usage(countly, "views", "pause"))
        assertEquals(1, TestUtils.usage(countly, "views", "resume"))
        assertEquals(1, TestUtils.usage(countly, "views", "stop"))
        assertEquals(1, TestUtils.usage(countly, "views", "startAuto"))
        assertEquals(1, TestUtils.usage(countly, "views", "stopAll"))
        assertEquals(1, TestUtils.usage(countly, "crashes", "log"))
        assertEquals(1, TestUtils.usage(countly, "crashes", "record"))
        countly.halt()
    }

    /**
     * While consent is required, a call of a feature without consent is not counted, and neither is
     * a log code the call records. Once the consent is given, calls of that feature are counted.
     */
    @Test
    fun methodUsage_followsTheConsentOfEachFeature() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true))
        val counter = countly.moduleHealthCheck!!.hCounter!!
        counter.clearValues()

        countly.events().recordEvent("blocked")
        countly.events().recordEvent("")
        countly.views().startView("blocked")
        assertEquals(0, TestUtils.usage(countly, "events", "record"))
        assertEquals(0, TestUtils.usage(countly, "views", "start"))
        assertEquals(0, healthCode(countly, "w701"))

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events))
        countly.events().recordEvent("allowed")
        countly.views().startView("still_blocked")
        assertEquals(1, TestUtils.usage(countly, "events", "record"))
        assertEquals(0, TestUtils.usage(countly, "views", "start"))
        countly.halt()
    }

    /**
     * Invalid or out of order calls of the session, event and view features record their log codes,
     * as warnings.
     */
    @Test
    fun logCodes_invalidCallsRecordTheirCodes() = runCountlyTest {
        //a view starts at a time on the monotonic clock, and Android's stubbed one reads 0, the start of a paused view
        TestClock(1_700_000_000_000L).install()
        val countly = Countly().init(config())
        val counter = countly.moduleHealthCheck!!.hCounter!!
        counter.clearValues()

        countly.events().recordEvent("")
        countly.events().recordPastEvent("no_timestamp", null, 0)
        countly.events().startEvent("timed")
        countly.events().startEvent("timed")
        countly.events().endEvent("not_running")
        countly.events().cancelEvent("not_running")

        countly.views().startView("")
        countly.views().stopViewWithID("missing_view_id")
        val viewId = countly.views().startView("screen")
        countly.views().pauseViewWithID(viewId)
        countly.views().pauseViewWithID(viewId)

        countly.sessions().updateSession()
        countly.sessions().beginSession()
        countly.sessions().beginSession()

        assertEquals(1, healthCode(countly, "w701"))
        assertEquals(1, healthCode(countly, "w750"))
        assertEquals(1, healthCode(countly, "w722"))
        assertEquals(1, healthCode(countly, "w720"))
        assertEquals(1, healthCode(countly, "w721"))
        assertEquals(1, healthCode(countly, "w710"))
        assertEquals(1, healthCode(countly, "w730"))
        assertEquals(1, healthCode(countly, "w731"))
        assertEquals(2, healthCode(countly, "w760"))
        assertEquals(0L, counter.countLogError, "these are warnings, not errors")
        countly.halt()
    }

    /** A call made before init is reported as w101 once the instance starts, and an internal limit below 1 as w121. */
    @Test
    fun logCodes_callsBeforeInitAndInvalidLimitsAreReported() = runCountlyTest {
        val countly = Countly()
        assertFailsWith<IllegalStateException> { countly.requestQueue() }

        val config = config()
        config.sdkInternalLimits.setMaxKeyLength(0)
        countly.init(config)

        assertEquals(1, healthCode(countly, "w101"))
        assertEquals(1, healthCode(countly, "w121"))
        countly.halt()
    }

    /** The counters follow the consent of the instance: a feature's method usage counts only while it has consent. */
    @Test
    fun counters_followTheConsentOfTheInstance() = runCountlyTest {
        val config = config().setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.events))
        val countly = Countly().init(config)
        val counter = countly.moduleHealthCheck!!.hCounter!!

        counter.recordUsage("events", "record")
        counter.recordUsage("views", "start")

        val usage = counter.snapshot().getJSONObject("fu")
        assertEquals(1, usage.getJSONObject("events").getInt("record"))
        assertFalse(usage.has("views"), usage.toString())
        countly.halt()
    }

    /**
     * While consent is required, the health check carries the app version only with the metrics consent. The health
     * check itself needs no consent.
     */
    @Test
    fun metrics_needTheMetricsConsent() = runCountlyTest {
        val withoutConsent = Countly().init(config().setRequiresConsent(true))
        runCurrent()
        assertFalse(healthChecks().single().params.containsKey("metrics"))
        withoutConsent.halt()

        val withConsent = Countly().init(config().setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.metrics)))
        runCurrent()
        assertEquals(2, healthChecks().size)
        assertTrue(healthChecks().last().params.containsKey("metrics"))
        withConsent.halt()
    }

    /** A log code recorded while the instance is stopped is counted by the next run's health check. */
    @Test
    fun logCodeWhileStopped_reachesTheNextRunsHealthCheck() = runCountlyTest {
        val config = config()
        val countly = Countly().init(config)
        runCurrent()
        countly.stop()

        countly.L.trackLogCode("w999")
        countly.init(config)

        assertEquals(1, healthCode(countly, "w999"))
        countly.halt()
    }
}
