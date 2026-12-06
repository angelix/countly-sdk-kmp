// Scenario tests for sessions: a fixed flow of manual session calls, or of foreground and background changes with
// device ID changes in between, run under each combination of manual or automatic sessions and required or given
// consent, and the requests each leaves in the queue. Ported from the Countly Android SDK's scSE_SessionsTests with a
// test clock in place of sleeps. The platform the tests run on reports no orientation, so no orientation event goes
// out with a session, and the request indexes are upstream's less those events.
//
// Init options:
// M:Manual Sessions enabled
// A:Automatic sessions enabled
// CR:Consent Required
// CNR:Consent not Required
// CG:Session Consent given
// CNG:Session Consent not given
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionBeginRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionConsentRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionEndRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionUpdateRequest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class scSE_SessionsTests {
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

    /**
     * In the configuration below configs are given:
     * Manual Session is enabled
     * Consent is required
     * Session consent is given
     * --- Scenario Flow ---
     * endSession();
     * endSession();
     * updateSession();
     * updateSession();
     * wait (seconds: 2);
     * beginSession();
     * wait (seconds: 2);
     * beginSession();
     * updateSession();
     * wait(seconds: 2);
     * updateSession();
     * wait(seconds: 2));
     * endSession();
     * wait(seconds: 2));
     * endSession();
     * updateSession();
     * updateSession();
     * -- Expected Requests --
     * Check request queue and verify in this order:
     * 1. 5 reqs only
     * 2. 1 consent status req
     * 3. 1 begin session req
     * 4. 2 session update reqs with duration 2 seconds
     * 5. 1 end session req with duration 2 secs
     */
    @Test
    fun SE_200_CR_CG_M() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setRequiresConsent(true)
            setConsentEnabled(arrayOf("sessions"))
        }

        flowManualSessions(countly)

        assertEquals(6, TestUtils.getCurrentRQ(countly).size)
        validateSessionConsentRequest(countly, 0, true)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        validateSessionBeginRequest(countly, 2)
        validateSessionUpdateRequest(countly, 3, 2)
        validateSessionUpdateRequest(countly, 4, 2)
        validateSessionEndRequest(countly, 5, 2)
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Manual Session is enabled
     * Consent is not required
     * --- Scenario Flow ---
     * Same flow as 200_CR_CG_M
     * --- Expected Requests ---
     * Same results as 200_CR_CG_M except:
     * 1. 4 reqs instead of 5 (no consent status req)
     */
    @Test
    fun SE_201_CNR_M() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setRequiresConsent(false)
        }

        flowManualSessions(countly)

        assertEquals(4, TestUtils.getCurrentRQ(countly).size)
        validateSessionBeginRequest(countly, 0)
        validateSessionUpdateRequest(countly, 1, 2)
        validateSessionUpdateRequest(countly, 2, 2)
        validateSessionEndRequest(countly, 3, 2)
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Manual Session is enabled
     * Consent is required
     * Session consent is not given
     * --- Scenario Flow ---
     * Same flow as 200_CR_CG_M
     * --- Expected Requests ---
     * Same as 200_CR_CG_M except:
     * 1. No requests generated
     */
    @Test
    fun SE_202_CR_CNG_M() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setRequiresConsent(true)
        }

        flowManualSessions(countly)

        assertEquals(2, TestUtils.getCurrentRQ(countly).size)
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Manual Session is enabled
     * Consent is required
     * Session consent is given
     * --- Scenario Flow ---
     * endSession();
     * updateSession();
     * updateSession();
     * wait (seconds: 2);
     * deviceID - changeWithMerge('newID');
     * beginSession();
     * wait (seconds:2);
     * endSession();
     * deviceID - changeWithoutMerge('newID_2');
     * beginSession();
     * endSession();
     * --- Expected Requests ---
     * Check request queue and verify:
     * 1. consent status req (session consent given)
     * 2. begin session req
     * 3. end session req 2 seconds
     * 4. consent status req (session consent not given)
     */
    @Test
    fun SE_203_CR_CG_M_id_change() = runCountlyTest {
        val countly = initCountly {
            enableManualSessionControl()
            setRequiresConsent(true)
            setConsentEnabled(arrayOf("sessions"))
        }

        countly.sessions().endSession()
        countly.sessions().updateSession()
        countly.sessions().updateSession()

        clock.advanceBy(2000)

        countly.deviceId().changeWithMerge("newID")
        countly.sessions().beginSession()

        clock.advanceBy(2000)

        countly.sessions().endSession()

        countly.deviceId().changeWithoutMerge("newID_2")
        countly.sessions().beginSession()
        countly.sessions().endSession()

        assertEquals(5, TestUtils.getCurrentRQ(countly).size)
        validateSessionConsentRequest(countly, 0, true)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        validateMergeRequest(countly, 2, "newID", TestUtils.commonDeviceId)
        validateSessionBeginRequest(countly, 3, "newID")
        validateSessionEndRequest(countly, 4, 2, "newID")
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Consent is not required
     * --- Scenario Flow ---
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * changeIDwithMerge('newID');
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * --- Expected Requests ---
     * Check request queue and verify:
     */
    @Test
    fun SE_204_CNR_A_id_change() = runCountlyTest {
        val countly = initCountly()

        flowAutomaticSessions(countly)

        assertEquals(12, TestUtils.getCurrentRQ(countly).size)
        validateSessionBeginRequest(countly, 0)
        validateMergeRequest(countly, 1, "newID", TestUtils.commonDeviceId)
        validateSessionEndRequest(countly, 2, 2, "newID")

        validateSessionBeginRequest(countly, 3, "newID_2")
        validateMergeRequest(countly, 4, "newID", "newID_2")
        validateSessionEndRequest(countly, 5, 2, "newID")

        validateSessionBeginRequest(countly, 6, "newID_2")
        validateSessionEndRequest(countly, 7, 1, "newID_2")

        validateSessionBeginRequest(countly, 8, "newID_2")
        validateMergeRequest(countly, 9, "newID", "newID_2")
        validateSessionEndRequest(countly, 10, null, "newID")
        validateSessionBeginRequest(countly, 11, "newID")
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Consent is required
     * Session consent is given
     * --- Scenario Flow ---
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * changeIDwithMerge('newID');
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * --- Expected Requests ---
     * Check request queue and verify:
     * 1. too lazy to calculate just let us know and let's verify together
     */
    @Test
    fun SE_205_CR_CG_A_id_change() = runCountlyTest {
        val countly = initCountly {
            setRequiresConsent(true)
            setConsentEnabled(arrayOf("sessions"))
        }

        flowAutomaticSessions(countly)

        assertEquals(7, TestUtils.getCurrentRQ(countly).size)
        validateSessionConsentRequest(countly, 0, true)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        validateSessionBeginRequest(countly, 2)
        validateMergeRequest(countly, 3, "newID", TestUtils.commonDeviceId)
        validateSessionEndRequest(countly, 4, 2, "newID")
        validateMergeRequest(countly, 5, "newID", "newID_2")
        validateMergeRequest(countly, 6, "newID", "newID_2")
        countly.halt()
    }

    /**
     * In the configuration below configs are given:
     * Consent is required
     * Session consent is not given
     * --- Scenario Flow ---
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * changeIDwithMerge('newID');
     * wait (seconds: 1);
     * changeIDwithoutMerge('newID_2');
     * wait (seconds: 1);
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * changeIDwithMerge('newID');
     * *go to background*
     * wait (seconds: 1);
     * *back to foreground*
     * --- Expected Requests ---
     * Check request queue and verify:
     * 1. too lazy to calculate just let us know and lets verify together
     */
    @Test
    fun SE_206_CR_CNG_A_id_change() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        flowAutomaticSessions(countly)

        assertEquals(5, TestUtils.getCurrentRQ(countly).size)
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        validateMergeRequest(countly, 2, "newID", TestUtils.commonDeviceId)
        validateMergeRequest(countly, 3, "newID", "newID_2")
        validateMergeRequest(countly, 4, "newID", "newID_2")
        countly.halt()
    }

    private fun flowManualSessions(countly: Countly) {
        countly.sessions().endSession()
        countly.sessions().endSession()
        countly.sessions().updateSession()
        countly.sessions().updateSession()

        clock.advanceBy(2000)
        countly.sessions().beginSession()
        clock.advanceBy(2000)
        countly.sessions().beginSession()
        countly.sessions().updateSession()
        clock.advanceBy(2000)
        countly.sessions().updateSession()
        clock.advanceBy(2000)
        countly.sessions().endSession()
        clock.advanceBy(2000)
        countly.sessions().endSession()
        countly.sessions().updateSession()
        countly.sessions().updateSession()
    }

    /** The automatic sessions flow; it leaves the app in the foreground. */
    private fun flowAutomaticSessions(countly: Countly) {
        countly.dispatchScreenStarted(screen)

        clock.advanceBy(1000)
        countly.deviceId().changeWithMerge("newID")
        clock.advanceBy(1000)
        countly.deviceId().changeWithoutMerge("newID_2")
        clock.advanceBy(1000)
        countly.deviceId().changeWithMerge("newID")
        clock.advanceBy(1000)
        countly.deviceId().changeWithoutMerge("newID_2")
        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)

        clock.advanceBy(1000)

        countly.dispatchScreenStarted(screen)

        countly.deviceId().changeWithMerge("newID")
        countly.dispatchScreenStopped(screen)
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(screen)
    }

    /** Checks that request [idx] of [countly]'s queue merges [oldDeviceId] into [deviceId]. */
    private fun validateMergeRequest(countly: Countly, idx: Int, deviceId: String, oldDeviceId: String) {
        val request = TestUtils.getCurrentRQ(countly)[idx]
        TestUtils.validateRequiredParams(request, deviceId)
        assertEquals(oldDeviceId, request["old_device_id"])
    }
}
