// Tests for the push token on Android under Robolectric: which provider the push code settles on, the token the app
// hands over reaching the server with its provider and the device's locale, a token that came before the push code
// or the SDK was initialized or before there was push consent being kept and sent once all three are there, the
// token asked from Huawei's push kit when none was handed over, and the push consent read before the SDK is
// initialized. The providers' classes are stand-ins: nothing here has run with Firebase or on a Huawei device.
package ly.count.kmp.sdk.messaging

import com.huawei.agconnect.config.AGConnectServicesConfig
import com.huawei.hms.aaid.HmsInstanceId
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.Countly.CountlyMessagingProvider.FCM
import ly.count.kmp.sdk.Countly.CountlyMessagingProvider.HMS
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.DeviceInfo
import ly.count.kmp.sdk.MetricProvider
import ly.count.kmp.sdk.TestMetricProvider
import ly.count.kmp.sdk.TestServer
import ly.count.kmp.sdk.TestUtils
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.messaging.PushTestSupport.pushStore
import ly.count.kmp.sdk.messaging.PushTestSupport.runBackgroundWorkInline
import ly.count.kmp.sdk.messaging.PushTestSupport.tokenRequests
import ly.count.kmp.sdk.messaging.PushTestSupport.waitOutTheTokenDelay
import ly.count.kmp.sdk.pushStorage
import ly.count.kmp.sdk.runCountlyTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushTokenAndroidTest {
    private val push = arrayOf(Countly.CountlyFeatureNames.push)

    @AfterTest
    fun tearDown() {
        PushTestSupport.resetPush()
    }

    private fun TestScope.testServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** Initialises the push code with [provider] as the app's choice, or with none. */
    private fun pushInit(provider: Countly.CountlyMessagingProvider? = null) {
        CountlyPush.init(CountlyConfigPush(application).setProvider(provider))
    }

    /** The token and the provider of every token request [server] received. */
    private fun sentTokens(server: TestServer): List<Pair<String?, String?>> =
        tokenRequests(server).map { it["android_token"] to it["token_provider"] }

    @Test
    fun resolveProvider_takesTheChosenProviderWhenItsClassesAreThere_elseTheOther() {
        assertEquals(FCM, CountlyPush.resolveProvider(null, firebasePresent = true, huaweiPresent = true))
        assertEquals(FCM, CountlyPush.resolveProvider(null, firebasePresent = true, huaweiPresent = false))
        assertEquals(HMS, CountlyPush.resolveProvider(null, firebasePresent = false, huaweiPresent = true))
        assertNull(CountlyPush.resolveProvider(null, firebasePresent = false, huaweiPresent = false))

        assertEquals(FCM, CountlyPush.resolveProvider(FCM, firebasePresent = true, huaweiPresent = true))
        assertEquals(HMS, CountlyPush.resolveProvider(FCM, firebasePresent = false, huaweiPresent = true))
        assertNull(CountlyPush.resolveProvider(FCM, firebasePresent = false, huaweiPresent = false))

        assertEquals(HMS, CountlyPush.resolveProvider(HMS, firebasePresent = true, huaweiPresent = true))
        assertEquals(FCM, CountlyPush.resolveProvider(HMS, firebasePresent = true, huaweiPresent = false))
        assertNull(CountlyPush.resolveProvider(HMS, firebasePresent = false, huaweiPresent = false))
    }

    @Test
    fun init_storesTheProvider() {
        pushInit()
        assertTrue(CountlyPush.initFinished)
        assertEquals(FCM, CountlyPush.countlyConfigPush!!.provider)
        assertEquals(1, CountlyStore.getMessagingProvider(pushStorage(application)))

        pushInit(HMS)
        assertEquals(HMS, CountlyPush.countlyConfigPush!!.provider)
        assertEquals(2, CountlyStore.getMessagingProvider(pushStorage(application)))
    }

    @Test
    fun init_withoutAConfig_doesNotFinish() {
        CountlyPush.init(null)

        assertFalse(CountlyPush.initFinished)
        assertNull(CountlyPush.countlyConfigPush)
    }

    /** An app without a push provider's classes cannot have push: the push code says so and takes no token. */
    @Test
    fun init_withoutAProvidersClasses_doesNotFinish() = runCountlyTest {
        val server = testServer()
        val countly = Countly.sharedInstance().init(pushConfig(server))

        CountlyPush.init(CountlyConfigPush(application), firebasePresent = false, huaweiPresent = false)

        assertFalse(CountlyPush.initFinished)
        assertEquals(1, TestUtils.logCode(countly, "e130"))
        assertEquals(0, CountlyStore.getMessagingProvider(pushStorage(application)))
        CountlyPush.onTokenRefresh("token-1")
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))
    }

    @Test
    fun onTokenRefresh_initialisedWithConsent_queuesTheTokenRequest() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(pushConfig(server))
        pushInit()

        CountlyPush.onTokenRefresh("token/1")

        assertEquals(emptyList(), tokenRequests(server))
        waitOutTheTokenDelay()
        val request = tokenRequests(server).single()
        assertEquals("1", request["token_session"])
        assertEquals("token/1", request["android_token"])
        assertEquals("FCM", request["token_provider"])
        assertEquals("H", request["locale"])
    }

    @Test
    fun onTokenRefresh_withTheHmsProvider_sendsThatProvider() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(pushConfig(server))
        pushInit()

        CountlyPush.onTokenRefresh("token-1", HMS)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("token-1" to "HMS"), sentTokens(server))
    }

    /** A token that is missing, or whose provider is, would take the token the server has for the user away. */
    @Test
    fun onTokenRefresh_emptyOrNullToken_isNotKept() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(pushConfig(server))
        pushInit()

        CountlyPush.onTokenRefresh(null)
        CountlyPush.onTokenRefresh("")
        CountlyPush.onTokenRefresh("token-1", null)

        assertNull(CountlyPush.lastToken)
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))
    }

    /** The provider can hand the token over before the app initialises the push code, and hands it over only once. */
    @Test
    fun onTokenRefresh_beforeCountlyPushInit_isKept_andSentAtItsInit() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(pushConfig(server))

        CountlyPush.onTokenRefresh("token-1")
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))

        pushInit()
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("token-1" to "FCM"), sentTokens(server))
    }

    @Test
    fun onTokenRefresh_beforeCountlyInit_isSentAtInit() = runCountlyTest {
        val server = testServer()
        pushInit()
        CountlyPush.onTokenRefresh("token-1")

        Countly.sharedInstance().init(pushConfig(server))

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("token-1" to "FCM"), sentTokens(server))
    }

    /** Review focus: the provider can hand a token over while the SDK is halted. */
    @Test
    fun onTokenRefresh_afterHalt_isKept_andSentAtTheNextInit() = runCountlyTest {
        val server = testServer()
        pushInit()
        Countly.sharedInstance().init(pushConfig(server)).halt()

        CountlyPush.onTokenRefresh("token-1")
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))

        Countly.sharedInstance().init(pushConfig(server))
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("token-1" to "FCM"), sentTokens(server))
    }

    @Test
    fun onTokenRefresh_withoutPushConsent_isSentOnceConsentIsGiven() = runCountlyTest {
        val server = testServer()
        val countly = Countly.sharedInstance().init(pushConfig(server).setRequiresConsent(true))
        pushInit()

        CountlyPush.onTokenRefresh("token-1")
        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))

        countly.consent().giveConsent(push)
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("token-1" to "FCM"), sentTokens(server))
    }

    /** Huawei's push kit hands no token over by itself on its later systems: the push code asks for it. */
    @Test
    fun consentGiven_withoutAKeptToken_readsTheHmsTokenThroughItsClasses() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        pushInit(HMS)
        assertEquals(0, HmsInstanceId.tokenRequests.get())

        Countly.sharedInstance().init(pushConfig(server))

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>(HmsInstanceId.TOKEN to "HMS"), sentTokens(server))
    }

    @Test
    fun consentGiven_whenHmsHasNoAppId_asksForNoToken() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        AGConnectServicesConfig.appId = ""
        pushInit(HMS)

        Countly.sharedInstance().init(pushConfig(server))

        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))
        assertEquals(0, HmsInstanceId.tokenRequests.get())
    }

    @Test
    fun consentGiven_whenHmsGivesNoToken_sendsNothing() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        HmsInstanceId.token = ""
        pushInit(HMS)

        Countly.sharedInstance().init(pushConfig(server))

        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))
        assertEquals(1, HmsInstanceId.tokenRequests.get())
        assertNull(CountlyPush.lastToken)
    }

    /** Firebase has no call the push code could ask a token with: the app hands it over. */
    @Test
    fun consentGiven_withoutAKeptToken_withFcm_sendsNothing() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        pushInit(FCM)

        Countly.sharedInstance().init(pushConfig(server))

        waitOutTheTokenDelay()
        assertEquals(emptyList(), tokenRequests(server))
        assertEquals(0, HmsInstanceId.tokenRequests.get())
    }

    @Test
    fun consentNotGivenOrRemoved_doesNotAskHmsForAToken() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        pushInit(HMS)

        val countly = Countly.sharedInstance().init(pushConfig(server).setRequiresConsent(true))
        assertEquals(0, HmsInstanceId.tokenRequests.get())

        countly.consent().giveConsent(push)
        assertEquals(1, HmsInstanceId.tokenRequests.get())

        countly.consent().removeConsent(push)
        assertEquals(1, HmsInstanceId.tokenRequests.get())
    }

    /** The push code is usually initialised after the SDK, which told its push consent before anyone listened. */
    @Test
    fun init_afterTheSdk_asksHmsForTheToken() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        Countly.sharedInstance().init(pushConfig(server))

        pushInit(HMS)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>(HmsInstanceId.TOKEN to "HMS"), sentTokens(server))
    }

    @Test
    fun init_beforeTheSdk_withStoredPushConsent_asksHmsAndKeepsTheToken() = runCountlyTest {
        val server = testServer()
        runBackgroundWorkInline()
        pushStore().setConsentPush(true)

        pushInit(HMS)
        assertEquals(AndroidPushToken(HmsInstanceId.TOKEN, HMS), CountlyPush.lastToken)

        Countly.sharedInstance().init(pushConfig(server))
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>(HmsInstanceId.TOKEN to "HMS"), sentTokens(server))
        assertEquals(1, HmsInstanceId.tokenRequests.get())
    }

    @Test
    fun getPushConsent_beforeInit_readsTheStoredConsent() {
        assertFalse(CountlyPush.getPushConsent(application))

        pushStore().setConsentPush(true)

        assertTrue(CountlyPush.getPushConsent(application))
        assertFalse(CountlyPush.getPushConsent(null))
    }

    @Test
    fun getPushConsent_afterInit_readsTheInstancesConsent() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig().setRequiresConsent(true))
        pushStore().setConsentPush(true)
        assertFalse(CountlyPush.getPushConsent(application))
        assertFalse(CountlyPush.getPushConsent(null))

        countly.consent().giveConsent(push)

        assertTrue(CountlyPush.getPushConsent(application))
        assertTrue(CountlyPush.getPushConsent(null))
    }

    @Test
    fun androidPushToken_givesItsTokenItsProviderAndTheLocale() {
        val withLocale = DeviceInfo(TestMetricProvider(), object : MetricProvider {})
        assertEquals("&android_token=a%2Fb+c&token_provider=HMS&locale=H", AndroidPushToken("a/b c", HMS).requestData(withLocale))

        val withoutLocale = DeviceInfo(null, object : MetricProvider {})
        assertEquals("&android_token=token-1&token_provider=FCM&locale=", AndroidPushToken("token-1", FCM).requestData(withoutLocale))
    }
}
