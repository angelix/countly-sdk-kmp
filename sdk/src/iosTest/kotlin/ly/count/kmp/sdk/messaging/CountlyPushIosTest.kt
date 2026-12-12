// Tests for push on iOS, with the shared SDK instance over a test server and a fake in place of UIKit and the
// notification centre: when the device token goes to the server and when it is cleared there, the registration for
// remote notifications that follows the push consent, the permission request, what is presented in the foreground,
// and the action and the link of a tapped notification. A notification and a response can not be made in a test, so
// the tests hand over what the push code reads from them: the notification's user info and the action identifier.
package ly.count.kmp.sdk.messaging

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ConnectionQueue
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.InMemoryKeyValueStorage
import ly.count.kmp.sdk.InternalEvents
import ly.count.kmp.sdk.LogRecorder
import ly.count.kmp.sdk.ModuleEventsTests
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.TestServer
import ly.count.kmp.sdk.TestUtils
import ly.count.kmp.sdk.internal.json.JSONObject
import ly.count.kmp.sdk.runCountlyTest
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.dataWithBytes
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationDismissActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionNone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountlyPushIosTest {
    //what the push code works with when no test has replaced it, read before a test replaces it
    private val appSystem = CountlyPush.system
    private val appStorage = CountlyPush.storage

    private val system = FakeNotificationSystem()
    private val storage = InMemoryKeyValueStorage()
    private val push = arrayOf(Countly.CountlyFeatureNames.push)
    private val deviceToken = data(0x0a, 0x1b, 0xff)
    private val twoButtons = listOf(
        mapOf("t" to "Button 1", "l" to "https://example.com/1"),
        mapOf("t" to "Button 2", "l" to "https://example.com/2"),
    )

    @BeforeTest
    fun setUp() {
        CountlyPush.system = system
        CountlyPush.storage = storage
    }

    /** Halts the shared instance and puts the push code back to how a process starts with it. */
    @AfterTest
    fun tearDown() {
        val shared = Countly.sharedInstance()
        if (shared.isInitialized()) {
            shared.halt()
        }
        shared.L.SetListener(null)
        Countly.pushConsentListener = null
        CountlyPush.config = null
        CountlyPush.token = null
        CountlyPush.registered = false
        CountlyPush.system = appSystem
        CountlyPush.storage = appStorage
    }

    private fun data(vararg bytes: Int): NSData {
        val array = ByteArray(bytes.size) { bytes[it].toByte() }
        return if (array.isEmpty()) NSData() else array.usePinned { NSData.dataWithBytes(it.addressOf(0), array.size.convert()) }
    }

    private fun TestScope.testServer(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** The test config whose instance sends its requests to [server]. */
    private fun TestScope.sdkConfig(server: TestServer = testServer()): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server)

    /** Lets the token request's wait pass. */
    private fun TestScope.waitOutTheTokenDelay() {
        advanceTimeBy(ConnectionQueue.TOKEN_REQUEST_DELAY_MS)
        runCurrent()
    }

    /** The token and the test mode of every token request [server] received, in the order they came. */
    private fun sentTokens(server: TestServer): List<Pair<String?, String?>> =
        server.received.map { it.params }.filter { "token_session" in it }.map { it["ios_token"] to it["test_mode"] }

    /** The segmentation of each push action event in the requests [countly] has queued. */
    private fun pushActions(countly: Countly): List<JSONObject> =
        ModuleEventsTests.eventsInRQ(countly)
            .filter { it.getString("key") == InternalEvents.pushActionEventKey }
            .map { it.getJSONObject("segmentation") }

    /** The user info of a notification of the server's, with what the test leaves of its payload. */
    private fun notification(id: Any? = "id-1", link: Any? = "https://example.com/offer", buttons: Any? = twoButtons): Map<Any?, *> {
        val payload = mutableMapOf<Any?, Any?>()
        id?.let { payload["i"] = it }
        link?.let { payload["l"] = it }
        buttons?.let { payload["b"] = it }
        return mapOf("aps" to mapOf("alert" to "A message"), "c" to payload)
    }

    /** The user info of a notification the app got from somewhere else. */
    private val notCountlys: Map<Any?, *> = mapOf("aps" to mapOf("alert" to "A message"))

    // The token

    @Test
    fun onTokenRefresh_whenNotificationsAreAllowed_sendsTheHexToken() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush())

        CountlyPush.onTokenRefresh(deviceToken)

        assertEquals(emptyList(), sentTokens(server))
        waitOutTheTokenDelay()
        val request = server.received.map { it.params }.single { "token_session" in it }
        assertEquals("1", request["token_session"])
        assertEquals("0a1bff", request["ios_token"])
        assertEquals("0", request["test_mode"])
        assertEquals("true", storage.getString("notification_permission"))
    }

    @Test
    fun testMode_development_sends1() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush().setTestMode(CountlyPushTestMode.Development))

        CountlyPush.onTokenRefresh(deviceToken)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "1"), sentTokens(server))
    }

    @Test
    fun testMode_testFlightOrAdHoc_sends2() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush().setTestMode(CountlyPushTestMode.TestFlightOrAdHoc))

        CountlyPush.onTokenRefresh(deviceToken)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "2"), sentTokens(server))
    }

    @Test
    fun onTokenRefresh_whenNotAllowedAndNeverWas_sendsNothing() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush())
        system.allowed = false

        CountlyPush.onTokenRefresh(deviceToken)

        waitOutTheTokenDelay()
        assertEquals(emptyList(), sentTokens(server))
        assertNull(storage.getString("notification_permission"))
    }

    /** The server keeps a token it was sent: once notifications are no longer allowed it is told so, one time. */
    @Test
    fun permissionRevokedAfterTheTokenWasSent_clearsItOnce() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush().setTestMode(CountlyPushTestMode.Development))
        CountlyPush.onTokenRefresh(deviceToken)
        waitOutTheTokenDelay()

        system.allowed = false
        CountlyPush.onTokenRefresh(deviceToken)
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "1", "" to "1"), sentTokens(server))
        assertEquals("false", storage.getString("notification_permission"))

        CountlyPush.onTokenRefresh(deviceToken)
        waitOutTheTokenDelay()
        assertEquals(2, sentTokens(server).size)
    }

    @Test
    fun sendTokenAlways_sendsWithoutAskingForThePermissionState() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush().setSendTokenAlways(true))
        system.allowed = false

        CountlyPush.onTokenRefresh(deviceToken)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "0"), sentTokens(server))
        assertFalse("settings" in system.calls)
        assertNull(storage.getString("notification_permission"))
    }

    /** A registration that failed leaves the server with a token that reaches no one, so it is told to drop it. */
    @Test
    fun onTokenError_clearsTheToken() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush().setTestMode(CountlyPushTestMode.TestFlightOrAdHoc))
        CountlyPush.onTokenRefresh(deviceToken)
        waitOutTheTokenDelay()
        system.calls.clear()

        CountlyPush.onTokenError(NSError.errorWithDomain("NSCocoaErrorDomain", 3010, null))

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "2", "" to "2"), sentTokens(server))
        assertEquals(emptyList(), system.calls)

        // without an error to tell
        CountlyPush.onTokenRefresh(deviceToken)
        CountlyPush.onTokenError(null)
        assertEquals("", CountlyPush.token)
    }

    @Test
    fun withoutPushConsent_noTokenIsSent() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server).setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush().setSendTokenAlways(true))

        CountlyPush.onTokenRefresh(deviceToken)
        CountlyPush.onTokenError(null)

        waitOutTheTokenDelay()
        assertEquals(emptyList(), sentTokens(server))
        assertEquals(emptyList(), system.calls)
    }

    /** A token that came without consent is not lost: it goes to the server when the consent is given. */
    @Test
    fun tokenThatCameWithoutPushConsent_isSentOnceTheConsentIsGiven() = runCountlyTest {
        val server = testServer()
        val countly = Countly.sharedInstance().init(sdkConfig(server).setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())
        CountlyPush.onTokenRefresh(deviceToken)

        countly.consent().giveConsent(push)

        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "0"), sentTokens(server))
    }

    /** The system can hand the token over before the app initializes the SDK or the push code: it is kept for them. */
    @Test
    fun tokenThatCameBeforeTheSdkOrThePushCodeWasInitialized_isSentOnceBothAre() = runCountlyTest {
        val server = testServer()
        CountlyPush.onTokenRefresh(deviceToken)
        assertEquals("0a1bff", CountlyPush.token)

        CountlyPush.init(CountlyConfigPush())
        waitOutTheTokenDelay()
        assertEquals(emptyList(), system.calls)

        Countly.sharedInstance().init(sdkConfig(server))
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "0"), sentTokens(server))
    }

    /** A token without bytes would take the token the server has for the user away. */
    @Test
    fun onTokenRefresh_withoutBytes_isIgnored() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush())

        CountlyPush.onTokenRefresh(data())

        assertNull(CountlyPush.token)
        waitOutTheTokenDelay()
        assertEquals(emptyList(), sentTokens(server))
    }

    @Test
    fun tokenBytesBelow16AndAbove127_areTwoHexDigitsEach() = runCountlyTest {
        CountlyPush.onTokenRefresh(data(0x00, 0x01, 0x7f, 0x80, 0xfe))

        assertEquals("00017f80fe", CountlyPush.token)
    }

    // The registration for remote notifications

    @Test
    fun init_withPushConsent_registersForRemoteNotifications() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        assertEquals(emptyList(), system.calls)

        CountlyPush.init(CountlyConfigPush())

        assertEquals(listOf("register"), system.calls)
    }

    /** The push code can be initialized before the SDK, which tells its push consent at its own init. */
    @Test
    fun init_beforeTheSdk_registersAtTheSdksInit() = runCountlyTest {
        CountlyPush.init(CountlyConfigPush())
        assertEquals(emptyList(), system.calls)

        Countly.sharedInstance().init(sdkConfig())

        assertEquals(listOf("register"), system.calls)
    }

    /** An app has remote notifications of its own: without the consent the SDK leaves its registration alone. */
    @Test
    fun init_withoutPushConsent_neitherRegistersNorUnregisters() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())
        countly.halt()
        Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))

        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun consentGiven_registers() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())

        countly.consent().giveConsent(push)

        assertEquals(listOf("register"), system.calls)
    }

    @Test
    fun consentRemoved_unregisters() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())
        countly.consent().giveConsent(push)

        countly.consent().removeConsent(push)
        assertEquals(listOf("register", "unregister"), system.calls)

        countly.consent().giveConsent(push)
        assertEquals(listOf("register", "unregister", "register"), system.calls)
    }

    /** After the consent went, the registration is the app's again: an SDK started anew without consent leaves it alone. */
    @Test
    fun consentRemoved_unregistersOnce() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true).setConsentEnabled(push))
        CountlyPush.init(CountlyConfigPush())
        countly.consent().removeConsent(push)
        assertEquals(listOf("register", "unregister"), system.calls)

        countly.halt()
        Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))

        assertEquals(listOf("register", "unregister"), system.calls)
    }

    // The notification permission

    @Test
    fun askForNotificationPermission_passesTheOptions_callsTheCompletion_thenSendsTheToken() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush())
        system.allowed = false
        CountlyPush.onTokenRefresh(deviceToken)
        system.calls.clear()
        val answers = mutableListOf<Pair<Boolean, NSError?>>()

        CountlyPush.askForNotificationPermission(UNAuthorizationOptionSound) { granted, error ->
            answers += granted to error
            system.calls += "completion"
        }

        assertEquals(listOf("authorize:$UNAuthorizationOptionSound", "completion", "settings"), system.calls)
        assertEquals(listOf<Pair<Boolean, NSError?>>(true to null), answers)
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "0"), sentTokens(server))
    }

    @Test
    fun askForNotificationPermission_thatIsDenied_tellsTheCompletionTheAnswer_andSendsNoToken() = runCountlyTest {
        val server = testServer()
        Countly.sharedInstance().init(sdkConfig(server))
        CountlyPush.init(CountlyConfigPush())
        system.allowed = false
        CountlyPush.onTokenRefresh(deviceToken)
        system.granted = false
        val error = NSError.errorWithDomain("UNErrorDomain", 1, null)
        system.grantError = error
        val answers = mutableListOf<Pair<Boolean, NSError?>>()

        CountlyPush.askForNotificationPermission(UNAuthorizationOptionSound) { granted, answered -> answers += granted to answered }

        assertEquals(1, answers.size)
        assertFalse(answers[0].first)
        assertSame(error, answers[0].second)
        waitOutTheTokenDelay()
        assertEquals(emptyList(), sentTokens(server))
    }

    @Test
    fun askForNotificationPermission_withoutOptions_asksForBadgeSoundAndAlert() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        CountlyPush.askForNotificationPermission(0u, null)

        val badgeSoundAndAlert = UNAuthorizationOptionBadge or UNAuthorizationOptionSound or UNAuthorizationOptionAlert
        assertEquals("authorize:$badgeSoundAndAlert", system.calls.first())
    }

    /** The app's code may wait for the answer, so there is one also when nothing was asked. */
    @Test
    fun askForNotificationPermission_withoutPushConsent_doesNotAsk() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())
        val answers = mutableListOf<Pair<Boolean, NSError?>>()

        CountlyPush.askForNotificationPermission(UNAuthorizationOptionSound) { granted, error -> answers += granted to error }

        assertEquals(emptyList(), system.calls)
        assertEquals(listOf<Pair<Boolean, NSError?>>(false to null), answers)
    }

    // A notification that arrives in the foreground

    @Test
    fun presentation_ofACountlyNotification_isBannerAndList() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())

        assertEquals(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList, CountlyPush.presentationOptions(notification()))
    }

    @Test
    fun presentation_whenTheAppTurnedItOff_isNone() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush().setShowNotificationsInForeground(false))

        assertEquals(UNNotificationPresentationOptionNone, CountlyPush.presentationOptions(notification()))
    }

    @Test
    fun presentation_ofANotificationThatIsNotCountlys_isNull() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush().setShowNotificationsInForeground(false))

        assertNull(CountlyPush.presentationOptions(notCountlys))
        assertNull(CountlyPush.presentationOptions(notification(id = null)))

        CountlyPush.init(CountlyConfigPush())
        assertNull(CountlyPush.presentationOptions(notCountlys))
    }

    // A tapped notification

    @Test
    fun response_defaultAction_recordsIndex0_opensTheLink() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(), UNNotificationDefaultActionIdentifier))

        val action = pushActions(countly).single()
        assertEquals("i", action.getString("p"))
        assertEquals("id-1", action.getString("i"))
        assertTrue(action.get("b") is Number, "the index is a number, as the Countly iOS SDK sends it")
        assertEquals(0, action.getInt("b"))
        assertEquals(listOf("open:https://example.com/offer"), system.calls)
    }

    @Test
    fun response_buttonAction_recordsItsIndex_opensItsLink() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier2"))
        assertTrue(CountlyPush.handleResponse(notification(), CountlyPush.ACTION_IDENTIFIER + "1"))

        assertEquals(listOf(2, 1), pushActions(countly).map { it.getInt("b") })
        assertEquals(listOf("open:https://example.com/2", "open:https://example.com/1"), system.calls)
    }

    @Test
    fun response_urlHandlerThatTakesTheLink_keepsTheSdkFromOpeningIt() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        val asked = mutableListOf<String>()
        CountlyPush.init(
            CountlyConfigPush().setNotificationButtonURLHandler { url ->
                asked += url
                url.endsWith("/offer")
            },
        )
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(), UNNotificationDefaultActionIdentifier))
        assertTrue(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier1"))

        assertEquals(listOf("https://example.com/offer", "https://example.com/1"), asked)
        assertEquals(listOf("open:https://example.com/1"), system.calls)
        assertEquals(listOf(0, 1), pushActions(countly).map { it.getInt("b") })
    }

    /** With allowed schemes set, the SDK opens no link of another scheme; the tap is recorded all the same. */
    @Test
    fun response_linkWithASchemeThatIsNotAllowed_isRecordedAndNotOpened() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush().setAllowedLinkSchemes(listOf("https")))
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(link = "myapp://orders/42"), UNNotificationDefaultActionIdentifier))
        assertTrue(CountlyPush.handleResponse(notification(link = "not a link"), UNNotificationDefaultActionIdentifier))
        assertTrue(CountlyPush.handleResponse(notification(link = "myapp://orders/42"), "CountlyActionIdentifier1"))

        assertEquals(listOf(0, 0, 1), pushActions(countly).map { it.getInt("b") })
        assertEquals(listOf("open:https://example.com/1"), system.calls)
    }

    /** A scheme is the same in capital and in small letters, in the list and in the link. */
    @Test
    fun response_linkWithAnAllowedScheme_isOpenedWhateverItsCase() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush().setAllowedLinkSchemes(listOf("HTTPS", "myapp")))
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(link = "https://example.com/offer"), UNNotificationDefaultActionIdentifier))
        assertTrue(CountlyPush.handleResponse(notification(link = "MyApp://orders/42"), UNNotificationDefaultActionIdentifier))

        assertEquals(listOf("open:https://example.com/offer", "open:MyApp://orders/42"), system.calls)
    }

    /** Without allowed schemes, or with the list taken back, every link is the system's to open. */
    @Test
    fun response_withoutAllowedSchemes_opensALinkOfAnyScheme() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush().setAllowedLinkSchemes(listOf("https")).setAllowedLinkSchemes(null))
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(link = "myapp://orders/42"), UNNotificationDefaultActionIdentifier))

        assertEquals(listOf("open:myapp://orders/42"), system.calls)
    }

    /** The app's own handler is asked about every link, as on Android: the allowed schemes are for what the SDK opens. */
    @Test
    fun response_urlHandler_isAskedAboutALinkWhoseSchemeIsNotAllowed() = runCountlyTest {
        Countly.sharedInstance().init(sdkConfig())
        val asked = mutableListOf<String>()
        CountlyPush.init(
            CountlyConfigPush().setAllowedLinkSchemes(listOf("https")).setNotificationButtonURLHandler { url ->
                asked += url
                false
            },
        )
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(link = "myapp://orders/42"), UNNotificationDefaultActionIdentifier))

        assertEquals(listOf("myapp://orders/42"), asked)
        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun response_withoutALink_recordsAndOpensNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        val asked = mutableListOf<String>()
        CountlyPush.init(CountlyConfigPush().setNotificationButtonURLHandler { url -> asked.add(url) })
        system.calls.clear()

        assertTrue(CountlyPush.handleResponse(notification(link = null), UNNotificationDefaultActionIdentifier))

        assertEquals(listOf(0), pushActions(countly).map { it.getInt("b") })
        assertEquals(emptyList(), system.calls)
        assertEquals(emptyList(), asked)
    }

    @Test
    fun response_ofANotificationThatIsNotCountlys_isFalse() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        assertFalse(CountlyPush.handleResponse(notCountlys, UNNotificationDefaultActionIdentifier))
        assertFalse(CountlyPush.handleResponse(notification(id = null), UNNotificationDefaultActionIdentifier))

        assertEquals(emptyList(), pushActions(countly))
        assertEquals(emptyList(), system.calls)
    }

    /** An action that is neither the tap on the notification nor one of its buttons is the app's or the system's. */
    @Test
    fun response_ofAnActionThatIsNotCountlys_isFalse() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        assertFalse(CountlyPush.handleResponse(notification(), UNNotificationDismissActionIdentifier))
        assertFalse(CountlyPush.handleResponse(notification(), "AppsOwnAction"))

        assertEquals(emptyList(), pushActions(countly))
        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun response_withoutPushConsent_isFalseAndRecordsNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())

        assertFalse(CountlyPush.handleResponse(notification(), UNNotificationDefaultActionIdentifier))

        countly.consent().giveConsent(push)
        assertEquals(emptyList(), pushActions(countly))
        assertEquals(listOf("register"), system.calls)
    }

    /** An action that names no button of the notification is none of its buttons: nothing was tapped that the server knows. */
    @Test
    fun response_buttonIndexWithoutAButton_isFalseAndRecordsNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        assertFalse(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier3"))
        assertFalse(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier0"))
        assertFalse(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier-1"))
        assertFalse(CountlyPush.handleResponse(notification(), "CountlyActionIdentifier"))
        assertFalse(CountlyPush.handleResponse(notification(), "CountlyActionIdentifierTwo"))
        assertFalse(CountlyPush.handleResponse(notification(buttons = null), "CountlyActionIdentifier1"))

        assertEquals(emptyList(), pushActions(countly))
        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun recordActionForNotification_recordsWithThePlatformI() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()

        CountlyPush.recordActionForNotification(notification(), 3)

        val action = pushActions(countly).single()
        assertEquals("i", action.getString("p"))
        assertEquals("id-1", action.getString("i"))
        assertEquals(3, action.getInt("b"))
        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun recordActionForNotification_withoutAnId_recordsNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())

        CountlyPush.recordActionForNotification(notCountlys, 1)
        CountlyPush.recordActionForNotification(notification(id = null), 1)

        assertEquals(emptyList(), pushActions(countly))
    }

    @Test
    fun recordActionForNotification_withoutPushConsent_recordsNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig().setRequiresConsent(true))
        CountlyPush.init(CountlyConfigPush())

        CountlyPush.recordActionForNotification(notification(), 1)

        countly.consent().giveConsent(push)
        assertEquals(emptyList(), pushActions(countly))
    }

    // What is not as it should be

    /** A payload is what a server sent: the parts that are not of the type they should be are left out. */
    @Test
    fun payloadOfTheWrongTypes_doesNotThrow() = runCountlyTest {
        val countly = Countly.sharedInstance().init(sdkConfig())
        CountlyPush.init(CountlyConfigPush())
        system.calls.clear()
        val default = UNNotificationDefaultActionIdentifier

        // the payload is a text, or its ID a number: the notification is not Countly's
        for (userInfo in listOf<Map<Any?, *>>(mapOf("c" to "text"), notification(id = 7), mapOf(7 to "c"))) {
            assertNull(CountlyPush.presentationOptions(userInfo))
            assertFalse(CountlyPush.handleResponse(userInfo, default))
            CountlyPush.recordActionForNotification(userInfo, 1)
        }
        assertEquals(emptyList(), pushActions(countly))

        // the buttons are a text: the notification has none
        assertFalse(CountlyPush.handleResponse(notification(buttons = "text"), "CountlyActionIdentifier1"))
        // one of the buttons is a text, or its link a number: the button has no link to open
        assertTrue(CountlyPush.handleResponse(notification(buttons = listOf("text", mapOf("l" to 7))), "CountlyActionIdentifier1"))
        assertTrue(CountlyPush.handleResponse(notification(buttons = listOf("text", mapOf("l" to 7))), "CountlyActionIdentifier2"))
        // the link is a number: the notification has none
        assertTrue(CountlyPush.handleResponse(notification(link = 7), default))

        assertEquals(listOf(1, 2, 0), pushActions(countly).map { it.getInt("b") })
        assertEquals(emptyList(), system.calls)
        assertEquals(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList, CountlyPush.presentationOptions(notification(link = 7, buttons = "text")))
    }

    /** Calls every function of the push code that the app forwards to, and gives what they answered. */
    private fun callEveryFunction(): List<Any?> {
        val answers = mutableListOf<Any?>()
        CountlyPush.onTokenRefresh(deviceToken)
        CountlyPush.onTokenError(null)
        CountlyPush.askForNotificationPermission(UNAuthorizationOptionSound) { granted, error -> answers += granted to error }
        answers += CountlyPush.presentationOptions(notification())
        answers += CountlyPush.handleResponse(notification(), UNNotificationDefaultActionIdentifier)
        CountlyPush.recordActionForNotification(notification(), 1)
        return answers
    }

    @Test
    fun everyFunction_beforeInit_isLoggedAndDoesNotThrow() = runCountlyTest {
        val functions = listOf("onTokenRefresh", "onTokenError", "askForNotificationPermission", "willPresent", "didReceive", "recordActionForNotification")
        val log = LogRecorder()

        // neither the SDK nor the push code is initialized
        Countly.sharedInstance().L.SetListener(log)
        assertEquals(listOf<Any?>(false to null, null, false), callEveryFunction())
        for (function in functions) {
            assertEquals(1, log.lines.count { "[CountlyPush, $function] CountlyPush is not initialized" in it.second }, function)
        }

        // the SDK is, the push code is not
        val server = testServer()
        val countly = Countly.sharedInstance().init(sdkConfig(server).setLogListener(log))
        assertEquals(listOf<Any?>(false to null, null, false), callEveryFunction())
        for (function in functions) {
            assertEquals(2, log.lines.count { "[CountlyPush, $function] CountlyPush is not initialized" in it.second }, function)
        }

        assertEquals(emptyList(), pushActions(countly))
        waitOutTheTokenDelay()
        assertEquals(emptyList(), sentTokens(server))
        assertEquals(emptyList(), system.calls)
    }

    /** The push code is initialized and the SDK is not, as after a halt: nothing is asked of the system or recorded. */
    @Test
    fun everyFunction_whileTheSdkIsNotInitialized_doesNotThrow() = runCountlyTest {
        CountlyPush.init(CountlyConfigPush())

        val banner = UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList
        assertEquals(listOf<Any?>(false to null, banner, false), callEveryFunction())

        assertEquals(emptyList(), system.calls)
    }

    /** The app's own code runs inside the push code's functions, which Swift calls: what it throws ends there. */
    @Test
    fun whatTheAppsCodeOrTheSystemThrows_isLoggedAndNotThrown() = runCountlyTest {
        val log = LogRecorder()
        val server = testServer()
        val countly = Countly.sharedInstance().init(sdkConfig(server).setLogListener(log))

        system.registrationFailure = IllegalStateException("no app")
        CountlyPush.init(CountlyConfigPush().setNotificationButtonURLHandler { throw IllegalStateException("the handler failed") })
        system.registrationFailure = null
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).count { "[CountlyPush, onPushConsent]" in it && "no app" in it })

        assertTrue(CountlyPush.handleResponse(notification(), UNNotificationDefaultActionIdentifier))
        assertEquals(listOf(0), pushActions(countly).map { it.getInt("b") })
        assertFalse(system.calls.any { it.startsWith("open:") })
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).count { "[CountlyPush, didReceive]" in it && "the handler failed" in it })

        system.allowed = false
        CountlyPush.onTokenRefresh(deviceToken)
        CountlyPush.askForNotificationPermission(0u) { _, _ -> throw IllegalStateException("the completion failed") }
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).count { "[CountlyPush, askForNotificationPermission]" in it && "the completion failed" in it })
        waitOutTheTokenDelay()
        assertEquals(listOf<Pair<String?, String?>>("0a1bff" to "0"), sentTokens(server))
    }
}
