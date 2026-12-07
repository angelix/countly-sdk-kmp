// Tests for the push token request in the request queue: it is queued ten seconds after the token was given, with
// push consent only, both when the token is given and when the wait is over, under the device ID current when it is
// queued, and a queue torn down in between drops it.
package ly.count.kmp.sdk

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushTokenRequestTests {
    private val push = arrayOf(Countly.CountlyFeatureNames.push)

    /** The token requests of [countly], whether they still wait in its queue or [server] received them. */
    private fun tokenRequests(countly: Countly, server: TestServer): List<Map<String, String>> =
        (TestUtils.getCurrentRQ(countly) + server.received.map { it.params }).filter { "token_session" in it }

    private fun TestScope.testServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** Lets the token request's wait pass. */
    private fun TestScope.waitOutTheTokenDelay() {
        advanceTimeBy(ConnectionQueue.TOKEN_REQUEST_DELAY_MS)
        runCurrent()
    }

    @Test
    fun tokenRequest_isQueuedTenSecondsAfterItWasGiven() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(emptyList(), tokenRequests(countly, server))

        advanceTimeBy(1)
        runCurrent()
        val request = tokenRequests(countly, server).single()
        assertEquals("1", request["token_session"])
        assertEquals("abc", request["test_token"])
        assertEquals(TestUtils.commonDeviceId, request["device_id"])
        assertEquals(TestUtils.commonAppKey, request["app_key"])
        countly.halt()
    }

    @Test
    fun tokenRequest_withoutPushConsent_isNotScheduled() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true))

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        //consent given during the wait does not bring back a request that was never scheduled
        countly.consent().giveConsent(push)
        waitOutTheTokenDelay()

        assertEquals(emptyList(), tokenRequests(countly, server))
        countly.halt()
    }

    @Test
    fun tokenRequest_consentRemovedDuringTheWait_isDropped() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true).setConsentEnabled(push))

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        countly.consent().removeConsent(push)
        waitOutTheTokenDelay()

        assertEquals(emptyList(), tokenRequests(countly, server))
        countly.halt()
    }

    @Test
    fun tokenRequest_carriesTheDeviceIdCurrentWhenItIsQueued() = runCountlyTest {
        val server = testServer()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        countly.deviceId().changeWithMerge("merged")
        waitOutTheTokenDelay()

        assertEquals("merged", tokenRequests(countly, server).single()["device_id"])
        countly.halt()
    }

    @Test
    fun tokenRequest_waitingAtHalt_isDropped() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly().init(config)

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        countly.halt()
        waitOutTheTokenDelay()

        assertTrue(server.received.none { "token_session" in it.params })
        assertFalse("token_session" in config.storageOverride!!.getString(CountlyStore.REQUEST_PREFERENCE).orEmpty())
    }

    @Test
    fun tokenRequest_waitingAtStop_isDropped() = runCountlyTest {
        val server = testServer()
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly().init(config)

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        countly.stop()
        waitOutTheTokenDelay()

        assertTrue(server.received.none { "token_session" in it.params })
        assertFalse("token_session" in config.storageOverride!!.getString(CountlyStore.REQUEST_PREFERENCE).orEmpty())
    }

    /** A stopped queue lives on while its processor sends; the token request it held back is dropped all the same. */
    @Test
    fun tokenRequest_waitingAtStopWhileARequestIsOnItsWay_isDropped() = runCountlyTest {
        val server = testServer()
        server.onRequest = { delay(60_000) }
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly().init(config)
        countly.deviceId().changeWithMerge("merged")
        runCurrent()
        assertTrue(server.received.any { "old_device_id" in it.params } && TestUtils.getCurrentRQ(countly).size == 1, "the merge request must be on its way")

        countly.connectionQueue!!.tokenSession(TestPushToken("abc"))
        countly.stop()
        waitOutTheTokenDelay()

        assertFalse("token_session" in config.storageOverride!!.getString(CountlyStore.REQUEST_PREFERENCE).orEmpty())
    }
}
