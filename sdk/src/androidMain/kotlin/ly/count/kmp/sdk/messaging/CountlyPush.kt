// The Android entry point of push notifications: its initialization with the app's push configuration, which settles
// on the push provider; the push token on its way to the server, kept until the SDK is initialized and has push
// consent; the message a push carries, its buttons, and the decoding of a message from the data of the push that
// arrived; the showing of a message, as a notification or, while the app is in the foreground, as a dialog over its
// current activity; the intent a notification starts the push activity with, and the removal of a message's
// notification. Ported from the Countly Android SDK's CountlyPush.
package ly.count.kmp.sdk.messaging

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Parcelable
import android.os.SystemClock
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.pushStorage
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Holds the push messaging logic of the SDK on Android. */
public object CountlyPush {
    /** The intent extra with the index of the action taken: 0 for the notification itself, 1 and up for its buttons. */
    public const val EXTRA_ACTION_INDEX: String = "ly.count.kmp.sdk.CountlyPush.Action"

    /** The intent extra with the [Message] the notification was shown for. */
    public const val EXTRA_MESSAGE: String = "ly.count.kmp.sdk.CountlyPush.message"

    /** The intent extra with the intent to start when the notification is tapped. */
    public const val EXTRA_INTENT: String = "ly.count.kmp.sdk.CountlyPush.intent"

    /** The ID of the notification channel the notifications are shown in. */
    public const val CHANNEL_ID: String = "ly.count.kmp.sdk.CountlyPush.CHANNEL_ID"

    /** The intent extra with the package names a tapped notification may start an activity of. */
    public const val ALLOWED_PACKAGE_NAMES: String = "allowed_package_names"

    /** The intent extra with the class names of the activities a tapped notification may start. */
    public const val ALLOWED_CLASS_NAMES: String = "allowed_class_names"

    /** The intent extra that says whether the intent to start has to pass the additional redirection checks. */
    internal const val ADDITIONAL_INTENT_REDIRECTION_CHECKS: String = "additional_intent_redirection_checks"

    /** The intent extra with the schemes a link of the notification may have. */
    internal const val ALLOWED_INTENT_SCHEMES: String = "allowed_intent_schemes"

    /** Prefix of the notification tag used for messages that carry a collapse key */
    internal const val COLLAPSE_TAG_PREFIX: String = "ly.count.kmp.sdk.CountlyPush.collapse."

    /** Notification ID used together with the collapse tag, the tag alone tells collapsed notifications apart */
    internal const val COLLAPSE_NOTIFICATION_ID: Int = 0

    private const val FIREBASE_MESSAGING_CLASS = "com.google.firebase.messaging.FirebaseMessaging"

    private const val HUAWEI_MESSAGING_CLASS = "com.huawei.hms.push.HmsMessageService"
    private const val HUAWEI_CONFIG_CLASS = "com.huawei.agconnect.config.AGConnectServicesConfig"
    private const val HUAWEI_INSTANCEID_CLASS = "com.huawei.hms.aaid.HmsInstanceId"

    /** The configuration the app initialized push with; null before that. */
    @Volatile
    internal var countlyConfigPush: CountlyConfigPush? = null

    /** Whether [init] found a push provider and finished. */
    @Volatile
    internal var initFinished: Boolean = false

    //the token the app handed over last, kept so that giving push consent later can send it without asking the provider
    @Volatile
    internal var lastToken: AndroidPushToken? = null

    /**
     * Runs the work that may not be done on the main thread: asking Huawei's push kit for its token, and downloading
     * the pictures of a message.
     */
    @Volatile
    internal var backgroundExecutor: Executor = Executor { Thread(it, "CountlyPush").start() }

    /** The activity of the app that was started last and has not stopped: the one a message's dialog is shown over. */
    @Volatile
    internal var activity: Activity? = null

    /** Keeps [activity] up to date; registered with the app by the first [init] that finds a push provider. */
    @Volatile
    internal var activityCallbacks: Application.ActivityLifecycleCallbacks? = null

    /** The accent colour of the notifications; null leaves it to the system. */
    @Volatile
    internal var notificationAccentColor: Int? = null

    //arrival order, and the newest arrival per collapse key, so a late older message never replaces a newer one
    private val arrivalSequence = AtomicLong()
    private val newestArrivalPerCollapseKey = ConcurrentHashMap<String, Long>()

    private val L: ModuleLog get() = Countly.sharedInstance().L

    /** Message object encapsulating data in `RemoteMessage` sent from Countly server. */
    public interface Message : Parcelable {
        /**
         * Countly internal message ID
         *
         * @return id string or `null` if no id in the message
         */
        public fun id(): String?

        /**
         * Title of message
         *
         * @return title string or `null` if no title in the message
         */
        public fun title(): String?

        /**
         * Message text itself
         *
         * @return message string or `null` if no message specified
         */
        public fun message(): String?

        /**
         * Message sound. Default message is sent as "default" string, other sounds are
         * supposed to be sent as URI of sound from app resources.
         *
         * @return sound string or `null` if no sound specified
         */
        public fun sound(): String?

        /**
         * Message badge if any
         *
         * @return message badge number or `null` if no badge specified
         */
        public fun badge(): Int?

        /**
         * Default message link to open
         *
         * @return message link Uri or `null` if no link specified
         */
        public fun link(): Uri?

        /**
         * Message media URL to jpeg or png image
         *
         * @return message media URL or `null` if no media specified
         */
        public fun media(): URL?

        /**
         * Large icon shown next to the notification text. Either an http(s) URL of an image, or the
         * name of a drawable or mipmap resource in the app. A resource that is only ever referenced by
         * this name is invisible to resource shrinking, so keep it with a `tools:keep` entry in
         * `res/raw/keep.xml`.
         *
         * @return large icon string or `null` if no large icon specified
         */
        public fun largeIcon(): String? = null

        /**
         * Collapse key of this message. A notification whose message has the same collapse key as a
         * notification already shown replaces it instead of being shown next to it.
         *
         * @return collapse key string or `null` if no collapse key specified
         */
        public fun collapseKey(): String? = null

        /**
         * List of buttons to display along this message if any
         *
         * @return message buttons list or empty list if no buttons specified
         */
        public fun buttons(): List<Button>

        /**
         * Set of data keys sent in this message, includes all standard keys like "title" or "message"
         *
         * @return message data keys set
         */
        public fun dataKeys(): Set<String>

        /**
         * Check whether data contains the key specified
         *
         * @param key key String to look for
         * @return `true` if key exists in the data, `false` otherwise
         */
        public fun has(key: String): Boolean

        /**
         * Get data associated with the key specified
         *
         * @param key key String to look for
         * @return value String for the key or `null` if no such key exists in the data
         */
        public fun data(key: String): String?

        /**
         * Record action event occurrence for this message. When the SDK is not initialized, the action is kept and
         * recorded at its next initialization.
         * Event is recorded for a whole message, not for specific button.
         *
         * @param context Context to record action in
         */
        public fun recordAction(context: Context)

        /**
         * Record action event occurrence for a particular button index. When the SDK is not initialized, the action
         * is kept and recorded at its next initialization.
         * Event is recorded for a particular button, not for a whole message.
         * Behaviour is identical to [Button.recordAction]
         *
         * @param context Context to record action in
         * @param buttonIndex index of button to record Action on: first button has index 1, second one is 2 (0 is reserved for notification-wide action)
         * @see Button.index
         * @see Button.recordAction
         */
        public fun recordAction(context: Context, buttonIndex: Int)
    }

    /** Button encapsulates information about single button in [Message] payload */
    public interface Button {
        /**
         * Button index, starts from 1
         *
         * @return index of this button
         */
        public fun index(): Int

        /**
         * Button title
         *
         * @return title of this button
         */
        public fun title(): String

        /**
         * Button link
         *
         * @return link of this button
         */
        public fun link(): Uri

        /**
         * Record action event for this button, usually after a click
         *
         * @param context Context to run in
         * @see Message.recordAction
         */
        public fun recordAction(context: Context)

        /**
         * Optional method to return icon code
         *
         * @return int resource code for the small icon of the notification's action
         */
        public fun icon(): Int
    }

    /**
     * Does what the push consent of the SDK asks of the push code. With consent, the token the app handed over goes to
     * the server; when it handed none over, Huawei's push kit is asked for its token, as it gives none by itself on
     * its later systems. Firebase has no such call the SDK could make: its token comes from the app.
     */
    private fun onPushConsent(consent: Boolean) {
        val config = countlyConfigPush
        val provider = config?.provider
        if (config == null || provider == null || !consent) {
            return
        }

        val token = lastToken
        if (token != null) {
            onTokenRefresh(token.token, token.provider)
        } else if (provider == Countly.CountlyMessagingProvider.HMS) {
            backgroundExecutor.execute { onTokenRefresh(huaweiToken(config.application), Countly.CountlyMessagingProvider.HMS) }
        }
    }

    /**
     * The token of Huawei's push kit for this app, asked through the push kit's classes; null when it gives none.
     * The push kit does not allow the call on the main thread.
     */
    private fun huaweiToken(context: Context): String? {
        val config = UtilsMessaging.reflectiveCallStrict(HUAWEI_CONFIG_CLASS, null, "fromContext", L, context to Context::class.java)
        if (config == null) {
            L.e("No Huawei Config")
            return null
        }

        val appId = UtilsMessaging.reflectiveCall(HUAWEI_CONFIG_CLASS, config, "getString", L, "client/app_id")
        if (appId !is String || appId.isEmpty()) {
            L.e("No Huawei app id in config")
            return null
        }

        val instanceId = UtilsMessaging.reflectiveCallStrict(HUAWEI_INSTANCEID_CLASS, null, "getInstance", L, context to Context::class.java)
        if (instanceId == null) {
            L.e("No Huawei instance id class")
            return null
        }

        return UtilsMessaging.reflectiveCall(HUAWEI_INSTANCEID_CLASS, instanceId, "getToken", L, appId, "HCM") as? String
    }

    /**
     * Standard Countly logic for displaying a [Message].
     *
     * This would display the push message in a dialog if the app was in foreground.
     * If the app was in background, it would display the push message as a notification.
     *
     * @param context context to run in (supposed to be called from `FirebaseMessagingService`)
     * @param data `RemoteMessage#getData()` result
     * @param notificationSmallIcon drawable resource of the notification's small icon
     * @param notificationIntent activity-starting intent to send when user taps on the notification or one of its buttons. Pass `null` to go with main activity.
     * @return `true` if displayed successfully, `false` if cannot display now, `null` if no Countly message is found in [data]
     */
    public fun displayMessage(context: Context?, data: Map<String, String>?, notificationSmallIcon: Int, notificationIntent: Intent?): Boolean? =
        displayMessage(context, decodeMessage(data), notificationSmallIcon, notificationIntent)

    /**
     * Standard Countly logic for displaying a [Message]
     *
     * This would display the push message in a dialog if the app was in foreground.
     * If the app was in background, it would display the push message as a notification.
     *
     * @param context context to run in (supposed to be called from `FirebaseMessagingService`)
     * @param msg [Message] instance
     * @param notificationSmallIcon drawable resource of the notification's small icon
     * @param notificationIntent activity-starting intent to send when user taps on the notification or one of its buttons. Pass `null` to go with main activity.
     * @return `true` if displayed successfully, `false` if cannot display now, `null` if there is no message or it has no text to display
     */
    public fun displayMessage(context: Context?, msg: Message?, notificationSmallIcon: Int, notificationIntent: Intent?): Boolean? {
        L.d("[CountlyPush, displayMessage] Displaying push message")

        if (context == null) {
            L.e("[CountlyPush, displayMessage] Provided context was null, execution will stop")
            return false
        }

        if (!initFinished) {
            L.w("[CountlyPush, displayMessage] Push init has not been completed. Some things might not function.")
        }

        if (msg == null || msg.message() == null) {
            // nothing to display
            return null
        }

        val current = activity
        return if (current != null && isAppRunningInForeground(context)) {
            displayDialog(current, msg)
        } else {
            displayNotification(context, msg, notificationSmallIcon, notificationIntent)
        }
    }

    /**
     * Standard Countly logic for displaying a [Notification] based on the [Message]. The notification is posted in
     * the channel [CHANNEL_ID], which the app creates; its sound is the channel's. Android before 8.0 has no
     * channels: there the notification has the sound that its message names. A large icon and a picture of the
     * message are downloaded first, for as long as their time budget allows.
     *
     * @param context context to run in
     * @param msg message to get information from
     * @param notificationSmallIcon smallIcon for notification [Notification.getSmallIcon]
     * @param notificationIntent activity-starting intent to send when user taps on [Notification] or one of its [Notification.Action]s. Pass `null` to go with main activity.
     * @return `true` if displayed successfully, `false` if cannot display now, `null` if message is not displayable as [Notification]
     */
    public fun displayNotification(context: Context?, msg: Message?, notificationSmallIcon: Int, notificationIntent: Intent?): Boolean? {
        if (context == null) {
            L.e("[CountlyPush, displayNotification] Provided context was null, execution will stop")
            return false
        }

        if (!getPushConsent(context)) {
            return null
        }

        if (msg == null) {
            L.w("[CountlyPush, displayNotification] Message is 'null', can't display a notification")
            return null
        } else if (msg.title() == null && msg.message() == null) {
            L.w("[CountlyPush, displayNotification] Message title and message body is 'null', can't display a notification")
            return null
        }

        L.d("[CountlyPush, displayNotification] Displaying push notification, additional intent provided:[${notificationIntent != null}]")

        if (!initFinished) {
            L.w("[CountlyPush, displayNotification] Push init has not been completed. Some things might not function.")
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (manager == null) {
            L.w("[CountlyPush, displayNotification] Retrieved notification manager is 'null', can't display notification")
            return false
        }

        val builder = notificationBuilder(context, msg, notificationSmallIcon, notificationIntent)

        val arrival = recordArrival(msg)
        val budget = PushMedia.MEDIA_TOTAL_BUDGET_MS.toLong()
        val deadline = SystemClock.elapsedRealtime() + budget
        val posted = AtomicBoolean(false)
        val mainHandler = Handler(context.mainLooper)

        //images that have not arrived within the budget are left out, the notification is not held back any longer
        val postWithWhatArrived = Runnable {
            if (posted.compareAndSet(false, true)) {
                L.w("[CountlyPush, displayNotification] Images did not arrive within [$budget] ms, posting the notification without them")
                postNotification(manager, msg, arrival, builder.build())
            }
        }
        mainHandler.postDelayed(postWithWhatArrived, budget)

        val postWithEverything = {
            if (posted.compareAndSet(false, true)) {
                mainHandler.removeCallbacks(postWithWhatArrived)
                postNotification(manager, msg, arrival, builder.build())
            }
        }

        PushMedia.loadLargeIcon(context, msg.largeIcon(), deadline) { largeIcon ->
            if (posted.get()) {
                return@loadLargeIcon
            }
            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon)
            }

            if (msg.media() == null) {
                postWithEverything()
                return@loadLargeIcon
            }

            PushMedia.loadImage(context, msg, deadline) { bitmap ->
                if (posted.get()) {
                    return@loadImage
                }
                if (bitmap != null) {
                    val style = Notification.BigPictureStyle()
                        .bigPicture(bitmap)
                        .setBigContentTitle(msg.title())
                        .setSummaryText(msg.message())
                    if (largeIcon != null) {
                        style.bigLargeIcon(null as Bitmap?)
                    }
                    builder.setStyle(style)
                }
                postWithEverything()
            }
        }

        return true
    }

    /**
     * The notification of [msg] before its pictures: its texts, badge and accent colour, and the intents that start
     * the push activity for a tap on the notification and on each of its buttons. A tap is held to what the app's
     * push configuration allows; without a configuration, to what holds for every app.
     */
    private fun notificationBuilder(context: Context, msg: Message, notificationSmallIcon: Int, notificationIntent: Intent?): Notification.Builder {
        val config = countlyConfigPush

        // Each intent has a request code of its own, or the system would hand out one intent for all of them; an
        // intent the system still holds for the message is brought up to date.
        fun tapOn(index: Int): PendingIntent {
            val pushActivityIntent = createPushActivityIntent(
                context,
                msg,
                notificationIntent,
                index,
                config?.allowedIntentClassNames ?: emptySet(),
                config?.allowedIntentPackageNames ?: emptySet(),
                config?.useAdditionalIntentRedirectionChecks ?: false,
                config?.allowedIntentSchemes ?: emptySet(),
            )
            return PendingIntent.getActivity(context, msg.hashCode() + index, pushActivityIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        // Android has notification channels from 8.0 on
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context.applicationContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context.applicationContext)
        }
        builder
            .setAutoCancel(true)
            .setSmallIcon(notificationSmallIcon)
            .setTicker(msg.message())
            .setContentTitle(msg.title())
            .setContentText(msg.message())
            .setContentIntent(tapOn(0))
            .setStyle(Notification.BigTextStyle().bigText(msg.message()).setBigContentTitle(msg.title()))

        msg.badge()?.let { builder.setNumber(it) }
        notificationAccentColor?.let { builder.setColor(it) }
        // Before Android 8.0 no channel gives the notification its sound
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            msg.sound()?.let { sound ->
                @Suppress("DEPRECATION")
                if (sound == "default") builder.setDefaults(Notification.DEFAULT_SOUND) else builder.setSound(Uri.parse(sound))
            }
        }

        for (button in msg.buttons()) {
            val icon = if (button.icon() == 0) null else Icon.createWithResource(context, button.icon())
            builder.addAction(Notification.Action.Builder(icon, button.title(), tapOn(button.index())).build())
        }

        return builder
    }

    /**
     * Numbers a message in arrival order and remembers it as the newest message of its collapse key.
     *
     * @param msg the message that arrived
     * @return its place in the arrival order
     */
    private fun recordArrival(msg: Message): Long {
        val arrival = arrivalSequence.incrementAndGet()
        val collapseKey = msg.collapseKey()
        if (collapseKey != null) {
            newestArrivalPerCollapseKey[collapseKey] = arrival
        }
        return arrival
    }

    /**
     * Posts the notification of a message. A message with a collapse key is posted under a tag
     * derived from that key, so a later message with the same key replaces it. Any other message
     * keeps a notification of its own, identified by its message ID.
     *
     * @param manager notification manager to post with
     * @param msg message the notification was built from
     * @param arrival place of the message in the arrival order, see [recordArrival]
     * @param notification notification to post
     */
    private fun postNotification(manager: NotificationManager, msg: Message, arrival: Long, notification: Notification) {
        val collapseKey = msg.collapseKey()
        if (collapseKey != null) {
            val newestArrival = newestArrivalPerCollapseKey[collapseKey]
            if (newestArrival != null && newestArrival > arrival) {
                L.d("[CountlyPush, postNotification] A newer message with collapse key [$collapseKey] arrived meanwhile, not posting this older one")
                return
            }
            L.d("[CountlyPush, postNotification] Posting notification under collapse key [$collapseKey]")
            manager.notify(COLLAPSE_TAG_PREFIX + collapseKey, COLLAPSE_NOTIFICATION_ID, notification)
        } else {
            manager.notify(msg.id().hashCode(), notification)
        }
    }

    /**
     * Standard Countly logic for displaying an `AlertDialog` based on the [Message]
     *
     * @param activity context to run in
     * @param msg message to get information from
     * @return `true` if displayed successfully, `null` if there is no push consent
     */
    public fun displayDialog(activity: Activity, msg: Message): Boolean? = PushDialog.display(activity, msg)

    /**
     * Sets the accent colour of the notifications, which tints their small icon and the texts of their buttons. Each
     * value is brought into the range from 0 to 255.
     */
    public fun setNotificationAccentColor(alpha: Int, red: Int, green: Int, blue: Int) {
        val a = alpha.coerceIn(0, 255)
        val r = red.coerceIn(0, 255)
        val g = green.coerceIn(0, 255)
        val b = blue.coerceIn(0, 255)

        L.d("[CountlyPush] Calling [setNotificationAccentColor], [$a][$r][$g][$b]")

        notificationAccentColor = Color.argb(a, r, g, b)
    }

    /**
     * Check whether app is running in foreground.
     *
     * @param context context to check in
     * @return `true` if running in foreground, `false` otherwise
     */
    private fun isAppRunningInForeground(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val appProcesses = activityManager?.runningAppProcesses
        if (appProcesses == null) {
            L.d("[CountlyPush] Checking if app in foreground, NO")
            return false
        }
        val packageName = context.packageName
        for (appProcess in appProcesses) {
            if (appProcess.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND && appProcess.processName == packageName) {
                L.d("[CountlyPush] Checking if app in foreground, YES")
                return true
            }
        }
        L.d("[CountlyPush] Checking if app in foreground, NO")
        return false
    }

    /**
     * Removes the notification of a message, addressed the way it was posted.
     *
     * @param manager notification manager to cancel with
     * @param msg message whose notification to remove
     */
    internal fun cancelNotification(manager: NotificationManager, msg: Message) {
        val collapseKey = msg.collapseKey()
        val id = msg.id()
        if (collapseKey != null) {
            manager.cancel(COLLAPSE_TAG_PREFIX + collapseKey, COLLAPSE_NOTIFICATION_ID)
        } else if (id != null) {
            manager.cancel(id.hashCode())
        }
    }

    /**
     * The intent that starts the push activity for the action [index] on [msg]: it carries the intent to start when
     * the message has no link, [notificationIntent] or else the app's launch intent, and what the app's push
     * configuration allows a tap to open. An app without a launch intent has to give [notificationIntent]: without
     * either, a tap starts nothing and records nothing.
     */
    internal fun createPushActivityIntent(
        context: Context,
        msg: Message,
        notificationIntent: Intent?,
        index: Int,
        allowedIntentClassNames: Set<String>,
        allowedIntentPackageNames: Set<String>,
        useAdditionalIntentRedirectionChecks: Boolean,
        allowedIntentSchemes: Set<String>,
    ): Intent {
        val pushActivityIntent = Intent(context.applicationContext, CountlyPushActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        pushActivityIntent.setPackage(context.applicationContext.packageName)
        pushActivityIntent.putExtra(EXTRA_INTENT, actionIntent(context, notificationIntent, msg, index))
        pushActivityIntent.putStringArrayListExtra(ALLOWED_CLASS_NAMES, ArrayList(allowedIntentClassNames))
        pushActivityIntent.putStringArrayListExtra(ALLOWED_PACKAGE_NAMES, ArrayList(allowedIntentPackageNames))
        pushActivityIntent.putStringArrayListExtra(ALLOWED_INTENT_SCHEMES, ArrayList(allowedIntentSchemes))
        // Carried on the SDK-built intent so the activity does not read it from static state. The
        // activity defaults to true (fail-secure) when this extra is absent.
        pushActivityIntent.putExtra(ADDITIONAL_INTENT_REDIRECTION_CHECKS, useAdditionalIntentRedirectionChecks)
        return pushActivityIntent
    }

    /**
     * Attaches the push payload extras ([EXTRA_MESSAGE] / [EXTRA_ACTION_INDEX]) to an
     * outgoing ACTION_VIEW intent only when the link resolves to our own app, so the message data is
     * not leaked to an external app that happens to handle the link. Shared by the push-activity link
     * paths and the dialog button path so the leak-prevention logic lives in one place. An intent that gets the
     * payload is made to name the activity it resolved to: the system does not show this lookup every app that can
     * open the link, but offers the link to all of them when it is started.
     */
    internal fun forwardPayloadIfOwnApp(context: Context, intent: Intent, messageBundle: Bundle, actionIndex: Int) {
        val linkTarget = intent.resolveActivity(context.packageManager)
        if (linkTarget != null && context.packageName == linkTarget.packageName) {
            intent.component = linkTarget
            intent.putExtra(EXTRA_MESSAGE, messageBundle)
            intent.putExtra(EXTRA_ACTION_INDEX, actionIndex)
        }
    }

    private fun actionIntent(context: Context, notificationIntent: Intent?, message: Message, index: Int): Intent {
        val intent = if (notificationIntent == null) {
            context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent().also {
                L.w("[CountlyPush] The app has no launch intent and the notification was given no intent: a tap on it will do nothing")
            }
        } else {
            notificationIntent.clone() as Intent
        }
        val bundle = Bundle()
        bundle.putParcelable(EXTRA_MESSAGE, message)
        intent.putExtra(EXTRA_MESSAGE, bundle)
        intent.putExtra(EXTRA_ACTION_INDEX, index)
        return intent
    }

    /**
     * Decode message from `RemoteMessage#getData()` map into [Message].
     *
     * @param data map to decode
     * @return message instance or `null` if cannot decode
     */
    public fun decodeMessage(data: Map<String, String>?): Message? {
        if (data == null) {
            return null
        }
        val message = ModulePush.MessageImpl(data)
        return if (message.id() == null) null else message
    }

    /**
     * Token refresh callback to be called from `FirebaseMessagingService#onNewToken`, and with the token the app
     * asks Firebase for at its start.
     *
     * @param token String token to be sent to Countly server
     */
    public fun onTokenRefresh(token: String?) {
        onTokenRefresh(token, Countly.CountlyMessagingProvider.FCM)
    }

    /**
     * Token refresh callback to be called from the message service of the push provider. The token goes to the server
     * once the push code and the SDK are initialized and there is push consent, and is kept until then. A call
     * without a token or without a provider is ignored.
     *
     * @param token String token to be sent to Countly server
     * @param provider which provider the token belongs to
     */
    public fun onTokenRefresh(token: String?, provider: Countly.CountlyMessagingProvider?) {
        if (token.isNullOrEmpty() || provider == null) {
            L.w("[CountlyPush, onTokenRefresh] No token or no provider given, ignoring call")
            return
        }
        val pushToken = AndroidPushToken(token, provider)
        lastToken = pushToken

        if (!initFinished) {
            L.i("[CountlyPush, onTokenRefresh] CountlyPush is not initialized, keeping the token")
            return
        }

        if (!Countly.sharedInstance().isInitialized()) {
            //is some edge cases this might be called before the SDK is initialized
            L.i("[CountlyPush, onTokenRefresh] SDK is not initialized, keeping the token")
            return
        }

        if (!getPushConsent(null)) {
            L.i("[CountlyPush, onTokenRefresh] Consent not given, keeping the token")
            return
        }

        L.i("[CountlyPush, onTokenRefresh] Refreshing push token, for [$provider]")
        Countly.sharedInstance().onRegistrationId(pushToken)
    }

    /**
     * Initialize Countly messaging functionality
     *
     * @param countlyConfigPush push configuration
     */
    public fun init(countlyConfigPush: CountlyConfigPush?) {
        init(countlyConfigPush, UtilsMessaging.reflectiveClassExists(FIREBASE_MESSAGING_CLASS, L), UtilsMessaging.reflectiveClassExists(HUAWEI_MESSAGING_CLASS, L))
    }

    /** [init] in an app that has Firebase's messaging class when [firebasePresent] and Huawei's when [huaweiPresent]. */
    internal fun init(countlyConfigPush: CountlyConfigPush?, firebasePresent: Boolean, huaweiPresent: Boolean) {
        if (countlyConfigPush == null) {
            L.e("[CountlyPush, init] Can't initialize Countly Push, provided 'CountlyConfigPush' was null")
            return
        }

        L.i("[CountlyPush, init] Initializing Countly Push, provider:[${countlyConfigPush.provider}]")

        this.countlyConfigPush = countlyConfigPush
        // set preferred push provider
        val provider = resolveProvider(countlyConfigPush.provider, firebasePresent, huaweiPresent)
        if (provider == null) {
            // print error in case no push provider is available
            L.e("Countly push didn't initialize. Neither FirebaseMessaging, nor HmsMessageService class in the class path. Please either add Firebase / Huawei dependencies or don't use CountlyPush.")
            L.trackLogCode("e130")
            return
        }
        countlyConfigPush.setProvider(provider)

        CountlyStore.storeMessagingProvider(if (provider == Countly.CountlyMessagingProvider.FCM) 1 else 2, pushStorage(countlyConfigPush.application))

        if (activityCallbacks == null) {
            val callbacks = object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                }

                override fun onActivityStarted(activity: Activity) {
                    CountlyPush.activity = activity
                }

                override fun onActivityResumed(activity: Activity) {
                }

                override fun onActivityPaused(activity: Activity) {
                }

                override fun onActivityStopped(activity: Activity) {
                    if (activity == CountlyPush.activity) {
                        CountlyPush.activity = null
                    }
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
                }

                override fun onActivityDestroyed(activity: Activity) {
                }
            }
            activityCallbacks = callbacks
            countlyConfigPush.application.registerActivityLifecycleCallbacks(callbacks)
        }

        Countly.pushConsentListener = ::onPushConsent

        //mark this so that sanity checks can be performed in the future
        initFinished = true

        //an SDK that was initialized first told its push consent before this code listened
        onPushConsent(getPushConsent(countlyConfigPush.application))
    }

    /** The provider to use: [preferred] when its classes are there, else the other when its are, else null. */
    internal fun resolveProvider(preferred: Countly.CountlyMessagingProvider?, firebasePresent: Boolean, huaweiPresent: Boolean): Countly.CountlyMessagingProvider? =
        when {
            preferred == Countly.CountlyMessagingProvider.HMS && huaweiPresent -> Countly.CountlyMessagingProvider.HMS
            firebasePresent -> Countly.CountlyMessagingProvider.FCM
            huaweiPresent -> Countly.CountlyMessagingProvider.HMS
            else -> null
        }

    /**
     * Whether there is push consent: the SDK's own when it is initialized, else the one it stored for the push code,
     * which is read through [context].
     */
    internal fun getPushConsent(context: Context?): Boolean {
        val countly = Countly.sharedInstance()
        val consent = countly.moduleConsent
        return when {
            //if SDK is initialized, use the stored value
            countly.isInitialized() && consent != null -> consent.getConsent(Countly.CountlyFeatureNames.push)
            //if the SDK is not initialized, use the cached value
            context != null -> CountlyStore.getConsentPushNoInit(pushStorage(context))
            else -> false
        }
    }
}
