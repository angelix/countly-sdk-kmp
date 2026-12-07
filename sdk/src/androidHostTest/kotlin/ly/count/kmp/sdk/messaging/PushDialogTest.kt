// Tests for showing a push message while the app is in the foreground, under Robolectric: as a dialog over the
// activity that was started last, with the message's picture, its link behind an OK button or its own buttons; a
// button records its action and opens its link only where the app's push configuration allows; and a message goes
// to a notification when the app is in the background or has no started activity. The dialogs are read from
// Robolectric's record of the dialogs shown.
package ly.count.kmp.sdk.messaging

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Looper
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.pushActions
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.runCountlyTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Another activity of the app. */
class OtherAppActivity : Activity()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PushDialogTest {
    private val icon = android.R.drawable.ic_dialog_info
    private val twoButtons = """[{"t":"Button 1","l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"}]"""
    private val manager: NotificationManager get() = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @BeforeTest
    fun setUp() {
        manager.createNotificationChannel(NotificationChannel(CountlyPush.CHANNEL_ID, "Countly test", NotificationManager.IMPORTANCE_DEFAULT))
        PushTestSupport.runBackgroundWorkInline()
    }

    @AfterTest
    fun tearDown() {
        PushTestSupport.resetPush()
    }

    /** The message "id-1" with [data] beside its ID. */
    private fun message(vararg data: Pair<String, String>): CountlyPush.Message = CountlyPush.decodeMessage(mapOf("c.i" to "id-1", *data))!!

    /** Runs what the main thread has to do: a dialog is built and its buttons act there. */
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun <T : Activity> started(activity: Class<T>): ActivityController<T> = Robolectric.buildActivity(activity).setup()

    /** Makes the system report the app's process [processName] as one the user sees, or as one in the background. */
    private fun appIsInTheForeground(foreground: Boolean, processName: String = application.packageName) {
        val process = ActivityManager.RunningAppProcessInfo()
        process.processName = processName
        process.importance = if (foreground) ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND else ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE
        shadowOf(application.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).setProcesses(listOf(process))
    }

    /** The dialog shown last, after the main thread has done its work. */
    private fun shownDialog(): AlertDialog? {
        idle()
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    /** The activity [dialog] is shown over. */
    private fun activityOf(dialog: AlertDialog): Context = (dialog.context as ContextWrapper).baseContext

    private fun click(dialog: AlertDialog, button: Int) {
        dialog.getButton(button).performClick()
        idle()
    }

    /** The intents of the activities started since the last call, in the order they were started. */
    private fun startedActivities(): List<Intent> = generateSequence { shadowOf(application).nextStartedActivity }.toList().reversed()

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        return bytes.toByteArray()
    }

    /** A message that has only its text is counted as acted on when its dialog is shown: there is nothing to tap. */
    @Test
    fun foregroundMessage_isShownAsADialogOverTheCurrentActivity() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        val activity = started(AppActivity::class.java).get()
        appIsInTheForeground(true)

        assertEquals(true, CountlyPush.displayMessage(application, mapOf("c.i" to "id-1", "title" to "A title", "message" to "A message"), icon, null))

        val dialog = shownDialog()!!
        assertTrue(dialog.isShowing)
        assertSame(activity, activityOf(dialog))
        assertEquals("A title", shadowOf(dialog).title)
        assertEquals("A message", shadowOf(dialog).message)
        assertEquals(0, manager.activeNotifications.size)
        assertEquals("0", pushActions(countly).single().get("b"))
    }

    @Test
    fun displayMessage_inTheBackground_postsANotification() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        started(AppActivity::class.java)
        appIsInTheForeground(false)

        assertEquals(true, CountlyPush.displayMessage(application, message("title" to "A title", "message" to "A message"), icon, Intent(application, AppActivity::class.java)))

        assertNull(shownDialog())
        assertEquals(1, manager.activeNotifications.size)
    }

    /** The app is in the foreground when its main process is: another process of the app does not make it so. */
    @Test
    fun displayMessage_whenOnlyAnotherProcessOfTheAppIsInTheForeground_postsANotification() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        started(AppActivity::class.java)
        appIsInTheForeground(true, application.packageName + ":push")

        assertEquals(true, CountlyPush.displayMessage(application, message("message" to "A message"), icon, Intent(application, AppActivity::class.java)))

        assertNull(shownDialog())
        assertEquals(1, manager.activeNotifications.size)
    }

    /** The activity a dialog goes over is the one started last that has not stopped. */
    @Test
    fun foregroundMessage_goesOverTheActivityStartedLast_andToANotificationWithoutOne() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        appIsInTheForeground(true)
        val first = started(AppActivity::class.java)
        val second = started(OtherAppActivity::class.java)
        first.pause().stop()

        CountlyPush.displayMessage(application, message("message" to "A message", "c.b" to twoButtons), icon, null)
        assertSame(second.get(), activityOf(shownDialog()!!))

        second.pause().stop()
        ShadowAlertDialog.reset()
        CountlyPush.displayMessage(application, message("message" to "A message", "c.b" to twoButtons), icon, Intent(application, AppActivity::class.java))
        assertNull(shownDialog())
        assertEquals(1, manager.activeNotifications.size)
    }

    /** Before CountlyPush.init no activity is known, so a message goes to a notification. */
    @Test
    fun foregroundMessage_beforeCountlyPushInit_postsANotification() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        started(AppActivity::class.java)
        appIsInTheForeground(true)

        assertEquals(true, CountlyPush.displayMessage(application, message("message" to "A message"), icon, Intent(application, AppActivity::class.java)))

        assertNull(shownDialog())
        assertEquals(1, manager.activeNotifications.size)
    }

    @Test
    fun dialogButton_recordsItsActionAndOpensItsLink() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val message = message("title" to "A title", "message" to "A message", "c.b" to twoButtons)

        assertEquals(true, CountlyPush.displayDialog(activity, message))
        val dialog = shownDialog()!!
        assertEquals("Button 1", dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text)
        assertEquals("Button 2", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text)
        assertEquals(emptyList(), pushActions(countly))

        click(dialog, AlertDialog.BUTTON_POSITIVE)
        assertFalse(dialog.isShowing)
        val second = startedActivities().single()
        assertEquals(Intent.ACTION_VIEW, second.action)
        assertEquals(Uri.parse("https://www.google222.com"), second.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, second.flags)
        assertNull(second.extras)

        CountlyPush.displayDialog(activity, message)
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)
        assertEquals(Uri.parse("https://www.google111.com"), startedActivities().single().data)

        assertEquals(listOf("2", "1"), pushActions(countly).map { it.get("b") })
    }

    /** A message with one button has no second one to show. */
    @Test
    fun dialogOfAMessageWithOneButton_hasThatButtonAlone() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = message("message" to "A message", "c.b" to """[{"t":"Button 1","l":"https://www.google111.com"}]""")

        CountlyPush.displayDialog(started(AppActivity::class.java).get(), message)
        val dialog = shownDialog()!!
        assertEquals("Button 1", dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text)
        assertEquals("", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())

        click(dialog, AlertDialog.BUTTON_NEUTRAL)
        assertEquals(Uri.parse("https://www.google111.com"), startedActivities().single().data)
        assertEquals("1", pushActions(countly).single().get("b"))
    }

    /** A button keeps its own index when one before it could not be decoded. */
    @Test
    fun dialogButtons_afterOneThatCouldNotBeDecoded_recordTheirOwnIndexes() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val buttons = """[{"l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"},{"t":"Button 3","l":"https://www.google333.com"}]"""
        val message = message("message" to "A message", "c.b" to buttons)

        CountlyPush.displayDialog(activity, message)
        val dialog = shownDialog()!!
        assertEquals("Button 2", dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text)
        assertEquals("Button 3", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text)
        click(dialog, AlertDialog.BUTTON_POSITIVE)
        CountlyPush.displayDialog(activity, message)
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)

        assertEquals(listOf("3", "2"), pushActions(countly).map { it.get("b") })
        assertEquals(listOf("https://www.google333.com", "https://www.google222.com"), startedActivities().map { it.dataString })
    }

    /** A link the app itself opens gets the message, as it does from a notification. */
    @Test
    fun dialogButton_withALinkTheAppOpens_handsItTheMessage() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val component = android.content.ComponentName(application, OtherAppActivity::class.java)
        val filter = android.content.IntentFilter(Intent.ACTION_VIEW)
        filter.addCategory(Intent.CATEGORY_DEFAULT)
        filter.addDataScheme("myapp")
        shadowOf(application.packageManager).addActivityIfNotPresent(component)
        shadowOf(application.packageManager).addIntentFilterForActivity(component, filter)
        val message = message("message" to "A message", "c.b" to """[{"t":"Button 1","l":"myapp://orders/42"}]""")

        CountlyPush.displayDialog(started(AppActivity::class.java).get(), message)
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)

        val started = startedActivities().single()
        assertEquals(component, started.component)
        assertEquals(1, started.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
        assertEquals("id-1", started.getBundleExtra(CountlyPush.EXTRA_MESSAGE)!!.getParcelable(CountlyPush.EXTRA_MESSAGE, CountlyPush.Message::class.java)!!.id())

        CountlyPush.displayDialog(started(AppActivity::class.java).get(), message("message" to "A message", "c.l" to "myapp://orders/42"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)

        val fromTheOkButton = startedActivities().single()
        assertEquals(component, fromTheOkButton.component)
        assertEquals(0, fromTheOkButton.getIntExtra(CountlyPush.EXTRA_ACTION_INDEX, -1))
        assertNotNull(fromTheOkButton.getBundleExtra(CountlyPush.EXTRA_MESSAGE))
    }

    /** What the app's push configuration says about links holds for a dialog as for a notification. */
    @Test
    fun dialogButton_opensItsLinkOnlyWhereTheAppsConfigurationAllows() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val seen = mutableListOf<String>()
        val message = message("message" to "A message", "c.b" to """[{"t":"Button 1","l":"myapp://orders/42"},{"t":"Button 2","l":"file:///data/data/app/secret.xml"}]""")

        // a scheme that is never opened
        CountlyPush.displayDialog(activity, message)
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)
        assertEquals(emptyList(), startedActivities())

        // a scheme the app did not allow
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setAllowedIntentSchemes(listOf("https"))
        CountlyPush.displayDialog(activity, message)
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)
        assertEquals(emptyList(), startedActivities())

        // a link the app's own handler takes
        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { url, _ -> seen.add(url) }
        CountlyPush.displayDialog(activity, message)
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)
        assertEquals(listOf("myapp://orders/42"), seen)
        assertEquals(emptyList(), startedActivities())

        // the tap is an action on the message each time
        assertEquals(listOf("2", "1", "1"), pushActions(countly).map { it.get("b") })
    }

    /** A message with a link and no buttons opens it from an OK button. */
    @Test
    fun dialogOfAMessageWithALink_opensItFromItsOkButton() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val message = message("title" to "A title", "message" to "A message", "c.l" to "https://example.com/offer")

        CountlyPush.displayDialog(activity, message)
        val dialog = shownDialog()!!
        assertEquals("A title", shadowOf(dialog).title)
        assertEquals("A message", shadowOf(dialog).message)
        assertEquals("OK", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text)
        assertEquals(emptyList(), pushActions(countly))

        click(dialog, AlertDialog.BUTTON_POSITIVE)
        assertFalse(dialog.isShowing)
        val started = startedActivities().single()
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse("https://example.com/offer"), started.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, started.flags)
        assertNull(started.extras)
        assertEquals("0", pushActions(countly).single().get("b"))
    }

    /** A message with a link and buttons shows the buttons; the link is the notification's. */
    @Test
    fun dialogOfAMessageWithALinkAndButtons_hasTheButtons() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val message = message("title" to "A title", "message" to "A message", "c.l" to "https://example.com/offer", "c.b" to twoButtons)

        CountlyPush.displayDialog(started(AppActivity::class.java).get(), message)
        val dialog = shownDialog()!!
        assertEquals("A title", shadowOf(dialog).title)
        assertEquals("A message", shadowOf(dialog).message)
        assertEquals("Button 1", dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text)
        assertEquals("Button 2", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text)

        click(dialog, AlertDialog.BUTTON_POSITIVE)
        assertEquals(Uri.parse("https://www.google222.com"), startedActivities().single().data)
        assertEquals("2", pushActions(countly).single().get("b"))
    }

    @Test
    fun okButton_opensTheLinkOnlyWhereTheAppsConfigurationAllows() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val seen = mutableListOf<String>()

        CountlyPush.displayDialog(activity, message("message" to "A message", "c.l" to "javascript:alert(1)"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)
        assertEquals(emptyList(), startedActivities())

        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setAllowedIntentSchemes(listOf("https"))
        CountlyPush.displayDialog(activity, message("message" to "A message", "c.l" to "myapp://orders/42"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)
        assertEquals(emptyList(), startedActivities())

        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { url, _ -> seen.add(url) }
        CountlyPush.displayDialog(activity, message("message" to "A message", "c.l" to "https://example.com/offer"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)
        assertEquals(listOf("https://example.com/offer"), seen)
        assertEquals(emptyList(), startedActivities())

        assertEquals(listOf("0", "0", "0"), pushActions(countly).map { it.get("b") })
    }

    /** A link that no app opens, and a handler of the app that fails, do not take the app down with a tap. */
    @Test
    fun dialogButton_thatCanNotOpenItsLink_doesNotCrashTheApp() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        shadowOf(application).checkActivities(true)

        CountlyPush.displayDialog(activity, message("message" to "A message", "c.b" to """[{"t":"Button 1","l":"myapp://orders/42"}]"""))
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)
        CountlyPush.displayDialog(activity, message("message" to "A message", "c.l" to "myapp://orders/42"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)

        CountlyPush.countlyConfigPush = CountlyConfigPush(application).setNotificationButtonURLHandler { _, _ -> throw IllegalStateException("the app's handler fails") }
        CountlyPush.displayDialog(activity, message("message" to "A message", "c.b" to """[{"t":"Button 1","l":"myapp://orders/42"}]"""))
        click(shownDialog()!!, AlertDialog.BUTTON_NEUTRAL)
        CountlyPush.displayDialog(activity, message("message" to "A message", "c.l" to "myapp://orders/42"))
        click(shownDialog()!!, AlertDialog.BUTTON_POSITIVE)

        assertEquals(emptyList(), startedActivities())
    }

    @Test
    fun dialogCancelled_recordsNothing() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())

        CountlyPush.displayDialog(started(AppActivity::class.java).get(), message("message" to "A message", "c.b" to twoButtons))
        val dialog = shownDialog()!!
        dialog.cancel()
        idle()

        assertFalse(dialog.isShowing)
        assertEquals(emptyList(), pushActions(countly))
        assertEquals(emptyList(), startedActivities())
    }

    @Test
    fun dialog_withoutPushConsent_isNotShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig().setRequiresConsent(true))

        assertNull(CountlyPush.displayDialog(started(AppActivity::class.java).get(), message("message" to "A message")))

        assertNull(shownDialog())
    }

    /** A message with a picture is laid out with it: title, picture and text, over the message's buttons. */
    @Test
    fun dialogOfAMessageWithMedia_showsItsPicture() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val activity = started(AppActivity::class.java).get()
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(png(400, 200))).build())
            val media = server.url("/media.png").toString()

            CountlyPush.displayDialog(activity, message("title" to "A title", "message" to "A message", "c.m" to media, "c.b" to twoButtons))

            val dialog = shownDialog()!!
            val layout = shadowOf(dialog).view as LinearLayout
            assertEquals(LinearLayout.VERTICAL, layout.orientation)
            assertEquals(3, layout.childCount)
            assertEquals("A title", (layout.getChildAt(0) as TextView).text.toString())
            val picture = ((layout.getChildAt(1) as ImageView).drawable as BitmapDrawable).bitmap
            assertEquals(400 to 200, picture.width to picture.height)
            assertEquals("A message", (layout.getChildAt(2) as TextView).text.toString())
            assertEquals("Button 2", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text)

            // a picture that does not arrive is left out, and so is a title or a text the message does not have
            PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
            server.enqueue(MockResponse.Builder().code(404).build())
            CountlyPush.displayDialog(activity, message("message" to "A message", "c.m" to media))
            val withoutPicture = shadowOf(shownDialog()!!).view as LinearLayout
            assertEquals(1, withoutPicture.childCount)
            assertEquals("A message", (withoutPicture.getChildAt(0) as TextView).text.toString())
        } finally {
            server.close()
        }
    }

    /** A dialog waits for its picture only as long as the budget allows, and is then shown without it. */
    @Test
    fun dialogOfAMessageWithSlowMedia_isShownWithoutItOnceTheBudgetRunsOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_TOTAL_BUDGET_MS = 1_000
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(png(400, 200))).headersDelay(3, TimeUnit.SECONDS).build())

            CountlyPush.displayDialog(started(AppActivity::class.java).get(), message("message" to "A message", "c.m" to server.url("/slow.png").toString()))

            val layout = shadowOf(shownDialog()!!).view as LinearLayout
            assertEquals(1, layout.childCount)
            assertEquals("A message", (layout.getChildAt(0) as TextView).text.toString())
        } finally {
            server.close()
        }
    }

    /** A message with neither a picture, a link nor a text has nothing a dialog could show. */
    @Test
    fun messageWithNothingToShow_getsNoDialog() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())

        assertEquals(true, CountlyPush.displayDialog(started(AppActivity::class.java).get(), message("title" to "A title")))

        assertNull(shownDialog())
        assertEquals(emptyList(), pushActions(countly))
    }

    /** The user can move on while a picture loads: the dialog then goes over the activity in front, if there is one. */
    @Test
    fun dialogForAnActivityThatIsGone_goesOverTheCurrentOne_orIsNotShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        val gone = started(AppActivity::class.java)
        val current = started(OtherAppActivity::class.java)
        gone.pause().stop().destroy()

        CountlyPush.displayDialog(gone.get(), message("message" to "A message", "c.b" to twoButtons))
        assertSame(current.get(), activityOf(shownDialog()!!))

        ShadowAlertDialog.reset()
        current.get().finish()
        CountlyPush.displayDialog(gone.get(), message("message" to "A message", "c.b" to twoButtons))
        assertNull(shownDialog())
        CountlyPush.displayDialog(current.get(), message("message" to "A message", "c.b" to twoButtons))
        assertNull(shownDialog())

        current.pause().stop()
        CountlyPush.displayDialog(gone.get(), message("message" to "A message", "c.b" to twoButtons))
        assertNull(shownDialog())
        assertNotNull(current.get())
    }

    /** The picture is not loaded once more for an activity that is on its way out as well. */
    @Test
    fun dialogForAnActivityThatIsGone_isNotLoadedAgainWhenTheCurrentOneIsGoingToo() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.init(CountlyConfigPush(application), true, false)
        val gone = started(AppActivity::class.java)
        val current = started(OtherAppActivity::class.java)
        gone.pause().stop().destroy()
        current.get().finish()
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(png(400, 200))).build())
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(png(400, 200))).build())

            CountlyPush.displayDialog(gone.get(), message("message" to "A message", "c.m" to server.url("/media.png").toString()))

            assertNull(shownDialog())
            assertEquals(1, server.requestCount)
        } finally {
            server.close()
        }
    }
}
