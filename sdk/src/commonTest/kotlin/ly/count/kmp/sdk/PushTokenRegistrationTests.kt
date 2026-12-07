// Tests for the registration of a push token with an SDK instance: a token is taken only by an initialized instance
// with push consent, the same token for the same user is not sent twice within a minute, and the instance sends its
// token again when the server no longer holds it for this user: after a restart that dropped the waiting request,
// after a device ID change without merge, after the push consent came back, and after a change of the server or the
// app. Ported from the Countly Android SDK's MultiInstanceTests and ChangeServerUrlAndAppKeyTests, with virtual time
// in place of a shortened delay and sleeps.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushTokenRegistrationTests {
    private val push = arrayOf(Countly.CountlyFeatureNames.push)
    private val clock = TestClock(1_700_000_000_000L)

    @BeforeTest
    fun setUp() {
        clock.install()
    }

    @AfterTest
    fun tearDown() {
        Countly.pushConsentListener = null
        restoreSystemTime()
    }

    private fun TestScope.testServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** Lets the token request's wait pass. */
    private fun TestScope.waitOutTheTokenDelay() {
        advanceTimeBy(ConnectionQueue.TOKEN_REQUEST_DELAY_MS)
        runCurrent()
    }

    /** Every token request [server] received, in the order they came. */
    private fun tokenRequests(server: TestServer): List<Map<String, String>> =
        server.received.map { it.params }.filter { "token_session" in it }

    /** How many token requests [server] received for [deviceId]. */
    private fun tokenRequestCount(server: TestServer, deviceId: String): Int = tokenRequests(server).count { it["device_id"] == deviceId }

    /**
     * onRegistrationId is driven by the push provider's callback, which can come before init or after halt. It logs
     * and ignores the token then.
     */
    @Test
    fun onRegistrationId_beforeInitAndAfterHalt_isIgnoredInsteadOfCrashing() = runCountlyTest {
        val server = testServer()
        val countly = Countly()

        countly.onRegistrationId(TestPushToken("token-before-init"))
        assertNull(countly.lastRegistrationCallToken, "a token arriving before init must be ignored, not accepted")

        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        countly.halt()
        countly.onRegistrationId(TestPushToken("token-after-halt"))
        assertNull(countly.lastRegistrationCallToken, "a token arriving after halt must be ignored too")
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server), "an ignored token must not queue a request")

        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        countly.onRegistrationId(TestPushToken("real-token"))
        assertEquals(TestPushToken("real-token"), countly.lastRegistrationCallToken, "an initialised instance must accept the push token")
        countly.halt()
    }

    /** A token that came before init is counted for the health check, as every call made before init is. */
    @Test
    fun onRegistrationId_beforeInit_isCountedAsACallBeforeInit() = runCountlyTest {
        val countly = Countly()

        countly.onRegistrationId(TestPushToken("token-before-init"))
        countly.init(TestUtils.createBaseConfig(testScheduler, testServer()))

        assertEquals(1, TestUtils.logCode(countly, "w101"))
        countly.halt()
    }

    @Test
    fun onRegistrationId_withoutPushConsent_isIgnored() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true))

        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()

        assertNull(countly.lastRegistrationCallToken)
        assertEquals(emptyList(), tokenRequests(server))
        countly.halt()
    }

    /**
     * The server keeps a push token on the user that sent it last. A token request a stop() dropped inside its wait is
     * sent on the next init, the same token within the debounce is dropped for the same user only, and a change without
     * merge sends the token again for the new user, while a merge leaves the move to the server.
     */
    @Test
    fun pushToken_isSentAgainAfterARestartAndForANewUser() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly().init(config)

        countly.onRegistrationId(TestPushToken("push-token"))
        countly.stop()
        waitOutTheTokenDelay()
        assertEquals(0, tokenRequestCount(server, TestUtils.commonDeviceId), "the stop dropped the waiting token request")

        countly.init(config)
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequestCount(server, TestUtils.commonDeviceId), "the next init sends the token again")

        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequestCount(server, TestUtils.commonDeviceId), "the same token within the debounce is dropped")

        countly.deviceId().changeWithoutMerge("deviceNewUser")
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequestCount(server, "deviceNewUser"), "a new user gets the token")

        countly.deviceId().changeWithMerge("deviceMerged")
        waitOutTheTokenDelay()
        assertEquals(0, tokenRequestCount(server, "deviceMerged"), "a merge moves the token on the server")
        countly.halt()
    }

    /**
     * The token request carries the device ID current when it is queued, not when it was scheduled. Removing the push
     * consent makes the server drop the token, so giving it again sends the token again within the debounce interval.
     * A halt forgets the token, so the next init does not send it on its own.
     */
    @Test
    fun pushToken_followsTheCurrentDeviceIdAndTheConsent() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true).setConsentEnabled(push))

        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequestCount(server, TestUtils.commonDeviceId))

        //same token and device ID within the debounce interval: only the consent change lets it through
        countly.consent().removeConsent(push)
        countly.consent().giveConsent(push)
        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()
        assertEquals(2, tokenRequestCount(server, TestUtils.commonDeviceId), "the token goes out again once the consent is back")

        countly.onRegistrationId(TestPushToken("push-token-refreshed"))
        countly.deviceId().changeWithMerge("deviceMergedMeanwhile")
        waitOutTheTokenDelay()
        assertEquals(2, tokenRequestCount(server, TestUtils.commonDeviceId))
        assertEquals(1, tokenRequestCount(server, "deviceMergedMeanwhile"), "queued under the ID current then")

        countly.halt()
        assertNull(countly.lastRegistrationCallToken)
        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        waitOutTheTokenDelay()
        assertEquals(3, tokenRequests(server).size, "a halted instance has no token to send at its next init")
        countly.halt()
    }

    /** The push token this instance sent is sent again after a URL change, and after a key change under the new key. */
    @Test
    fun pushTokenIsSentAgainAfterAChange() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.onRegistrationId(TestPushToken("push_token"))
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequests(server).size)

        countly.requestQueue().changeServerUrl("https://new.count.ly")
        waitOutTheTokenDelay()
        assertEquals(2, tokenRequests(server).size)

        countly.requestQueue().changeAppKey(NEW_APP_KEY)
        waitOutTheTokenDelay()
        val requests = tokenRequests(server)
        assertEquals(listOf(TestUtils.commonAppKey, TestUtils.commonAppKey, NEW_APP_KEY), requests.map { it["app_key"] })
        assertEquals(listOf("push_token", "push_token", "push_token"), requests.map { it["test_token"] })
        countly.halt()
    }

    @Test
    fun sameToken_afterTheDebounceInterval_isSentAgain() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.onRegistrationId(TestPushToken("push-token"))
        clock.advanceBy(59_999)
        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequests(server).size, "the same token within the minute is dropped")

        clock.advanceBy(1)
        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()
        assertEquals(2, tokenRequests(server).size, "the same token a minute later is sent")
        countly.halt()
    }

    @Test
    fun differentToken_withinTheDebounce_isSent() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.onRegistrationId(TestPushToken("push-token"))
        countly.onRegistrationId(TestPushToken("push-token-refreshed"))
        waitOutTheTokenDelay()

        assertEquals(listOf("push-token", "push-token-refreshed"), tokenRequests(server).map { it["test_token"] })
        countly.halt()
    }

    /** The debounce is per user: the same token for another device ID is a registration of its own. */
    @Test
    fun sameToken_forAnotherDeviceId_withinTheDebounce_isSent() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.onRegistrationId(TestPushToken("push-token"))
        countly.deviceId().changeWithMerge("deviceMerged")
        countly.onRegistrationId(TestPushToken("push-token"))
        waitOutTheTokenDelay()

        assertEquals(2, tokenRequestCount(server, "deviceMerged"), "both requests are queued under the ID current then")
        countly.halt()
    }

    /**
     * The platform's push code hands its token over when it hears the push consent at init. An instance that had the
     * same token before it was stopped sends it once at its next init, not once for each of the two.
     */
    @Test
    fun tokenHandedOverAtInit_isSentOncePerInit() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly()
        Countly.pushConsentListener = { consent -> if (consent) countly.onRegistrationId(TestPushToken("push-token")) }

        countly.init(config)
        waitOutTheTokenDelay()
        assertEquals(1, tokenRequests(server).size)

        countly.stop()
        clock.advanceBy(Countly.PUSH_TOKEN_DEBOUNCE_MS)
        countly.init(config)
        waitOutTheTokenDelay()
        assertEquals(2, tokenRequests(server).size)
        countly.halt()
    }

    private companion object {
        const val NEW_APP_KEY = "new_app_key"
    }
}
