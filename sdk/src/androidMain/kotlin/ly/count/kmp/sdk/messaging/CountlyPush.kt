// The Android entry point of push notifications: its initialization with the app's push configuration, which settles
// on the push provider; the push token on its way to the server, kept until the SDK is initialized and has push
// consent; the message a push carries, its buttons, and the decoding of a message from the data of the push that
// arrived. Ported from the Countly Android SDK's CountlyPush.
package ly.count.kmp.sdk.messaging

import android.content.Context
import android.net.Uri
import android.os.Parcelable
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.pushStorage
import java.net.URL
import java.util.concurrent.Executor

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

    /** Runs the work that may not be done on the main thread: asking Huawei's push kit for its token. */
    @Volatile
    internal var backgroundExecutor: Executor = Executor { Thread(it, "CountlyPush").start() }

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
