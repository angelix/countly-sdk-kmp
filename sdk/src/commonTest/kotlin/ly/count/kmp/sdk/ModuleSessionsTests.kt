// Tests for sessions: beginning, updating and ending them by hand with manual session control or with the app's
// foreground with automatic session tracking, the consent they need, the session timer and hybrid mode, the calls that
// are ignored and the codes and usage they count, and what stop and halt do to a running session. Ported from the
// Countly Android SDK's ModuleSessionsTests with a test clock in place of sleeps. The platform the tests run on reports
// no orientation, so no orientation event goes out with a session, and the request indexes are upstream's less those
// events. The companion's
// checks of session requests are shared with the other tests of sessions.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleSessionsTests {
    private val clock = TestClock(1_700_000_000_000L)
    private val screen = AppScreen("ly.count.kmp.sdk.Activity2", "Activity2")

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** An instance from the base config, changed by [configure], with the test clock in use. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler)
        config.configure()
        return Countly().init(config)
    }

    private fun requestCount(countly: Countly): Int = TestUtils.getCurrentRQ(countly).size

    @Test
    fun manualSessionBegin() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()

        validateSessionBeginRequest(countly, 0)
        countly.halt()
    }

    @Test
    fun manualSessionBeginUpdateEnd() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        assertEquals(0, requestCount(countly))
        countly.sessions().beginSession()
        validateSessionBeginRequest(countly, 0)

        clock.advanceBy(1000)
        countly.sessions().updateSession()
        validateSessionUpdateRequest(countly, 1, 1)

        clock.advanceBy(2000)
        countly.sessions().endSession()
        validateSessionEndRequest(countly, 2, 2)
        countly.halt()
    }

    @Test
    fun manualSessionBeginUpdateEndManualDisabled() = runCountlyTest {
        val countly = initCountly()

        assertEquals(0, requestCount(countly))

        countly.sessions().beginSession()

        assertEquals(0, requestCount(countly))

        clock.advanceBy(1000)
        countly.sessions().updateSession()
        assertEquals(0, requestCount(countly))

        clock.advanceBy(2000)
        countly.sessions().endSession()

        assertEquals(0, requestCount(countly))
        countly.halt()
    }

    @Test
    fun automaticSessionBeginEndWithManualEnabled() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        assertEquals(0, requestCount(countly))
        countly.dispatchScreenStarted(screen)
        assertEquals(0, requestCount(countly))

        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)

        assertEquals(0, requestCount(countly))
        countly.halt()
    }

    @Test
    fun automaticSessionBeginEndWithManualDisabled() = runCountlyTest {
        val countly = initCountly()

        assertEquals(0, requestCount(countly))
        countly.dispatchScreenStarted(screen)
        validateSessionBeginRequest(countly, 0)

        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)

        validateSessionEndRequest(countly, 1, 1)
        countly.halt()
    }

    /** No session related requests should be done when no session consent is given */
    @Test
    fun consentNotGivenNothingHappens() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        assertEquals(2, requestCount(countly))
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)

        countly.dispatchScreenStarted(screen)
        countly.dispatchScreenStopped(screen)

        assertEquals(2, requestCount(countly))
        countly.sessions().beginSession()
        assertEquals(2, requestCount(countly))
        countly.sessions().updateSession()
        assertEquals(2, requestCount(countly))
        countly.sessions().endSession()

        assertEquals(2, requestCount(countly))
        countly.halt()
    }

    /**
     * Validating manual session flow
     * a session hasn't been begun and we are trying to stop it or call update
     * No session requests should be recorded
     */
    @Test
    fun manualSessionsNoUpdateStopWithoutBegin() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        assertEquals(0, requestCount(countly)) // validate that no requests have been recorded

        countly.sessions().updateSession()
        assertEquals(0, requestCount(countly))

        countly.sessions().endSession()
        assertEquals(0, requestCount(countly))
        countly.halt()
    }

    /**
     * Validating manual session flow
     * If a session has been started, starting another session should do nothing
     * Only a single begin session request should be recorded
     */
    @Test
    fun manualSessionsNoReactionStartingSessionAgain() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        assertEquals(0, requestCount(countly))

        countly.sessions().beginSession()

        validateSessionBeginRequest(countly, 0)
        countly.sessions().beginSession()

        assertEquals(1, requestCount(countly))
        countly.halt()
    }

    /**
     * With automatic sessions in the foreground, giving the sessions consent begins a session before the consent
     * request goes out, and removing it ends the session, though the consent is already gone.
     */
    @Test
    fun sessionBeginEndConsentChanges() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }
        countly.dispatchScreenStarted(screen)

        assertEquals(2, requestCount(countly))
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)

        countly.sessions().beginSession()
        assertEquals(2, requestCount(countly))

        countly.sessions().endSession()
        assertEquals(2, requestCount(countly))

        countly.sessions().endSession()
        assertEquals(2, requestCount(countly))

        countly.consent().giveConsent(arrayOf("sessions"))
        assertEquals(4, requestCount(countly))

        validateSessionBeginRequest(countly, 2)

        validateSessionConsentRequest(countly, 3, true)

        countly.sessions().beginSession()
        assertEquals(4, requestCount(countly))

        countly.sessions().endSession()
        assertEquals(4, requestCount(countly))

        clock.advanceBy(1000)

        countly.consent().removeConsent(arrayOf("sessions"))

        assertEquals(6, requestCount(countly))

        validateSessionEndRequest(countly, 4, 1)

        validateSessionConsentRequest(countly, 5, false)
        countly.halt()
    }

    /** Giving the sessions consent while the app is in the background begins no session; the next start does. */
    @Test
    fun consentGivenInTheBackground_beginsWithTheNextStart() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        countly.consent().giveConsent(arrayOf("sessions"))
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        countly.dispatchScreenStarted(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        validateSessionBeginRequest(countly, 3)
        countly.halt()
    }

    /** The duration is rounded to the nearest second, and each request sends only the time since the one before. */
    @Test
    fun duration_isRoundedAndSentOnce() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()

        clock.advanceBy(1499)
        countly.sessions().updateSession()
        clock.advanceBy(1501)
        countly.sessions().updateSession()
        clock.advanceBy(500)
        countly.sessions().endSession()

        validateSessionUpdateRequest(countly, 1, 1)
        validateSessionUpdateRequest(countly, 2, 2)
        validateSessionEndRequest(countly, 3, 1)
        countly.halt()
    }

    /** An update with no whole second to send goes out as nothing, and an end without one carries no duration. */
    @Test
    fun noTimePassed_sendsNoUpdateAndAnEndWithoutDuration() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()

        countly.sessions().updateSession()
        countly.sessions().endSession()

        assertEquals(2, requestCount(countly))
        validateSessionEndRequest(countly, 1, null)
        assertNull(TestUtils.getCurrentRQ(countly)[1]["session_duration"])
        countly.halt()
    }

    /** The begin request carries the device metrics, with the developer's metric override applied. */
    @Test
    fun beginSession_carriesTheMetricsWithTheOverride() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setMetricOverride(mapOf("_os" to "custom_os", "custom_metric" to "value"))
        }
        countly.sessions().beginSession()

        val metrics = ly.count.kmp.sdk.internal.json.JSONObject(TestUtils.getCurrentRQ(countly)[0].getValue("metrics"))
        assertEquals("custom_os", metrics.getString("_os"))
        assertEquals("value", metrics.getString("custom_metric"))
        countly.halt()
    }

    /** With automatic sessions, the timer updates the session while the app is in the foreground, and only then. */
    @Test
    fun timer_updatesTheAutomaticSessionInTheForeground() = runCountlyTest {
        val countly = initCountly()
        countly.dispatchScreenStarted(screen)

        clock.advanceBy(60_000)
        countly.onTimer()
        validateSessionUpdateRequest(countly, 1, 60)

        countly.dispatchScreenStopped(screen)
        validateSessionEndRequest(countly, 2, 0)
        clock.advanceBy(60_000)
        countly.onTimer()

        assertEquals(3, TestUtils.getCurrentRQ(countly, "session").size)
        countly.halt()
    }

    /** With manual sessions the timer sends no update, unless hybrid mode leaves the updates to the SDK. */
    @Test
    fun timer_updatesAManualSessionOnlyInHybridMode() = runCountlyTest {
        val manual = initCountly { enableManualSessionControl() }
        manual.sessions().beginSession()
        clock.advanceBy(60_000)
        manual.onTimer()
        assertEquals(1, TestUtils.getCurrentRQ(manual, "session").size)
        manual.halt()

        val hybrid = initCountly {
            enableManualSessionControl()
            enableManualSessionControlHybridMode()
        }
        hybrid.onTimer()
        assertEquals(0, TestUtils.getCurrentRQ(hybrid, "session").size) // no session is running
        hybrid.sessions().beginSession()
        clock.advanceBy(60_000)
        hybrid.onTimer()
        validateSessionUpdateRequest(hybrid, 1, 60)
        hybrid.halt()
    }

    /**
     * In hybrid mode the SDK sends the updates, so the app's updateSession is ignored and counted as w740, while the
     * app still begins and ends the session.
     */
    @Test
    fun hybridMode_ignoresTheAppsUpdate() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            enableManualSessionControlHybridMode()
        }
        countly.sessions().beginSession()
        clock.advanceBy(2000)

        countly.sessions().updateSession()
        assertEquals(1, requestCount(countly))
        assertEquals(1, TestUtils.logCode(countly, "w740"))

        countly.sessions().endSession()
        validateSessionEndRequest(countly, 1, 2)
        countly.halt()
    }

    /** With session updates disabled no update goes out, by the timer or the app; the end carries the whole duration. */
    @Test
    fun disabledUpdates_sendNoUpdateAndTheEndCarriesTheWholeDuration() = runCountlyTest {
        val countly = initCountly { setDisableUpdateSessionRequests(true) }
        countly.dispatchScreenStarted(screen)

        clock.advanceBy(60_000)
        countly.onTimer()
        clock.advanceBy(5_000)
        countly.dispatchScreenStopped(screen)

        assertEquals(2, requestCount(countly))
        validateSessionEndRequest(countly, 1, 65)
        countly.halt()
    }

    /**
     * A manual call that is out of order is ignored and counted as w760: a begin while a session runs, an update or
     * an end while none does. Without the sessions consent the calls are ignored without a code.
     */
    @Test
    fun manualCallsOutOfOrder_countW760() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        countly.sessions().updateSession()
        countly.sessions().endSession()
        countly.sessions().beginSession()
        countly.sessions().beginSession()

        assertEquals(3, TestUtils.logCode(countly, "w760"))
        countly.halt()

        val withoutConsent = initCountly {
            enableManualSessionControl()
            setRequiresConsent(true)
        }
        withoutConsent.sessions().updateSession()
        withoutConsent.sessions().endSession()
        withoutConsent.sessions().beginSession()
        withoutConsent.sessions().beginSession()

        assertEquals(0, TestUtils.logCode(withoutConsent, "w760"))
        withoutConsent.halt()
    }

    /**
     * The app's calls count as "begin", "update" and "end", ignored or not; the SDK's own begin, update and end count
     * as "begin:a", "update:a" and "end:a".
     */
    @Test
    fun usage_separatesTheAppsCallsFromTheSdks() = runCountlyTest {
        val manual = initCountly { enableManualSessionControl() }
        manual.sessions().beginSession()
        manual.sessions().beginSession()
        manual.sessions().updateSession()
        manual.sessions().endSession()

        assertEquals(2, TestUtils.usage(manual, "sessions", "begin"))
        assertEquals(1, TestUtils.usage(manual, "sessions", "update"))
        assertEquals(1, TestUtils.usage(manual, "sessions", "end"))
        assertEquals(0, TestUtils.usage(manual, "sessions", "begin:a"))
        assertEquals(0, TestUtils.usage(manual, "sessions", "update:a"))
        assertEquals(0, TestUtils.usage(manual, "sessions", "end:a"))
        manual.halt()

        val automatic = initCountly()
        automatic.dispatchScreenStarted(screen)
        clock.advanceBy(60_000)
        automatic.onTimer()
        automatic.dispatchScreenStopped(screen)

        assertEquals(1, TestUtils.usage(automatic, "sessions", "begin:a"))
        assertEquals(1, TestUtils.usage(automatic, "sessions", "update:a"))
        assertEquals(1, TestUtils.usage(automatic, "sessions", "end:a"))
        assertEquals(0, TestUtils.usage(automatic, "sessions", "begin"))
        automatic.halt()
    }

    /** Ending a session sends the queued events first, so they go out before the end request. */
    @Test
    fun endSession_sendsTheQueuedEventsBeforeTheEnd() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()
        countly.events().recordEvent("in_session")

        countly.sessions().endSession()

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(3, rq.size)
        assertTrue(rq[1].getValue("events").contains("in_session"))
        validateSessionEndRequest(countly, 2, null)
        countly.halt()
    }

    /** With automatic sessions, moving between screens keeps the session: it ends when the last screen stops. */
    @Test
    fun automaticSession_endsWithTheLastScreen() = runCountlyTest {
        val countly = initCountly()
        val other = AppScreen("ly.count.kmp.sdk.Activity3", "Activity3")
        countly.dispatchScreenStarted(screen)
        countly.dispatchScreenStarted(other)

        countly.dispatchScreenStopped(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(1, requestCount(countly))

        countly.dispatchScreenStopped(other)
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        validateSessionEndRequest(countly, 1, null)
        countly.halt()
    }

    /** A device ID change without merge in the background begins no session; the next start begins one for the new ID. */
    @Test
    fun changeWithoutMerge_inTheBackground_beginsWithTheNextStart() = runCountlyTest {
        val countly = initCountly()

        countly.deviceId().changeWithoutMerge("newID")
        assertEquals(0, requestCount(countly))

        countly.dispatchScreenStarted(screen)
        validateSessionBeginRequest(countly, 0, "newID")
        countly.halt()
    }

    /**
     * With manual sessions a device ID change without merge leaves the sessions to the app, in the foreground too:
     * the SDK neither ends the running session nor begins one for the new ID.
     */
    @Test
    fun changeWithoutMerge_leavesManualSessionsToTheApp() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.dispatchScreenStarted(screen)
        countly.sessions().beginSession()

        countly.deviceId().changeWithoutMerge("newID")
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(1, requestCount(countly))

        countly.sessions().endSession()
        countly.deviceId().changeWithoutMerge("newID_2")
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(2, requestCount(countly))
        validateSessionEndRequest(countly, 1, null, "newID")
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** With manual sessions, giving the sessions consent in the foreground begins no session. */
    @Test
    fun consentGiven_withManualSessions_beginsNone() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setRequiresConsent(true)
        }
        countly.dispatchScreenStarted(screen)

        countly.consent().giveConsent(arrayOf("sessions"))

        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(0, TestUtils.getCurrentRQ(countly, "begin_session").size)
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** Removing the consent of another feature leaves the running session as it is. */
    @Test
    fun consentOfAnotherFeatureRemoved_keepsTheSession() = runCountlyTest {
        val countly = initCountly {
            setRequiresConsent(true)
            setConsentEnabled(arrayOf("sessions", "events"))
        }
        countly.dispatchScreenStarted(screen)

        countly.consent().removeConsent(arrayOf("events"))

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(0, TestUtils.getCurrentRQ(countly, "end_session").size)
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** With automatic session tracking the app's begin, update and end are ignored, each counted as w740. */
    @Test
    fun manualCalls_withAutomaticTracking_areIgnored() = runCountlyTest {
        val countly = initCountly()
        countly.dispatchScreenStarted(screen)
        clock.advanceBy(2000)

        countly.sessions().beginSession()
        countly.sessions().updateSession()
        countly.sessions().endSession()

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(1, requestCount(countly))
        assertEquals(3, TestUtils.logCode(countly, "w740"))
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** With manual sessions the app's session outlives the background: only the app ends it. */
    @Test
    fun manualSession_outlivesTheBackground() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.dispatchScreenStarted(screen)
        countly.sessions().beginSession()

        countly.dispatchScreenStopped(screen)

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(1, requestCount(countly))
        countly.halt()
    }

    /** Stopping the instance ends the running session, so the next init does not begin a second one with no end. */
    @Test
    fun stop_endsTheRunningSession() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()
        clock.advanceBy(3000)

        countly.stop()

        validateSessionEndRequest(countly, 1, 3)
    }

    /** In explicit storage mode stopping writes the caches after the session ends, so the stored queue keeps the end. */
    @Test
    fun stop_inExplicitStorageMode_storesTheSessionEnd() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            enableExplicitStorageMode()
        }
        countly.sessions().beginSession()

        countly.stop()

        val stored = CountlyStore(countly.config!!.storageOverride!!, ModuleLog()).getRequests()
        assertEquals(2, stored.size)
        assertEquals("1", TestUtils.requestParams(stored[1])["end_session"])
    }

    /** Halt forgets the running session without ending it: the stored data, the begin included, is cleared anyway. */
    @Test
    fun halt_forgetsTheRunningSession() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        countly.sessions().beginSession()
        val module = countly.moduleSessions!!

        countly.halt()

        assertFalse(module.sessionIsRunning())
        assertEquals(0L, module.prevSessionDurationStartTime)
        assertNull(countly.moduleSessions)
        assertEquals(0, requestCount(countly))
    }

    /**
     * A teardown on another thread can null a sibling module while a stop is under way. A missing sibling must skip
     * only its own step: the session still ends, and only the flush of the events, which needs the request queue
     * module, is lost. Ported from the Countly Android SDK's ModuleLifecycleDispatchTests, which nulls the views module.
     */
    @Test
    fun aLifecycleStopWithANulledSiblingModuleDoesNotThrow() = runCountlyTest {
        val countly = initCountly()
        countly.dispatchScreenStarted(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning(), "a session must be running for this to exercise endSessionInternal")
        countly.events().recordEvent("pending")
        val log = LogRecorder()
        countly.L.SetListener(log)

        // the interleaving: teardown has nulled the module field while this dispatch is in flight
        countly.moduleRequestQueue = null
        countly.dispatchScreenStopped(screen)

        validateSessionEndRequest(countly, 1, null)
        assertEquals(1, countly.countlyStore!!.getEventQueueSize())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleSessions] endSessionInternal, the request queue module is gone, not flushing events"))
        countly.halt()
    }

    /**
     * With the views module nulled by a teardown on another thread, a stop still ends the session: only the reset of
     * the first view flag, which needs the views module, is lost. The event path reads the views module for the view
     * names, so it records events without it. Ported from the Countly Android SDK's ModuleLifecycleDispatchTests.
     */
    @Test
    fun aLifecycleStopWithTheViewsModuleNulledStillEndsTheSession() = runCountlyTest {
        val countly = initCountly { experimental.enablePreviousNameRecording() }
        countly.dispatchScreenStarted(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning(), "a session must be running for this to exercise endSessionInternal")
        val log = LogRecorder()
        countly.L.SetListener(log)

        // the interleaving: teardown has nulled the module field while this dispatch is in flight
        countly.moduleViews = null
        countly.dispatchScreenStopped(screen)

        validateSessionEndRequest(countly, 1, null)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleSessions] endSessionInternal, the views module is gone, not resetting the first view flag"))

        // the event path reads _cly.moduleViews for the view names, so it needs the same treatment
        countly.moduleEvents!!.recordEventInternal("someKey", null, 1, 0.0, 0.0, null, null)
        val event = countly.countlyStore!!.getEventList().single()
        assertEquals<Map<String, Any>?>(mapOf("cly_cvn" to "", "cly_pen" to ""), event.segmentation)
        countly.halt()
    }

    /**
     * With the location module nulled by a teardown on another thread, a session still begins, without the location
     * the module held.
     */
    @Test
    fun beginSession_withTheLocationModuleNulled_beginsWithoutALocation() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl().setLocation("CC", "city", "gps", "ip") }
        val log = LogRecorder()
        countly.L.SetListener(log)

        // the interleaving: teardown has nulled the module field while this call is in flight
        countly.moduleLocation = null
        countly.sessions().beginSession()

        val begin = TestUtils.getCurrentRQ(countly).single()
        assertEquals("1", begin["begin_session"])
        assertEquals(emptySet<String>(), begin.keys.intersect(setOf("country_code", "city", "location", "ip")))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleSessions] beginSessionInternal, the location module is gone, beginning the session without location information"))
        countly.halt()
    }

    /** Before init the sessions are not reachable: upstream's warning is logged and the call throws. */
    @Test
    fun sessions_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val error = assertFailsWith<IllegalStateException> { countly.sessions() }

        assertEquals("Countly.sharedInstance().init must be called before accessing sessions", error.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing sessions"))
    }

    internal companion object {
        /** Checks that request [idx] of [countly]'s queue is a consent request where only sessions has [consentForSession]. */
        fun validateSessionConsentRequest(countly: Countly, idx: Int, consentForSession: Boolean, deviceId: String = TestUtils.commonDeviceId) {
            val request = TestUtils.getCurrentRQ(countly)[idx]
            TestUtils.validateRequiredParams(request, deviceId)
            val expected = ModuleConsent.validFeatureNames.associateWith { it == Countly.CountlyFeatureNames.sessions && consentForSession }
            assertEquals(expected, TestUtils.consentOf(request))
        }

        /** Checks that request [idx] of [countly]'s queue begins a session for [deviceId]. */
        fun validateSessionBeginRequest(countly: Countly, idx: Int, deviceId: String = TestUtils.commonDeviceId) {
            val request = TestUtils.getCurrentRQ(countly)[idx]
            TestUtils.validateRequiredParams(request, deviceId)
            assertEquals("1", request["begin_session"])
        }

        /** Checks that request [idx] of [countly]'s queue ends a session for [deviceId], with [duration] when given. */
        fun validateSessionEndRequest(countly: Countly, idx: Int, duration: Int?, deviceId: String = TestUtils.commonDeviceId) {
            val request = validateSessionUpdateRequest(countly, idx, duration, deviceId)
            assertEquals("1", request["end_session"])
        }

        /**
         * Checks that request [idx] of [countly]'s queue carries the session of [deviceId], with [duration] when it
         * is given and above 0; a duration of 0 is checked as absent, as the request then carries none.
         */
        fun validateSessionUpdateRequest(countly: Countly, idx: Int, duration: Int?, deviceId: String = TestUtils.commonDeviceId): Map<String, String> {
            val request = TestUtils.getCurrentRQ(countly)[idx]

            TestUtils.validateRequiredParams(request, deviceId)
            if (duration != null) {
                assertEquals(if (duration > 0) duration.toString() else null, request["session_duration"])
            }

            return request
        }
    }
}
