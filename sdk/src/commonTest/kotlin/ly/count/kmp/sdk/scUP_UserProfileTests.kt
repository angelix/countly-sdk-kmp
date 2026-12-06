// Scenario tests for user profiles: user properties set between events, session calls and device ID changes, under
// manual or automatic sessions and required, given or missing consent, and the requests each flow leaves in the queue.
// Pending properties are saved before an event is recorded, with each session call, on the timer's tick and before a
// device ID change without merge, and setting a property packs the events recorded before it. Ported from the Countly
// Android SDK's scUP_UserProfileTests, with the session duration scenario of its DeviceIdTests, with a test clock in
// place of sleeps and the timer's tick called directly. The platform the tests run on reports no orientation, so no
// orientation event goes out with a session, and some request indexes are upstream's less those events.
//
// Init options:
// M:Manual Sessions enabled
// A:Automatic sessions enabled
// CR:Consent Required
// CNR:Consent not Required
// CG:Consent given (All)
// CNG:Consent not given (All)
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionBeginRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionConsentRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionEndRequest
import ly.count.kmp.sdk.ModuleSessionsTests.Companion.validateSessionUpdateRequest
import ly.count.kmp.sdk.ModuleUserProfileTests.Companion.json
import ly.count.kmp.sdk.ModuleUserProfileTests.Companion.validateUserProfileRequest
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class scUP_UserProfileTests {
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
     * Related user properties should be saved before event recordings
     * call order, begin session, user property with "dark_mode", event, user property with "light_mode", end session
     * Manual sessions are enabled
     * generated request order begin_session + first user property request + 3 events + user property request with light_mode + end_session
     */
    @Test
    fun eventSaveScenario_manualSessions() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }
        TestUtils.assertQueueSizes(0, 0, countly)

        countly.sessions().beginSession()
        TestUtils.assertQueueSizes(1, 0, countly) // begin session request
        countly.userProfile().setProperty("theme", "dark_mode")

        countly.events().recordEvent("test_event1")
        TestUtils.assertQueueSizes(2, 1, countly) // begin session request + user property request with dark_mode
        countly.events().recordEvent("test_event2")
        countly.events().recordEvent("test_event3")

        countly.userProfile().setProperty("theme", "light_mode")
        TestUtils.assertQueueSizes(3, 0, countly) // setting the property packs the events recorded before it

        countly.sessions().endSession()
        // begin_session + first user property request + 3 events + user property request with light_mode + end_session
        validateUserProfileRequest(countly, 1, 5, TestUtils.map(), TestUtils.map("theme", "dark_mode"))
        validateUserProfileRequest(countly, 3, 5, TestUtils.map(), TestUtils.map("theme", "light_mode"))
        countly.halt()
    }

    /**
     * Related user properties should be saved before event recordings
     * call order, user property with "dark_mode", event, user property with "light_mode"
     * No session is running
     * generated request order first user property request + 3 events + user property request with light_mode
     */
    @Test
    fun eventSaveScenario_onTimer() = runCountlyTest {
        val countly = initCountly { setUpdateSessionTimerDelay(2).setTrackOrientationChanges(false) }

        TestUtils.assertQueueSizes(0, 0, countly) // no begin session because the app is not in the foreground

        countly.userProfile().setProperty("theme", "dark_mode")

        countly.events().recordEvent("test_event1")
        TestUtils.assertQueueSizes(1, 1, countly) // user property request with dark_mode
        countly.events().recordEvent("test_event2")
        countly.events().recordEvent("test_event3")

        countly.userProfile().setProperty("theme", "light_mode")
        TestUtils.assertQueueSizes(2, 0, countly) // setting the property packs the events recorded before it

        clock.advanceBy(2000)
        countly.onTimer()

        // first user property request + 3 events + user property request with light_mode
        validateUserProfileRequest(countly, 0, 3, TestUtils.map(), TestUtils.map("theme", "dark_mode"))
        validateUserProfileRequest(countly, 2, 3, TestUtils.map(), TestUtils.map("theme", "light_mode"))
        countly.halt()
    }

    /**
     * Related user properties should be saved before event recordings
     * call order, user property with "dark_mode", event, user property with "light_mode", device ID change without merge
     * generated request order first user property request + 3 events + user property request with light_mode
     * No session begins with the new ID, as the app is not in the foreground
     */
    @Test
    fun eventSaveScenario_changeDeviceIDWithoutMerge() = runCountlyTest {
        val countly = initCountly()

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.userProfile().setProperty("theme", "dark_mode")

        countly.events().recordEvent("test_event1")
        TestUtils.assertQueueSizes(1, 1, countly) // user property request with dark_mode
        countly.events().recordEvent("test_event2")
        countly.events().recordEvent("test_event3")

        countly.userProfile().setProperty("theme", "light_mode")
        TestUtils.assertQueueSizes(2, 0, countly) // setting the property packs the events recorded before it

        countly.deviceId().changeWithoutMerge("new_device_id")

        // first user property request + 3 events + user property request with light_mode, under the old device ID
        validateUserProfileRequest(countly, 0, 3, TestUtils.map(), TestUtils.map("theme", "dark_mode"))
        validateUserProfileRequest(countly, 2, 3, TestUtils.map(), TestUtils.map("theme", "light_mode"))
        countly.halt()
    }

    /**
     * Related user properties are saved with each session call,
     * call order, user property before session, begin session, user property after begin session, update session,
     * user property after update session, end session
     * manual sessions are enabled
     * generated request order user property before session + begin_session + user property after begin session +
     * update_session + user property after update session + end_session
     */
    @Test
    fun eventSaveScenario_sessionCallsTriggersSave_M() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl().setTrackOrientationChanges(false) }

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.userProfile().setProperty("before_session", true)

        countly.sessions().beginSession()
        TestUtils.assertQueueSizes(2, 0, countly) // user property request before session + begin session request
        validateUserProfileRequest(countly, 0, 2, TestUtils.map(), TestUtils.map("before_session", true))
        validateSessionBeginRequest(countly, 1)

        countly.userProfile().setProperty("after_begin_session", true)
        TestUtils.assertQueueSizes(2, 0, countly) // the property waits for the next save

        clock.advanceBy(2000)

        countly.sessions().updateSession()
        TestUtils.assertQueueSizes(4, 0, countly) // user property request after begin session + update session request

        validateUserProfileRequest(countly, 2, 4, TestUtils.map(), TestUtils.map("after_begin_session", true))
        validateSessionUpdateRequest(countly, 3, 2)

        countly.userProfile().setProperty("after_update_session", true)
        TestUtils.assertQueueSizes(4, 0, countly) // the property waits for the next save
        clock.advanceBy(2000)

        countly.sessions().endSession()
        TestUtils.assertQueueSizes(6, 0, countly) // user property request after update session + end session request
        validateUserProfileRequest(countly, 4, 6, TestUtils.map(), TestUtils.map("after_update_session", true))
        validateSessionEndRequest(countly, 5, 2)
        countly.halt()
    }

    /**
     * Related user properties should be saved with automatic session calls,
     * call order, user property before session, foreground, user property after begin session, timer's update,
     * user property after update session, background
     * generated request order user_properties + begin_session + user_properties + update_session + user properties + end_session
     */
    @Test
    fun eventSaveScenario_sessionCallsTriggersSave_A() = runCountlyTest {
        val countly = initCountly { setTrackOrientationChanges(false).setUpdateSessionTimerDelay(5) }

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.userProfile().setProperty("before_session", true)

        countly.dispatchScreenStarted(screen)

        TestUtils.assertQueueSizes(2, 0, countly)
        validateUserProfileRequest(countly, 0, 2, TestUtils.map(), TestUtils.map("before_session", true))
        validateSessionBeginRequest(countly, 1)

        countly.userProfile().setProperty("after_begin_session", true)
        TestUtils.assertQueueSizes(2, 0, countly)

        clock.advanceBy(5000)
        countly.onTimer()

        TestUtils.assertQueueSizes(4, 0, countly)

        validateUserProfileRequest(countly, 2, 4, TestUtils.map(), TestUtils.map("after_begin_session", true))
        validateSessionUpdateRequest(countly, 3, 5) // duration 5 (timer delay)

        countly.userProfile().setProperty("after_update_session", true)
        TestUtils.assertQueueSizes(4, 0, countly)

        clock.advanceBy(3000)

        countly.dispatchScreenStopped(screen)

        TestUtils.assertQueueSizes(6, 0, countly)
        validateUserProfileRequest(countly, 4, 6, TestUtils.map(), TestUtils.map("after_update_session", true))
        validateSessionEndRequest(countly, 5, 3) // duration 3s since last update
        countly.halt()
    }

    /**
     * 1. 200_CNR_A
     * Init SDK
     * sendUserProperties
     * sendUserData
     * Check request queue:
     * - There should be no user property request
     * - There should be no user data request
     */
    @Test
    fun UP_200_CNR_A() = runCountlyTest {
        val countly = initCountly()

        sendUserProperties(countly)
        sendUserData(countly)

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.halt()
    }

    /**
     * 2. 201_CR_CG_A => same as 200, after the consent request
     */
    @Test
    fun UP_201_CR_CG_A() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true).giveAllConsents() }

        sendUserProperties(countly)
        sendUserData(countly)

        TestUtils.assertQueueSizes(1, 0, countly)
        validateAllConsentRequest(countly, 0)
        countly.halt()
    }

    /**
     * 3. 202_CR_CNG_A => same as 200 but there should be no request except consent
     */
    @Test
    fun UP_202_CR_CNG_A() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        sendUserProperties(countly)
        sendUserData(countly)

        TestUtils.assertQueueSizes(2, 0, countly)
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        countly.halt()
    }

    /**
     * 4. 203_CNR_A_events
     * Init SDK
     * RecordBasicEvent A
     * RecordBasicEvent B
     * sendSameData
     * RecordBasicEvent C
     * sendSameData
     * RecordBasicEvent D
     * sendSameData
     * RecordBasicEvent E
     * Check requests queue:
     * 1. Event A and B
     * 2. User Property a12345 = 4
     * 3. Event C
     * 4. User Property a12345 = 4
     * 5. Event D
     * 6. User Property a12345 = 4
     * Check event queue:
     * 1. Event E
     */
    @Test
    fun UP_203_CNR_A_events() = runCountlyTest {
        val countly = initCountly()

        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly) // packs A and B
        countly.events().recordEvent("C") // saves the pending property first
        sendSameData(countly) // packs C
        countly.events().recordEvent("D") // saves the pending property first
        sendSameData(countly) // packs D
        countly.events().recordEvent("E") // saves the pending property first

        TestUtils.assertQueueSizes(6, 1, countly)

        ModuleEventsTests.validateEventInRQ(countly, "A", null, idx = 0, rqCount = 6, eventIdx = 0, eventCount = 2)
        ModuleEventsTests.validateEventInRQ(countly, "B", null, idx = 0, rqCount = 6, eventIdx = 1, eventCount = 2)

        validateUserProfileRequest(countly, 1, 6, TestUtils.map(), TestUtils.map("a12345", "4"))

        ModuleEventsTests.validateEventInRQ(countly, "C", null, idx = 2, rqCount = 6)

        validateUserProfileRequest(countly, 3, 6, TestUtils.map(), TestUtils.map("a12345", "4"))

        ModuleEventsTests.validateEventInRQ(countly, "D", null, idx = 4, rqCount = 6)

        validateUserProfileRequest(countly, 5, 6, TestUtils.map(), TestUtils.map("a12345", "4"))
        countly.halt()
    }

    /**
     * 5. 204_CR_CG_A_events => same as 203, after the consent request
     */
    @Test
    fun UP_205_CR_CG_A() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true).giveAllConsents() }

        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly)
        countly.events().recordEvent("C")
        sendSameData(countly)
        countly.events().recordEvent("D")
        sendSameData(countly)
        countly.events().recordEvent("E")

        TestUtils.assertQueueSizes(7, 1, countly)
        validateAllConsentRequest(countly, 0)

        ModuleEventsTests.validateEventInRQ(countly, "A", null, idx = 1, rqCount = 7, eventIdx = 0, eventCount = 2)
        ModuleEventsTests.validateEventInRQ(countly, "B", null, idx = 1, rqCount = 7, eventIdx = 1, eventCount = 2)

        validateUserProfileRequest(countly, 2, 7, TestUtils.map(), TestUtils.map("a12345", "4"))

        ModuleEventsTests.validateEventInRQ(countly, "C", null, idx = 3, rqCount = 7)

        validateUserProfileRequest(countly, 4, 7, TestUtils.map(), TestUtils.map("a12345", "4"))

        ModuleEventsTests.validateEventInRQ(countly, "D", null, idx = 5, rqCount = 7)

        validateUserProfileRequest(countly, 6, 7, TestUtils.map(), TestUtils.map("a12345", "4"))
        countly.halt()
    }

    /**
     * 6. 206_CR_CNG_A => same as 203 but there should be no request except consent
     */
    @Test
    fun UP_206_CR_CNG_A() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly)
        countly.events().recordEvent("C")
        sendSameData(countly)
        countly.events().recordEvent("D")
        sendSameData(countly)
        countly.events().recordEvent("E")

        TestUtils.assertQueueSizes(2, 0, countly)
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        countly.halt()
    }

    /**
     * 7. 207_CNR_M
     * Init SDK
     * Begin Session
     * RecordBasicEvent A
     * RecordBasicEvent B
     * sendSameData
     * End Session
     * RecordBasicEvent C
     * sendUserData
     * EndSession
     * Change device ID Merge ('merge_id')
     * sendSameData
     * Change device ID Non Merge ('non_merge_id')
     * sendSameData
     * RecordBasicEvent D
     * Check requests queue:
     * 1. Begin session
     * 2. Event A and B
     * 3. User Property a12345 = 4
     * 4. End Session
     * 5. Event C
     * 6. Merge ID
     * 7. User Data
     * 8. User Property a12345 = 4
     * Check event queue:
     * 1. Event D
     */
    @Test
    fun UP_207_CNR_M() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl() }

        countly.sessions().beginSession()
        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly) // packs A and B
        countly.sessions().endSession()
        countly.events().recordEvent("C")
        sendUserData(countly) // packs C
        countly.sessions().endSession()
        countly.deviceId().changeWithMerge("merge_id")
        sendSameData(countly)
        countly.deviceId().changeWithoutMerge("non_merge_id")
        sendSameData(countly)
        countly.events().recordEvent("D")

        TestUtils.assertQueueSizes(8, 1, countly)
        validateSessionBeginRequest(countly, 0)

        ModuleEventsTests.validateEventInRQ(countly, "A", null, idx = 1, rqCount = 8, eventIdx = 0, eventCount = 2)
        ModuleEventsTests.validateEventInRQ(countly, "B", null, idx = 1, rqCount = 8, eventIdx = 1, eventCount = 2)

        validateUserProfileRequest(countly, 2, 8, TestUtils.map(), TestUtils.map("a12345", "4"))

        validateSessionEndRequest(countly, 3, null)

        ModuleEventsTests.validateEventInRQ(countly, "C", null, idx = 4, rqCount = 8)

        validateMergeRequest(countly, 5, "merge_id", TestUtils.commonDeviceId)

        validateUserDataRequest(countly, 6, 8, "4", "merge_id")

        validateUserProfileRequest(countly, 7, 8, TestUtils.map(), TestUtils.map("a12345", "4"), "non_merge_id")
        countly.halt()
    }

    /**
     * 8. 208_CR_CG_M => same as 207, after the consent request, and the device ID change without merge takes the
     * consent back, so nothing is recorded under the new ID
     * Check requests queue:
     * 1. Consent
     * 2. Begin session
     * 3. Event A and B
     * 4. User Property a12345 = 4
     * 5. End Session
     * 6. Event C
     * 7. Merge ID
     * 8. User Data
     * Check event queue:
     * 1. -
     */
    @Test
    fun UP_208_CR_CG_M() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl().setRequiresConsent(true).giveAllConsents() }

        countly.sessions().beginSession()
        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly)
        countly.sessions().endSession()
        countly.events().recordEvent("C")
        sendUserData(countly)
        countly.sessions().endSession()
        countly.deviceId().changeWithMerge("merge_id")
        sendSameData(countly)
        countly.deviceId().changeWithoutMerge("non_merge_id")
        sendSameData(countly)
        countly.events().recordEvent("D")

        TestUtils.assertQueueSizes(9, 0, countly)
        validateAllConsentRequest(countly, 0)
        validateSessionBeginRequest(countly, 1)

        ModuleEventsTests.validateEventInRQ(countly, "A", null, idx = 2, rqCount = 9, eventIdx = 0, eventCount = 2)
        ModuleEventsTests.validateEventInRQ(countly, "B", null, idx = 2, rqCount = 9, eventIdx = 1, eventCount = 2)

        validateUserProfileRequest(countly, 3, 9, TestUtils.map(), TestUtils.map("a12345", "4"))

        validateSessionEndRequest(countly, 4, null)

        ModuleEventsTests.validateEventInRQ(countly, "C", null, idx = 5, rqCount = 9)

        validateMergeRequest(countly, 6, "merge_id", TestUtils.commonDeviceId)

        validateUserDataRequest(countly, 7, 9, "4", "merge_id")

        TestUtils.validateRequest(countly, "merge_id", mapOf("location" to ""), 8)
        countly.halt()
    }

    /**
     * 9. 209_CR_CNG_M => same as 207 but there should be no request related to user data
     */
    @Test
    fun UP_209_CR_CNG_M() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl().setRequiresConsent(true) }

        countly.sessions().beginSession()
        countly.events().recordEvent("A")
        countly.events().recordEvent("B")
        sendSameData(countly)
        countly.sessions().endSession()
        countly.events().recordEvent("C")
        sendUserData(countly)
        countly.sessions().endSession()
        countly.deviceId().changeWithMerge("merge_id")
        sendSameData(countly)
        countly.deviceId().changeWithoutMerge("non_merge_id")
        sendSameData(countly)
        countly.events().recordEvent("D")

        TestUtils.assertQueueSizes(3, 0, countly)
        validateSessionConsentRequest(countly, 0, false)
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        validateMergeRequest(countly, 2, "merge_id", TestUtils.commonDeviceId)
        countly.halt()
    }

    /**
     * 10. 210_CNR_M_duration
     * Init SDK with session update 5 secs
     * sendUserData
     * wait 6 secs
     * Check request queue:
     * 1. User property req with all data
     */
    @Test
    fun UP_210_CNR_M_duration() = runCountlyTest {
        val countly = initCountly { enableManualSessionControl().setUpdateSessionTimerDelay(5).setTrackOrientationChanges(false) }

        sendUserData(countly)
        clock.advanceBy(6000)
        countly.onTimer()

        validateUserDataRequest(countly, 0, 1, "My Property", TestUtils.commonDeviceId)
        countly.halt()
    }

    /**
     * The session duration is calculated based on the time between the last two device ID changes
     * And for every device ID change, a session duration is sent flow should be like this:
     * ---
     * begin a session in the foreground
     * set a couple of user properties
     * wait 1 second
     * change device ID with merge
     * save user profiles
     * wait 2 seconds
     * change device ID without merge (creates an end session request with the duration of 3 seconds) and begins a new
     * session, as the app is in the foreground
     * -- at this point 5 requests are generated (first begin, 1 merge, 1 user profile, 1 end session for without
     * merge, 1 begin session for the new user)
     * wait 1 second
     * set user property and save it
     * change device ID without merge with same device id (no session duration request)
     * set user properties
     * wait 1 second
     * change device ID without merge with same device id (no session duration request)
     * save user properties
     * change device ID without merge with same device id (no session duration request)
     * wait 1 second
     * set user properties and save them
     * wait 1 second
     * change device ID with merge
     * -- at this point 9 requests are generated (first begin, 1 merge, 1 user profile, 1 end session for without
     * merge, 1 begin session for the new user, 1 user profile, 1 user profile, 1 user profile, 1 merge)
     */
    @Test
    fun sessionDurationScenario_1() = runCountlyTest {
        val countly = initCountly()
        countly.dispatchScreenStarted(screen)
        validateSessionBeginRequest(countly, 0)

        countly.userProfile().setProperty("prop1", "string")
        countly.userProfile().setProperty("prop2", 123)
        countly.userProfile().setProperty("prop3", false)

        clock.advanceBy(1000)

        countly.deviceId().changeWithMerge("ff_merge")
        countly.userProfile().save()

        clock.advanceBy(2000)

        countly.deviceId().changeWithoutMerge("ff") // ends the session with its duration and begins one for the new ID
        assertEquals(5, TestUtils.getCurrentRQ(countly).size)

        validateMergeRequest(countly, 1, "ff_merge", TestUtils.commonDeviceId)
        validateUserProfileRequest(countly, 2, 5, TestUtils.map(), TestUtils.map("prop2", 123, "prop1", "string", "prop3", false), "ff_merge")
        validateSessionEndRequest(countly, 3, 3, "ff_merge")
        validateSessionBeginRequest(countly, 4, "ff")

        clock.advanceBy(1000)

        countly.userProfile().setProperty("prop4", listOf("sd"))
        countly.userProfile().save()
        countly.deviceId().changeWithoutMerge("ff") // this will not affect the session duration
        countly.userProfile().setProperty("prop5", TestUtils.map("key", "value"))
        countly.userProfile().setProperty("prop6", TestUtils.map("key", 123))
        countly.userProfile().setProperty("prop7", TestUtils.map("key", false))

        clock.advanceBy(1000)

        countly.deviceId().changeWithoutMerge("ff") // this will not affect the session duration
        countly.userProfile().save()
        countly.deviceId().changeWithoutMerge("ff") // this will not affect the session duration

        clock.advanceBy(1000)

        countly.userProfile().setProperty("prop1", "string_a")
        countly.userProfile().setProperty("prop2", 456)
        countly.userProfile().setProperty("prop3", true)
        countly.userProfile().save()

        clock.advanceBy(1000)

        countly.deviceId().changeWithMerge("ff_merge")

        assertEquals(9, TestUtils.getCurrentRQ(countly).size)

        validateUserProfileRequest(countly, 5, 9, TestUtils.map(), TestUtils.map("prop4", JSONArray(listOf("sd"))), "ff")
        validateUserProfileRequest(countly, 6, 9, TestUtils.map(), TestUtils.map(), "ff")
        validateUserProfileRequest(countly, 7, 9, TestUtils.map(), TestUtils.map("prop2", 456, "prop1", "string_a", "prop3", true), "ff")

        validateMergeRequest(countly, 8, "ff_merge", "ff")
        countly.halt()
    }

    private fun sendUserProperties(countly: Countly) {
        val userProperties = TestUtils.map(
            "name", "Nicola Tesla",
            "username", "nicola",
            "email", "info@nicola.tesla",
            "organization", "Trust Electric Ltd",
            "phone", "+90 822 140 2546",
            "picture", "http://images2.fanpop.com/images/photos/3300000/Nikola-Tesla-nikola-tesla-3365940-600-738.jpg",
            "picturePath", "",
            "gender", "M",
            "byear", 1919,
            "special_value", "something special",
            "not_special_value", "something special cooking",
        )

        countly.userProfile().setProperties(userProperties)
    }

    private fun sendUserData(countly: Countly) {
        countly.userProfile().setProperty("a12345", "My Property")
        countly.userProfile().increment("b12345")
        countly.userProfile().incrementBy("c12345", 10)
        countly.userProfile().multiply("d12345", 20)
        countly.userProfile().saveMax("e12345", 100)
        countly.userProfile().saveMin("f12345", 50)
        countly.userProfile().setOnce("g12345", "200")
        countly.userProfile().pushUnique("h12345", "morning")
        countly.userProfile().push("i12345", "morning")
        countly.userProfile().pull("k12345", "morning")
    }

    private fun validateUserDataRequest(countly: Countly, idx: Int, rqSize: Int, expectedAa12345: String, deviceId: String) {
        validateUserProfileRequest(
            countly, idx, rqSize, TestUtils.map(),
            TestUtils.map(
                "a12345", expectedAa12345,
                "b12345", json("\$inc", 1),
                "c12345", json("\$inc", 10),
                "d12345", json("\$mul", 20),
                "e12345", json("\$max", 100),
                "f12345", json("\$min", 50),
                "g12345", json("\$setOnce", "200"),
                "h12345", json("\$addToSet", "morning"),
                "i12345", json("\$push", "morning"),
                "k12345", json("\$pull", "morning"),
            ),
            deviceId,
        )
    }

    private fun sendSameData(countly: Countly) {
        countly.userProfile().setProperty("a12345", "1")
        countly.userProfile().setProperty("a12345", "2")
        countly.userProfile().setProperty("a12345", "3")
        countly.userProfile().setProperty("a12345", "4")
    }

    /** Checks that request [idx] of [countly]'s queue gives every feature its consent. */
    private fun validateAllConsentRequest(countly: Countly, idx: Int) {
        val request = TestUtils.getCurrentRQ(countly)[idx]
        TestUtils.validateRequiredParams(request)
        assertEquals(ModuleConsent.validFeatureNames.associateWith { true }, TestUtils.consentOf(request))
    }

    /** Checks that request [idx] of [countly]'s queue merges [oldDeviceId] into [deviceId]. */
    private fun validateMergeRequest(countly: Countly, idx: Int, deviceId: String, oldDeviceId: String) {
        val request = TestUtils.getCurrentRQ(countly)[idx]
        TestUtils.validateRequiredParams(request, deviceId)
        assertEquals(oldDeviceId, request["old_device_id"])
    }
}
