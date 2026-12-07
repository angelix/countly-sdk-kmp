// Tests for the Android push code under Robolectric: decoding the data of a push message into a message with its
// link, buttons, large icon and collapse key, also when parts of the data are missing or malformed, and recording the
// action taken on a message, at once when the SDK is initialized and at its next init otherwise; and what the push
// config keeps of what the app sets. Ported from the Countly Android SDK's PushTests where they have a counterpart
// there.
package ly.count.kmp.sdk.messaging

import android.os.Parcel
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.cachedPushAction
import ly.count.kmp.sdk.messaging.PushTestSupport.pushActions
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.runCountlyTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushTests {
    private val twoButtons = """[{"t":"Button 1","l":"https:\/\/www.google111.com"},{"t":"Button 2","l":"https:\/\/www.google222.com"}]"""

    @AfterTest
    fun tearDown() {
        PushTestSupport.resetPush()
    }

    @Test
    fun decodeMessage() {
        //{c.b=[{"t":"Button 1","l":"https:\/\/www.google111.com"},{"t":"Button 2","l":"https:\/\/www.google222.com"}], c.i=5e56ae8c80171b2dc1154f3d, c.l=https://www.google333.com, sound=default, title=112, message=rewrwer}
        val values = mapOf(
            "c.b" to twoButtons,
            "c.i" to "5e56ae8c80171b2dc1154f3d",
            "c.l" to "https://www.google333.com",
            "sound" to "default",
            "title" to "112",
            "message" to "rewrwer",
        )

        val message = ModulePush.MessageImpl(values)

        assertEquals("5e56ae8c80171b2dc1154f3d", message.id())
        assertEquals("https://www.google333.com", message.link().toString())
        assertEquals("default", message.sound())
        assertEquals("112", message.title())
        assertEquals("rewrwer", message.message())

        val buttons = message.buttons()
        assertEquals(2, buttons.size)
        assertEquals(1, buttons[0].index())
        assertEquals("Button 1", buttons[0].title())
        assertEquals("https://www.google111.com", buttons[0].link().toString())

        assertEquals(2, buttons[1].index())
        assertEquals("Button 2", buttons[1].title())
        assertEquals("https://www.google222.com", buttons[1].link().toString())
    }

    /** The large icon ("c.li") and collapse key ("c.ck") sent by the server are exposed on the decoded message. */
    @Test
    fun decodeMessage_largeIconAndCollapseKey() {
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "c.li" to "https://example.com/icon.png", "c.ck" to "order-42"))!!

        assertEquals("https://example.com/icon.png", message.largeIcon())
        assertEquals("order-42", message.collapseKey())
    }

    /** Missing or blank large icon and collapse key values are reported as absent. */
    @Test
    fun decodeMessage_missingOrBlankLargeIconAndCollapseKey_null() {
        var message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d"))!!
        assertNull(message.largeIcon())
        assertNull(message.collapseKey())

        message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "c.li" to "  ", "c.ck" to ""))!!
        assertNull(message.largeIcon())
        assertNull(message.collapseKey())
    }

    /** The large icon and collapse key survive the parceling done when the message is handed to CountlyPushActivity. */
    @Test
    fun decodeMessage_largeIconAndCollapseKey_surviveParceling() {
        val values = mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "c.li" to "countly_test_large_icon", "c.ck" to "order-42")

        val restored = parceled(CountlyPush.decodeMessage(values)!!)

        assertEquals("countly_test_large_icon", restored.largeIcon())
        assertEquals("order-42", restored.collapseKey())
    }

    /** Writes [message] to a parcel and reads it back, as an intent that carries it does. */
    private fun parceled(message: CountlyPush.Message): CountlyPush.Message {
        val parcel = Parcel.obtain()
        try {
            message.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return ModulePush.MessageImpl.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun decodeMessage_everyValue_survivesParceling() {
        val values = mapOf(
            "c.b" to twoButtons,
            "c.i" to "5e56ae8c80171b2dc1154f3d",
            "c.l" to "https://www.google333.com",
            "c.m" to "https://example.com/picture.png",
            "sound" to "default",
            "badge" to "3",
            "title" to "112",
            "message" to "rewrwer",
            "mine" to "the app's own value",
        )

        val restored = parceled(CountlyPush.decodeMessage(values)!!)

        assertEquals("5e56ae8c80171b2dc1154f3d", restored.id())
        assertEquals("https://www.google333.com", restored.link().toString())
        assertEquals("https://example.com/picture.png", restored.media().toString())
        assertEquals("default", restored.sound())
        assertEquals(3, restored.badge())
        assertEquals("112", restored.title())
        assertEquals("rewrwer", restored.message())
        assertEquals(listOf("Button 1", "Button 2"), restored.buttons().map { it.title() })
        assertEquals(values.keys, restored.dataKeys())
        assertEquals("the app's own value", restored.data("mine"))
    }

    /** A parcel this class did not write, as another app could put into an intent, gives a message without data. */
    @Test
    fun messageFromAParcelOfAnotherShape_hasNoData() {
        for (size in listOf(1000, Int.MAX_VALUE, -1)) {
            val parcel = Parcel.obtain()
            try {
                parcel.writeInt(size)
                parcel.writeString("c.i")
                parcel.writeString("5e56ae8c80171b2dc1154f3d")
                parcel.setDataPosition(0)

                val message = ModulePush.MessageImpl.CREATOR.createFromParcel(parcel)

                assertNull(message.id(), "size $size")
                assertEquals(emptySet(), message.dataKeys(), "size $size")
            } finally {
                parcel.recycle()
            }
        }
    }

    /** The value says whether the parcel holds a file descriptor, which an intent may not carry. */
    @Test
    fun message_describesNoSpecialContents() {
        assertEquals(0, CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "title" to "112", "message" to "rewrwer"))!!.describeContents())
    }

    /** The hash code tells the pending intents of one message's notification from those of another's. */
    @Test
    fun messagesOfTheSameIdTitleAndText_haveTheSameHashCode() {
        val values = mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "title" to "112", "message" to "rewrwer")
        val hashCode = CountlyPush.decodeMessage(values)!!.hashCode()

        assertEquals(hashCode, CountlyPush.decodeMessage(values + ("sound" to "default"))!!.hashCode())
        assertEquals(hashCode, parceled(CountlyPush.decodeMessage(values)!!).hashCode())
        assertNotEquals(hashCode, CountlyPush.decodeMessage(values + ("c.i" to "5e56ae8c80171b2dc1154f3e"))!!.hashCode())
        assertNotEquals(hashCode, CountlyPush.decodeMessage(values + ("title" to "113"))!!.hashCode())
        assertNotEquals(hashCode, CountlyPush.decodeMessage(values + ("message" to "rewrwer!"))!!.hashCode())
    }

    @Test
    fun decodeMessage_nullData_givesNull() {
        assertNull(CountlyPush.decodeMessage(null))
    }

    /** Data without a message ID is not a Countly message. */
    @Test
    fun decodeMessage_withoutAnId_givesNull() {
        assertNull(CountlyPush.decodeMessage(mapOf("title" to "112", "message" to "rewrwer")))
        assertNull(CountlyPush.decodeMessage(emptyMap()))
    }

    @Test
    fun decodeMessage_buttonsThatAreNotAJsonArray_givesTheMessageWithoutButtons() {
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "title" to "112", "c.b" to "{not json"))

        assertNotNull(message)
        assertEquals("112", message.title())
        assertEquals(emptyList(), message.buttons())
    }

    /** A button needs a title and a link. The ones that have both keep the index of their place in the message. */
    @Test
    fun decodeMessage_buttonWithoutATitle_isLeftOut() {
        val buttons = """[{"l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"},{"t":"Button 3"}]"""

        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "c.b" to buttons))!!

        val button = message.buttons().single()
        assertEquals(2, button.index())
        assertEquals("Button 2", button.title())
        assertEquals("https://www.google222.com", button.link().toString())
    }

    @Test
    fun decodeMessage_badgeAndMediaThatAreNotANumberAndAUrl_areLeftOut() {
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "title" to "112", "badge" to "three", "c.m" to "not a url"))!!

        assertNull(message.badge())
        assertNull(message.media())
        assertEquals("112", message.title())
    }

    @Test
    fun message_givesTheDataItWasDecodedFrom() {
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "mine" to "the app's own value"))!!

        assertEquals(setOf("c.i", "mine"), message.dataKeys())
        assertTrue(message.has("mine"))
        assertFalse(message.has("yours"))
        assertEquals("the app's own value", message.data("mine"))
        assertNull(message.data("yours"))
    }

    @Test
    fun config_startsWithNothingChosenOrAllowed() {
        val cfg = CountlyConfigPush(application)

        assertNull(cfg.provider)
        assertEquals(emptySet(), cfg.allowedIntentClassNames)
        assertEquals(emptySet(), cfg.allowedIntentPackageNames)
        assertEquals(emptySet(), cfg.allowedIntentSchemes)
        assertFalse(cfg.useAdditionalIntentRedirectionChecks)
        assertNull(cfg.notificationButtonURLHandler)
    }

    @Test
    fun config_keepsTheNamesAndTheHandlerItIsGiven() {
        val handler = CountlyNotificationButtonURLHandler { _, _ -> true }

        val cfg = CountlyConfigPush(application)
            .setAllowedIntentClassNames(listOf("com.a.A", "com.a.A"))
            .setAllowedIntentPackageNames(listOf("com.a"))
            .setNotificationButtonURLHandler(handler)

        assertEquals(setOf("com.a.A"), cfg.allowedIntentClassNames)
        assertEquals(setOf("com.a"), cfg.allowedIntentPackageNames)
        assertEquals(handler, cfg.notificationButtonURLHandler)
        assertFalse(cfg.useAdditionalIntentRedirectionChecks)
    }

    /** A link's scheme is compared in lower case, so the allowed ones are kept that way. */
    @Test
    fun setAllowedIntentSchemes_keepsThemInLowerCase() {
        val cfg = CountlyConfigPush(application).setAllowedIntentSchemes(listOf("HTTPS", "MyApp"))
        assertEquals(setOf("https", "myapp"), cfg.allowedIntentSchemes)

        assertEquals(emptySet(), cfg.setAllowedIntentSchemes(null).allowedIntentSchemes)
    }

    @Test
    fun enableAdditionalIntentRedirectionChecks_turnsThemOn() {
        assertTrue(CountlyConfigPush(application).enableAdditionalIntentRedirectionChecks().useAdditionalIntentRedirectionChecks)
    }

    /** The one-call push convenience enables the checks and allow-lists the given classes. */
    @Test
    fun enableRecommendedSecuritySettings_push_appliesBundle() {
        val cfg = CountlyConfigPush(application).enableRecommendedSecuritySettings(listOf("com.a.A", "com.b.B"))

        assertTrue(cfg.useAdditionalIntentRedirectionChecks)
        assertTrue(cfg.allowedIntentClassNames.contains("com.a.A"))
        assertTrue(cfg.allowedIntentClassNames.contains("com.b.B"))
    }

    @Test
    fun recordAction_initialised_recordsTheActionEvent() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "msgIdA", "c.b" to twoButtons))!!

        message.recordAction(application)
        message.buttons()[1].recordAction(application)

        val (onTheMessage, onTheSecondButton) = pushActions(countly)
        assertEquals("a", onTheMessage.getString("p"))
        assertEquals("msgIdA", onTheMessage.getString("i"))
        assertEquals("0", onTheMessage.get("b"))
        assertEquals("a", onTheSecondButton.getString("p"))
        assertEquals("msgIdA", onTheSecondButton.getString("i"))
        assertEquals("2", onTheSecondButton.get("b"))
        assertEquals(listOf(null, null), cachedPushAction())
    }

    /** A message from a parcel can lack its ID, and an action without one could not be counted for any message. */
    @Test
    fun recordAction_ofAMessageWithoutAnId_recordsNothing() = runCountlyTest {
        val message = ModulePush.MessageImpl(mapOf("title" to "112"))

        message.recordAction(application)
        assertEquals(listOf(null, null), cachedPushAction())

        val countly = Countly.sharedInstance().init(pushConfig())
        message.recordAction(application, 1)
        assertEquals(emptyList(), pushActions(countly))
        assertEquals(listOf(null, null), cachedPushAction())
    }

    /** A tap can start the app's process without its init: the action waits in the push storage for the next one. */
    @Test
    fun recordAction_beforeInit_isCachedAndRecordedAtInit() = runCountlyTest {
        val message = CountlyPush.decodeMessage(mapOf("c.i" to "msgIdA", "c.b" to twoButtons))!!

        message.recordAction(application, 1)
        assertEquals(listOf("msgIdA", "1"), cachedPushAction())

        val countly = Countly.sharedInstance().init(pushConfig())
        val action = pushActions(countly).single()
        assertEquals("a", action.getString("p"))
        assertEquals("msgIdA", action.getString("i"))
        assertEquals("1", action.get("b"))
        assertEquals(listOf(null, null), cachedPushAction())
    }
}
