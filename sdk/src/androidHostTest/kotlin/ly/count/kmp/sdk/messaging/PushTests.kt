// Tests for the Android push code under Robolectric: decoding the data of a push message into a message with its
// link, buttons, large icon and collapse key, also when parts of the data are missing or malformed, and recording the
// action taken on a message, at once when the SDK is initialized and at its next init otherwise; what the push
// config keeps of what the app sets; and the guards of the push activity: which component an intent may start, which
// link may be opened, the app's own link handler, and the validation of the intent the activity is started with.
// Ported from the Countly Android SDK's PushTests where they have a counterpart there.
package ly.count.kmp.sdk.messaging

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Parcel
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.cachedPushAction
import ly.count.kmp.sdk.messaging.PushTestSupport.pushActions
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.runCountlyTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    /** What is not a button among the buttons is left out, and the buttons after it are still read. */
    @Test
    fun decodeMessage_buttonsEntryThatIsNotAButton_isLeftOutAndTheOnesAfterItAreRead() {
        val buttons = """[5,{"t":"Button 2","l":"https://www.google222.com"},"three",{"t":"Button 4","l":"https://www.google444.com"}]"""

        val message = CountlyPush.decodeMessage(mapOf("c.i" to "5e56ae8c80171b2dc1154f3d", "c.b" to buttons))!!

        assertEquals(listOf(2 to "Button 2", 4 to "Button 4"), message.buttons().map { it.index() to it.title() })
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

    private val ownPkg = "com.example.app"
    private val ownClass = "com.example.app.MainActivity"

    private fun comp(pkg: String, cls: String): ComponentName = ComponentName(pkg, cls)

    /**
     * A null component (implicit intent) cannot be validated and must not be trusted.
     * This also guards against the previous NPE on intent.getComponent().
     */
    @Test
    fun isComponentTrusted_nullComponent_notTrusted() {
        assertFalse(CountlyPushActivity.isComponentTrusted(null, listOf(ownClass), listOf(ownClass), ownPkg))
    }

    /** An exact package match plus an exact (fully-qualified) class match is trusted. */
    @Test
    fun isComponentTrusted_exactPackageAndClass_trusted() {
        assertTrue(CountlyPushActivity.isComponentTrusted(comp(ownPkg, ownClass), emptyList(), listOf(ownClass), ownPkg))
    }

    /**
     * The own package is always allowed for the package check, but the class must still be listed
     * exactly: an own-package class that is not in the class allow-list is not trusted (the
     * integrator must opt each target class in manually).
     */
    @Test
    fun isComponentTrusted_ownPackageButUnlistedClass_notTrusted() {
        assertFalse(CountlyPushActivity.isComponentTrusted(comp(ownPkg, ownClass), emptyList(), emptyList(), ownPkg))
    }

    /** A foreign package is never trusted, regardless of the class. */
    @Test
    fun isComponentTrusted_foreignPackage_notTrusted() {
        assertFalse(CountlyPushActivity.isComponentTrusted(comp("com.attacker", ownClass), emptyList(), listOf(ownClass), ownPkg))
    }

    /**
     * Matching is exact: neither a sub-package nor a deceptive sibling prefix of an allowed
     * package is trusted.
     */
    @Test
    fun isComponentTrusted_subOrPrefixPackage_notTrusted() {
        val pkgs = listOf("com.example.app")
        assertFalse(CountlyPushActivity.isComponentTrusted(comp("com.example.app.sub", "com.example.app.sub.A"), pkgs, listOf("com.example.app.sub.A"), ownPkg))
        assertFalse(CountlyPushActivity.isComponentTrusted(comp("com.example.appEvil", "com.example.appEvil.A"), pkgs, listOf("com.example.appEvil.A"), ownPkg))
    }

    /**
     * Matching is exact: a short (non-qualified) class name or a deceptive suffix does not match
     * the fully-qualified target class; only the exact FQN matches.
     */
    @Test
    fun isComponentTrusted_shortOrSuffixClass_notTrusted() {
        assertFalse(CountlyPushActivity.isComponentTrusted(comp(ownPkg, ownClass), emptyList(), listOf("MainActivity"), ownPkg))
        assertFalse(CountlyPushActivity.isComponentTrusted(comp(ownPkg, "com.evil.NotMainActivity"), emptyList(), listOf("MainActivity"), ownPkg))
        assertTrue(CountlyPushActivity.isComponentTrusted(comp(ownPkg, ownClass), emptyList(), listOf(ownClass), ownPkg))
    }

    /** An allowed package other than the own package, with its class listed exactly, is trusted. */
    @Test
    fun isComponentTrusted_allowedForeignPackageExactClass_trusted() {
        assertTrue(CountlyPushActivity.isComponentTrusted(comp("com.partner", "com.partner.Entry"), listOf("com.partner"), listOf("com.partner.Entry"), ownPkg))
    }

    /**
     * Null allow-lists must not crash; with no class list nothing is trusted (a class match is
     * always required, even for the own package), and a foreign package stays untrusted.
     */
    @Test
    fun isComponentTrusted_nullAllowLists_noCrash() {
        assertFalse(CountlyPushActivity.isComponentTrusted(comp(ownPkg, ownClass), null, null, ownPkg))
        assertFalse(CountlyPushActivity.isComponentTrusted(comp("com.attacker", "com.attacker.Evil"), null, null, ownPkg))
    }

    /** Default (no allow-list): http(s) and legitimate deep-link schemes are allowed. */
    @Test
    fun isLinkSchemeAllowed_defaultAllowsWebAndDeepLinks() {
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("https://countly.com/x"), null))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("http://example.com"), null))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("myapp://deep/link"), emptySet()))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("market://details?id=com.x"), null))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("tel:+1234567890"), null))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("mailto:a@b.com"), null))
    }

    /** Default (no allow-list): local-data and script schemes and a null/missing scheme are blocked. */
    @Test
    fun isLinkSchemeAllowed_defaultBlocksLocalAndScriptSchemes() {
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("file:///data/data/app/shared_prefs/secret.xml"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("content://app.provider/secret"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("javascript:alert(1)"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("jar:file:///x.apk!/a.html"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("data:text/html;base64,PHNjcmlwdD4x"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("FILE:///x"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(null, null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("/no/scheme/path"), null))
    }

    /**
     * Archive and intent-redirection schemes are blocked too, while "blob:" (a runtime-generated
     * asset of a page, never a notification link target) stays allowed.
     */
    @Test
    fun isLinkSchemeAllowed_defaultBlocksArchiveAndIntentSchemes() {
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("zip://archive/x"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("intent://x/y#Intent;scheme=https;package=com.evil;end"), null))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("INTENT://x/y"), null))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("blob:https://example.com/uuid"), null))
    }

    /**
     * Allow-list mode: only listed schemes pass (others blocked even if normally allowed), and an
     * explicitly listed otherwise-dangerous scheme is honored.
     */
    @Test
    fun isLinkSchemeAllowed_allowlistRestricts() {
        val allow = setOf("https", "myapp")
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("https://x.com"), allow))
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("myapp://x"), allow))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("http://x.com"), allow)) // not listed
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("market://x"), allow)) // not listed
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("file:///x"), allow)) // not listed
        // an explicitly allow-listed scheme is honored even if it is otherwise dangerous
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("content://x"), setOf("content")))
    }

    // ---- linkHandledByCustomHandler: null-safety against an un-initialized push config ----

    /**
     * Regression: tapping a push link must not NPE when CountlyPush has not been initialized in this
     * process (countlyConfigPush == null) — e.g. the notification is tapped after the app process
     * was killed. The handler check must return false (not crash), so the scheme guard then runs.
     */
    @Test
    fun linkHandledByCustomHandler_nullConfig_noCrashReturnsFalse() {
        CountlyPush.countlyConfigPush = null
        assertFalse(CountlyPushActivity.linkHandledByCustomHandler("https://x.com", application))
        assertFalse(CountlyPushActivity.linkHandledByCustomHandler("file:///etc/hosts", application))
    }

    /** With a config but no handler set, the link is not consumed (and no crash). */
    @Test
    fun linkHandledByCustomHandler_configWithoutHandler_returnsFalse() {
        CountlyPush.countlyConfigPush = CountlyConfigPush(application)
        assertFalse(CountlyPushActivity.linkHandledByCustomHandler("https://x.com", application))
    }

    /** A handler that claims the link returns true; one that declines returns false. */
    @Test
    fun linkHandledByCustomHandler_handlerDecision_isHonored() {
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { _, _ -> true }
        assertTrue(CountlyPushActivity.linkHandledByCustomHandler("https://x.com", application))

        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { _, _ -> false }
        assertFalse(CountlyPushActivity.linkHandledByCustomHandler("https://x.com", application))
    }

    // ---- config -> intent-extra wiring: enableAdditionalIntentRedirectionChecks() / setAllowedIntentSchemes() reach the guards ----

    /**
     * Pins the customer-facing wiring: the values createPushActivityIntent is given (sourced from
     * CountlyConfigPush at display time) must land on the built intent under the exact extra keys the
     * activity reads, and feed the guards. A key rename or value flip here would silently disable a
     * configured protection while every direct-arg guard test still passed.
     */
    @Test
    fun createPushActivityIntent_writesConfigExtras_consumedByGuards() {
        val msg = CountlyPush.decodeMessage(mapOf("c.i" to "wiring_test", "message" to "m"))!!

        // Explicit inner intent (the SDK test app has no launcher, so getLaunchIntentForPackage is null).
        val built = CountlyPush.createPushActivityIntent(
            application, msg, ownTargetInner(), 0,
            setOf("com.example.app.MainActivity"),
            setOf("com.example.app"),
            true,
            setOf("https"),
        )

        // enableAdditionalIntentRedirectionChecks() -> ADDITIONAL_INTENT_REDIRECTION_CHECKS=true on the intent
        assertTrue(built.getBooleanExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false))
        assertTrue(built.getStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES)!!.contains("com.example.app.MainActivity"))
        assertTrue(built.getStringArrayListExtra(CountlyPush.ALLOWED_PACKAGE_NAMES)!!.contains("com.example.app"))
        assertTrue(built.hasExtra(CountlyPush.EXTRA_INTENT))

        // setAllowedIntentSchemes(["https"]) -> the scheme allow-list reaches isLinkSchemeAllowed as an allow-list
        val schemes = built.getStringArrayListExtra(CountlyPush.ALLOWED_INTENT_SCHEMES)!!.toSet()
        assertTrue(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("https://x"), schemes))
        assertFalse(CountlyPushActivity.isLinkSchemeAllowed(Uri.parse("countly://x"), schemes))
    }

    // ---- validatePushIntent: the performPushAction guards (R1-R5) ----

    // An explicit intent at a component of our own package -> resolves to own package.
    private fun ownTargetInner(): Intent = Intent(application, CountlyPushActivity::class.java)

    private fun activityIntentWith(inner: Intent?): Intent {
        val act = Intent()
        if (inner != null) {
            act.putExtra(CountlyPush.EXTRA_INTENT, inner)
        }
        return act
    }

    /** R1: a push activity intent with no inner EXTRA_INTENT is rejected. */
    @Test
    fun validatePushIntent_nullInner_returnsNull() {
        assertNull(CountlyPushActivity.validatePushIntent(application, Intent(), null, application.packageName))
    }

    /** R4: an inner intent whose target is not our own package is rejected. */
    @Test
    fun validatePushIntent_crossAppTarget_returnsNull() {
        val browser = ComponentName("com.browser", "com.browser.Main")
        val opensWebLinks = IntentFilter(Intent.ACTION_VIEW)
        opensWebLinks.addCategory(Intent.CATEGORY_DEFAULT)
        opensWebLinks.addDataScheme("https")
        shadowOf(application.packageManager).addActivityIfNotPresent(browser)
        shadowOf(application.packageManager).addIntentFilterForActivity(browser, opensWebLinks)
        val act = activityIntentWith(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
        act.putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        assertNull(CountlyPushActivity.validatePushIntent(application, act, null, application.packageName))
    }

    /** R2: URI-grant flags on the inner intent are stripped, and the intent is returned (API 26+). */
    @Test
    fun validatePushIntent_uriGrantFlags_strippedAndReturned() {
        val inner = ownTargetInner()
        inner.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val act = activityIntentWith(inner)
        act.putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        val result = CountlyPushActivity.validatePushIntent(application, act, null, application.packageName)
        assertNotNull(result)
        assertEquals(0, result.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals(0, result.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    /** R3: a calling activity from a foreign package is rejected. */
    @Test
    fun validatePushIntent_untrustedCaller_returnsNull() {
        val act = activityIntentWith(ownTargetInner())
        act.putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        val foreignCaller = ComponentName("com.attacker", "com.attacker.Evil")
        assertNull(CountlyPushActivity.validatePushIntent(application, act, foreignCaller, application.packageName))
    }

    /** Happy path: own-package target with the additional checks disabled returns the inner intent. */
    @Test
    fun validatePushIntent_ownTargetChecksDisabled_returnsIntent() {
        val act = activityIntentWith(ownTargetInner())
        act.putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        assertNotNull(CountlyPushActivity.validatePushIntent(application, act, null, application.packageName))
    }

    /** R5 default-true: missing flag -> checks run -> own-package target with no class allow-list is rejected (the class must be opted in manually). */
    @Test
    fun validatePushIntent_defaultChecksNoAllowList_returnsNull() {
        val act = activityIntentWith(ownTargetInner()) // no ADDITIONAL_INTENT_REDIRECTION_CHECKS extra
        assertNull(CountlyPushActivity.validatePushIntent(application, act, null, application.packageName))
    }

    /** R5 pass: own-package target whose class is exactly allow-listed is returned. */
    @Test
    fun validatePushIntent_additionalChecksAllowlisted_returnsIntent() {
        val act = activityIntentWith(ownTargetInner())
        act.putStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES, arrayListOf(CountlyPushActivity::class.java.name))
        act.putStringArrayListExtra(CountlyPush.ALLOWED_PACKAGE_NAMES, arrayListOf(application.packageName))
        assertNotNull(CountlyPushActivity.validatePushIntent(application, act, null, application.packageName))
    }
}
