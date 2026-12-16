// Tests for the activity a tapped push notification starts, under Robolectric. A tap records the action, removes the
// notification and opens the message's link, the link of the tapped button, or the app's own intent; a link opens
// only when its scheme is allowed and the app's link handler did not take it; the app's intent starts only where the
// app's configuration allows; and an intent this code did not build, with extras that are missing, of another type or
// unreadable, starts nothing and does not crash the app. The intents are read back from a parcel, as a notification
// delivers them.
package ly.count.kmp.sdk.messaging

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.cachedPushAction
import ly.count.kmp.sdk.messaging.PushTestSupport.pushActions
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.runCountlyTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An activity of the app, which a notification may open. */
class AppActivity : Activity()

/** A value in an intent that fails when it is read back from a parcel. */
class Unreadable : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(1)
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<Unreadable> = object : Parcelable.Creator<Unreadable> {
            override fun createFromParcel(source: Parcel): Unreadable = throw IllegalStateException("cannot be read")

            override fun newArray(size: Int): Array<Unreadable?> = arrayOfNulls(size)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CountlyPushActivityTest {
    private val twoButtons = """[{"t":"Button 1","l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"}]"""
    private val manager: NotificationManager get() = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @AfterTest
    fun tearDown() {
        PushTestSupport.resetPush()
    }

    /** The message "msgIdA" with [data] beside its ID. */
    private fun message(vararg data: Pair<String, String>): CountlyPush.Message = CountlyPush.decodeMessage(mapOf("c.i" to "msgIdA", *data))!!

    /** The intent of the app that a notification starts when its message has no link. */
    private fun appIntent(): Intent = Intent(application, AppActivity::class.java).putExtra("mine", "the app's own value")

    /** [intent] as an activity gets it from a notification: read back from a parcel. */
    private fun parceled(intent: Intent): Intent {
        val parcel = Parcel.obtain()
        try {
            intent.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return Intent.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    /** The intent the notification of [message] starts the push activity with for the action [index]. */
    private fun tapIntent(
        message: CountlyPush.Message,
        index: Int = 0,
        notificationIntent: Intent? = appIntent(),
        allowedClassNames: Set<String> = emptySet(),
        additionalChecks: Boolean = false,
        allowedSchemes: Set<String> = emptySet(),
    ): Intent = parceled(CountlyPush.createPushActivityIntent(application, message, notificationIntent, index, allowedClassNames, emptySet(), additionalChecks, allowedSchemes))

    /** Starts the push activity with [intent] and gives it back after its creation. */
    private fun tap(intent: Intent): CountlyPushActivity = Robolectric.buildActivity(CountlyPushActivity::class.java, intent).create().get()

    /** The intents of the activities started since the last call, in the order they were started. */
    private fun startedActivities(): List<Intent> = generateSequence { shadowOf(application).nextStartedActivity }.toList().reversed()

    /** Makes the activity [component] one the system finds for the intents [filter] matches. */
    private fun install(component: ComponentName, filter: IntentFilter) {
        val packageManager = shadowOf(application.packageManager)
        packageManager.addActivityIfNotPresent(component)
        packageManager.addIntentFilterForActivity(component, filter)
    }

    /** Makes the activity [component] the one that opens links of [scheme]. */
    private fun opensLinksOf(scheme: String, component: ComponentName) {
        val filter = IntentFilter(Intent.ACTION_VIEW)
        filter.addCategory(Intent.CATEGORY_DEFAULT)
        filter.addDataScheme(scheme)
        install(component, filter)
    }

    private fun notification(): Notification = Notification.Builder(application, CountlyPush.CHANNEL_ID).setSmallIcon(android.R.drawable.ic_dialog_info).build()

    /**
     * The push activity's task is named after the app, so two apps with the SDK do not share one. These tests run
     * without the SDK's manifest, so the declaration itself is read.
     */
    @Test
    fun taskAffinity_isNamedAfterTheApp() {
        val android = "http://schemas.android.com/apk/res/android"
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        val activities = factory.newDocumentBuilder().parse(File("src/androidMain/AndroidManifest.xml")).getElementsByTagName("activity")
        val pushActivity = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == CountlyPushActivity::class.java.name }

        assertEquals("\${applicationId}.CountlyPushActivity", pushActivity.getAttributeNS(android, "taskAffinity"))
    }

    @Test
    fun tapOnTheBody_recordsTheAction_removesTheNotification_opensTheLink() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = message("c.l" to "https://example.com/offer", "c.b" to twoButtons)
        manager.notify(message.id()!!.hashCode(), notification())

        val activity = tap(tapIntent(message))

        assertTrue(activity.isFinishing)
        val action = pushActions(countly).single()
        assertEquals("a", action.getString("p"))
        assertEquals("msgIdA", action.getString("i"))
        assertEquals("0", action.get("b"))
        assertEquals(0, manager.activeNotifications.size)
        val started = startedActivities().single()
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse("https://example.com/offer"), started.data)
        assertEquals(Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK, started.flags)
        assertFalse(started.hasExtra(CountlyPush.EXTRA_MESSAGE))
    }

    /** A button the message could not be decoded with has no place in its buttons, but keeps its index. */
    @Test
    fun tapOnAButton_recordsItsIndex_opensItsLink() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = message("c.l" to "https://example.com/offer", "c.b" to """[{"l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"}]""")

        val activity = tap(tapIntent(message, index = 2))

        assertTrue(activity.isFinishing)
        assertEquals("2", pushActions(countly).single().get("b"))
        val started = startedActivities().single()
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse("https://www.google222.com"), started.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, started.flags)
    }

    @Test
    fun messageWithoutALink_startsTheAppsIntent() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = message("title" to "112")

        tap(tapIntent(message))

        assertEquals("0", pushActions(countly).single().get("b"))
        val started = startedActivities().single()
        assertEquals(ComponentName(application, AppActivity::class.java), started.component)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, started.flags)
        assertEquals("the app's own value", started.getStringExtra("mine"))
        assertEquals(0, started.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
        val handedOver = started.getBundleExtra(CountlyPush.EXTRA_MESSAGE)!!.getParcelable(CountlyPush.EXTRA_MESSAGE, CountlyPush.Message::class.java)
        assertEquals("msgIdA", handedOver!!.id())
    }

    @Test
    fun messageWithoutALink_withoutAnIntentOfTheApp_startsItsLaunchIntent() {
        install(ComponentName(application, AppActivity::class.java), IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })

        tap(tapIntent(message("title" to "112"), notificationIntent = null))

        val started = startedActivities().single()
        assertEquals(ComponentName(application, AppActivity::class.java), started.component)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertEquals(0, started.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
    }

    /** An app without an activity in its launcher has nothing to start, when the notification was given no intent. */
    @Test
    fun messageWithoutALink_inAnAppWithoutALaunchIntent_startsNothing() {
        val activity = tap(tapIntent(message("title" to "112"), notificationIntent = null))

        assertTrue(activity.isFinishing)
        assertEquals(emptyList(), startedActivities())
    }

    @Test
    fun linkWithASchemeThatIsNotAllowed_isNotOpened() {
        tap(tapIntent(message("c.l" to "javascript:alert(1)")))
        assertEquals(emptyList(), startedActivities())

        tap(tapIntent(message("c.l" to "myapp://orders/42"), allowedSchemes = setOf("https")))
        assertEquals(emptyList(), startedActivities())

        tap(tapIntent(message("c.b" to """[{"t":"Button 1","l":"file:///data/data/app/secret.xml"}]"""), index = 1))
        assertEquals(emptyList(), startedActivities())

        tap(tapIntent(message("c.l" to "https://example.com/offer"), allowedSchemes = setOf("https")))
        assertEquals(Uri.parse("https://example.com/offer"), startedActivities().single().data)
    }

    @Test
    fun urlHandlerThatTakesTheLink_keepsTheSdkFromOpeningIt() {
        val seen = mutableListOf<String>()
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { url, _ -> seen.add(url) }
        val message = message("c.l" to "https://example.com/offer", "c.b" to twoButtons)

        tap(tapIntent(message))
        tap(tapIntent(message, index = 1))

        assertEquals(listOf("https://example.com/offer", "https://www.google111.com"), seen)
        assertEquals(emptyList(), startedActivities())
    }

    @Test
    fun urlHandlerThatLeavesTheLink_letsTheSdkOpenIt() {
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { _, _ -> false }

        tap(tapIntent(message("c.l" to "https://example.com/offer")))

        assertEquals(Uri.parse("https://example.com/offer"), startedActivities().single().data)
    }

    /** The handler is the app's code, called while a notification is being tapped. */
    @Test
    fun urlHandlerThatThrows_doesNotCrashTheTap() {
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { _, _ -> throw IllegalStateException("the app's handler fails") }

        val activity = tap(tapIntent(message("c.l" to "https://example.com/offer")))

        assertTrue(activity.isFinishing)
        assertEquals(emptyList(), startedActivities())
    }

    @Test
    fun linkThatNoAppOpens_doesNotCrashTheTap() {
        shadowOf(application).checkActivities(true)

        val activity = tap(tapIntent(message("c.l" to "myapp://orders/42")))

        assertTrue(activity.isFinishing)
        assertEquals(listOf("msgIdA", "0"), cachedPushAction())
    }

    /** With the additional checks the app names each activity a notification may start; nothing is recorded for another. */
    @Test
    fun intentToAClassThatIsNotAllowed_isNotStarted() {
        val message = message("title" to "112")

        tap(tapIntent(message, additionalChecks = true, allowedClassNames = setOf("ly.count.kmp.sdk.messaging.OtherActivity")))
        assertEquals(emptyList(), startedActivities())
        assertEquals(listOf(null, null), cachedPushAction())

        tap(tapIntent(message, additionalChecks = true, allowedClassNames = setOf(AppActivity::class.java.name)))
        assertEquals(ComponentName(application, AppActivity::class.java), startedActivities().single().component)
        assertEquals(listOf("msgIdA", "0"), cachedPushAction())
    }

    /** An intent of another app's activity is not one the app's notification may start. */
    @Test
    fun intentToAnotherApp_isNotStarted() {
        val elsewhere = Intent().setComponent(ComponentName("com.attacker", "com.attacker.Evil"))

        tap(tapIntent(message("title" to "112"), notificationIntent = elsewhere))

        assertEquals(emptyList(), startedActivities())
        assertEquals(listOf(null, null), cachedPushAction())
    }

    @Test
    fun startedWithoutAMessage_finishesAndStartsNothing() {
        val withoutExtras = Intent(application, CountlyPushActivity::class.java)
        val withoutAMessage = Intent(withoutExtras).putExtra(CountlyPush.EXTRA_INTENT, appIntent()).putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        val withAnEmptyBundle = Intent(withoutExtras).putExtra(CountlyPush.EXTRA_INTENT, appIntent().putExtra(CountlyPush.EXTRA_MESSAGE, Bundle()))
            .putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)

        for (intent in listOf(withoutExtras, withoutAMessage, withAnEmptyBundle)) {
            val activity = tap(parceled(intent))

            assertTrue(activity.isFinishing)
            assertEquals(emptyList(), startedActivities())
            assertEquals(listOf(null, null), cachedPushAction())
        }
    }

    /** Review focus: the activity is not exported, but what reaches it is still read as if anyone had sent it. */
    @Test
    fun startedWithExtrasOfTheWrongType_finishesAndStartsNothing() {
        val base = Intent(application, CountlyPushActivity::class.java).putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)
        val aString = "not what belongs here"
        val messageBundleOf = { value: Bundle.() -> Unit -> Intent(base).putExtra(CountlyPush.EXTRA_INTENT, appIntent().putExtra(CountlyPush.EXTRA_MESSAGE, Bundle().apply(value))) }
        val appIntentWithAMessage = { appIntent().putExtra(CountlyPush.EXTRA_MESSAGE, Bundle().apply { putParcelable(CountlyPush.EXTRA_MESSAGE, message()) }) }
        val intents = mapOf(
            "the intent is a string" to Intent(base).putExtra(CountlyPush.EXTRA_INTENT, aString),
            "the intent is a bundle" to Intent(base).putExtra(CountlyPush.EXTRA_INTENT, Bundle()),
            "the message bundle is a string" to Intent(base).putExtra(CountlyPush.EXTRA_INTENT, appIntent().putExtra(CountlyPush.EXTRA_MESSAGE, aString)),
            "the message is a string" to messageBundleOf { putString(CountlyPush.EXTRA_MESSAGE, aString) },
            "the message is an intent" to messageBundleOf { putParcelable(CountlyPush.EXTRA_MESSAGE, Intent()) },
            "the action index is a string" to Intent(base).putExtra(CountlyPush.EXTRA_INTENT, appIntentWithAMessage().putExtra(CountlyPush.EXTRA_ACTION_INDEX, "1")),
            "the allow-lists are strings" to Intent(base).putExtra(CountlyPush.EXTRA_INTENT, appIntentWithAMessage())
                .putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, "true")
                .putExtra(CountlyPush.ALLOWED_CLASS_NAMES, AppActivity::class.java.name)
                .putExtra(CountlyPush.ALLOWED_PACKAGE_NAMES, application.packageName),
        )

        for ((what, intent) in intents) {
            val activity = tap(parceled(intent))

            assertTrue(activity.isFinishing, what)
            assertEquals(emptyList(), startedActivities(), what)
            assertEquals(listOf(null, null), cachedPushAction(), what)
        }
    }

    @Test
    fun startedWithAnExtraThatCannotBeRead_finishesAndStartsNothing() {
        val intent = Intent(application, CountlyPushActivity::class.java).putExtra(CountlyPush.EXTRA_INTENT, Unreadable())

        val activity = tap(parceled(intent))

        assertTrue(activity.isFinishing)
        assertEquals(emptyList(), startedActivities())
        assertEquals(listOf(null, null), cachedPushAction())
    }

    /** Review focus: an index that names none of the message's buttons is not an action on the message. */
    @Test
    fun actionIndexWithoutAButton_recordsAndStartsNothing() {
        val message = message("c.l" to "https://example.com/offer", "c.b" to twoButtons)

        for (index in listOf(3, -1, Int.MAX_VALUE)) {
            val activity = tap(tapIntent(message, index = index))

            assertTrue(activity.isFinishing, "index $index")
            assertEquals(emptyList(), startedActivities(), "index $index")
            assertEquals(listOf(null, null), cachedPushAction(), "index $index")
        }
    }

    /** The SDK's own intents always carry the index; one without it is taken as a tap on the notification itself. */
    @Test
    fun intentWithoutAnActionIndex_isATapOnTheBody() {
        val inner = appIntent().putExtra(CountlyPush.EXTRA_MESSAGE, Bundle().apply { putParcelable(CountlyPush.EXTRA_MESSAGE, message()) })
        val intent = Intent(application, CountlyPushActivity::class.java).putExtra(CountlyPush.EXTRA_INTENT, inner)
            .putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)

        tap(parceled(intent))

        assertEquals(ComponentName(application, AppActivity::class.java), startedActivities().single().component)
        assertEquals(listOf("msgIdA", "0"), cachedPushAction())
    }

    @Test
    fun everyStart_finishesTheActivity() {
        assertTrue(tap(tapIntent(message("c.l" to "https://example.com/offer"))).isFinishing)
        assertTrue(tap(tapIntent(message("title" to "112"))).isFinishing)
        assertTrue(tap(Intent(application, CountlyPushActivity::class.java)).isFinishing)
    }

    /** From Android 12 on the system closes the notification shade itself and does not let an app do it. */
    @Test
    fun tap_closesTheNotificationShade_onlyBeforeAndroid12() {
        val message = message("c.l" to "https://example.com/offer")
        val closeSystemDialogs = "android.intent.action.CLOSE_SYSTEM_DIALOGS"

        tap(tapIntent(message))
        assertFalse(shadowOf(application).broadcastIntents.any { it.action == closeSystemDialogs })

        val sdk = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.R)
        try {
            tap(tapIntent(message))
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)
        }
        assertTrue(shadowOf(application).broadcastIntents.any { it.action == closeSystemDialogs })
    }

    @Test
    fun createPushActivityIntent_namesThePushActivityOfTheApp() {
        val built = CountlyPush.createPushActivityIntent(application, message(), appIntent(), 0, emptySet(), emptySet(), false, emptySet())

        assertEquals(ComponentName(application, CountlyPushActivity::class.java), built.component)
        assertEquals(application.packageName, built.`package`)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, built.flags)
    }

    /** One intent of the app serves the body and every button of a notification. */
    @Test
    fun createPushActivityIntent_leavesTheAppsIntentAsItIs() {
        val appIntent = appIntent()
        val message = message("c.b" to twoButtons)

        val forTheBody = CountlyPush.createPushActivityIntent(application, message, appIntent, 0, emptySet(), emptySet(), false, emptySet())
        CountlyPush.createPushActivityIntent(application, message, appIntent, 2, emptySet(), emptySet(), false, emptySet())

        assertEquals(setOf("mine"), appIntent.extras!!.keySet())
        assertEquals(0, forTheBody.getParcelableExtra(CountlyPush.EXTRA_INTENT, Intent::class.java)!!.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
    }

    /** A link the app itself opens gets the message, so the app can tell which notification brought the user. */
    @Test
    fun forwardPayloadIfOwnApp_handsTheMessageOnlyToTheAppItself() {
        opensLinksOf("myapp", ComponentName(application, AppActivity::class.java))
        opensLinksOf("https", ComponentName("com.browser", "com.browser.Main"))
        val bundle = Bundle().apply { putParcelable(CountlyPush.EXTRA_MESSAGE, message()) }

        val toTheApp = Intent(Intent.ACTION_VIEW, Uri.parse("myapp://orders/42"))
        CountlyPush.forwardPayloadIfOwnApp(application, toTheApp, bundle, 2)
        assertEquals(bundle, toTheApp.getBundleExtra(CountlyPush.EXTRA_MESSAGE))
        assertEquals(2, toTheApp.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
        assertEquals(ComponentName(application, AppActivity::class.java), toTheApp.component)

        val toABrowser = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/offer"))
        CountlyPush.forwardPayloadIfOwnApp(application, toABrowser, bundle, 2)
        assertNull(toABrowser.extras)
        assertNull(toABrowser.component)

        val toNoApp = Intent(Intent.ACTION_VIEW, Uri.parse("other://x"))
        CountlyPush.forwardPayloadIfOwnApp(application, toNoApp, bundle, 2)
        assertNull(toNoApp.extras)
    }

    /**
     * The message goes to the activity of the app that was found for the link and to no other: an app the system
     * does not show to this one can open the same links, and would be offered them when the link is started.
     */
    @Test
    fun tapOnALinkTheAppOpens_handsItTheMessage() {
        opensLinksOf("myapp", ComponentName(application, AppActivity::class.java))

        tap(tapIntent(message("c.l" to "myapp://orders/42")))

        val started = startedActivities().single()
        assertEquals(ComponentName(application, AppActivity::class.java), started.component)
        assertEquals(Uri.parse("myapp://orders/42"), started.data)
        assertNotNull(started.getBundleExtra(CountlyPush.EXTRA_MESSAGE))
        assertEquals(0, started.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
    }

    @Test
    fun cancelNotification_removesTheNotificationOfTheMessage() {
        val byId = message()
        val byCollapseKey = message("c.ck" to "order-42")
        manager.notify(byId.id()!!.hashCode(), notification())
        manager.notify(CountlyPush.COLLAPSE_TAG_PREFIX + "order-42", CountlyPush.COLLAPSE_NOTIFICATION_ID, notification())
        manager.notify(7, notification())

        CountlyPush.cancelNotification(manager, byCollapseKey)
        assertEquals(setOf(byId.id()!!.hashCode(), 7), manager.activeNotifications.map { it.id }.toSet())

        CountlyPush.cancelNotification(manager, byId)
        assertEquals(listOf(7), manager.activeNotifications.map { it.id })
    }

    /** The intent that was checked is the one that is started: it cannot resolve to another activity afterwards. */
    @Test
    fun validatePushIntent_intentWithoutAComponentThatTheAppOpens_isPinnedToItsActivity() {
        opensLinksOf("myapp", ComponentName(application, AppActivity::class.java))
        val activityIntent = Intent().putExtra(CountlyPush.EXTRA_INTENT, Intent(Intent.ACTION_VIEW, Uri.parse("myapp://orders/42")))
            .putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)

        val validated = CountlyPushActivity.validatePushIntent(application, activityIntent, null, application.packageName)

        assertEquals(ComponentName(application, AppActivity::class.java), validated!!.component)
    }

    /** The flags that widen a grant are taken away with the grant. */
    @Test
    @Config(sdk = [24, 35])
    fun validatePushIntent_everyUriGrantFlag_isStripped() {
        val grants = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        val activityIntent = Intent().putExtra(CountlyPush.EXTRA_INTENT, appIntent().addFlags(grants or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            .putExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false)

        val validated = CountlyPushActivity.validatePushIntent(application, activityIntent, null, application.packageName)

        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, validated!!.flags)
    }
}
