// The entry point of push on iOS. The app forwards to it what its app delegate and its notification centre delegate
// are told: the device token, a registration that failed, a notification that arrives in the foreground, a tapped
// notification. It registers the app for remote notifications while there is push consent, sends the token to the
// server while notifications are allowed, tells what to present in the foreground, records a tap as a push action and
// opens its link. The rules are those of the Countly iOS SDK's CountlyPushNotifications, which takes the delegates'
// calls by itself; here the app hands them over, and none of the functions throws at it.
package ly.count.kmp.sdk.messaging

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.InternalEvents
import ly.count.kmp.sdk.KeyValueStorage
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.PUSH_STORAGE_NAME
import ly.count.kmp.sdk.userDefaultsStorage
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationOptions
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionNone
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import kotlin.concurrent.Volatile

/** Holds the push messaging logic of the SDK on iOS. The app's delegates forward the system's calls to it. */
public object CountlyPush {
    /** What the identifier of a notification button's action starts with; the number of the button, from 1, follows. */
    internal const val ACTION_IDENTIFIER = "CountlyActionIdentifier"

    //the server's part of a notification's user info, and in it the ID, the link and the buttons with their links
    private const val PAYLOAD_KEY = "c"
    private const val PAYLOAD_ID_KEY = "i"
    private const val PAYLOAD_LINK_KEY = "l"
    private const val PAYLOAD_BUTTONS_KEY = "b"
    private const val BUTTON_LINK_KEY = "l"

    /** Under this key [storage] keeps whether notifications were allowed when the token was last sent. */
    private const val NOTIFICATION_PERMISSION_KEY = "notification_permission"

    /** The configuration [init] was given; null before. */
    @Volatile
    internal var config: CountlyConfigPush? = null

    /** UIKit and the notification centre; a test puts its own in their place. */
    @Volatile
    internal var system: NotificationSystem = AppNotificationSystem

    /** Where the push code keeps what it has to know at the next start of the app. */
    @Volatile
    internal var storage: KeyValueStorage = userDefaultsStorage(PUSH_STORAGE_NAME)

    /**
     * The device token the app handed over last, in hex; empty after a registration that failed, null before
     * either. It is kept while it can not be sent: before the SDK and the push code are initialized, without push
     * consent, and while notifications are not allowed.
     */
    @Volatile
    internal var token: String? = null

    /** Whether the push code registered the app for remote notifications, which it undoes when the consent goes. */
    @Volatile
    internal var registered: Boolean = false

    private val L: ModuleLog get() = Countly.sharedInstance().L

    /**
     * Initializes push with [config]. The app is registered for remote notifications when the SDK has push consent,
     * and whenever the consent is given later; when the consent is removed, the registration is undone.
     *
     * @param config push configuration
     */
    public fun init(config: CountlyConfigPush) {
        guarded("init") {
            L.i("[CountlyPush, init] Initializing Countly Push, testMode:[${config.testMode}], sendTokenAlways:[${config.sendTokenAlways}]")

            this.config = config
            Countly.pushConsentListener = ::onPushConsent

            //an SDK that was initialized first told its push consent before this code listened
            if (hasPushConsent()) {
                onPushConsent(true)
            }
        }
    }

    /**
     * To be called from the app delegate's `application(_:didRegisterForRemoteNotificationsWithDeviceToken:)`. The
     * token goes to the server once the push code and the SDK are initialized, there is push consent and
     * notifications are allowed, and is kept until then.
     *
     * @param deviceToken the device token as the system gave it
     */
    public fun onTokenRefresh(deviceToken: NSData) {
        guarded("onTokenRefresh") {
            val hex = hex(deviceToken)
            if (hex.isEmpty()) {
                L.w("[CountlyPush, onTokenRefresh] The device token has no bytes, ignoring call")
                return
            }

            L.i("[CountlyPush, onTokenRefresh] push device token received from the system, tokenByteLength: [${deviceToken.length}]")
            token = hex

            if (config == null) {
                L.i("[CountlyPush, onTokenRefresh] CountlyPush is not initialized, keeping the token")
                return
            }
            sendToken()
        }
    }

    /**
     * To be called from the app delegate's `application(_:didFailToRegisterForRemoteNotificationsWithError:)`. The
     * token the server has for the user reaches no one then, so the server is told to drop it.
     *
     * @param error the error as the system gave it
     */
    public fun onTokenError(error: NSError?) {
        guarded("onTokenError") {
            L.e("[CountlyPush, onTokenError] remote notification registration failed, error: [${error?.localizedDescription}]")
            token = ""

            if (config == null) {
                L.i("[CountlyPush, onTokenError] CountlyPush is not initialized, keeping that there is no token")
                return
            }
            sendToken()
        }
    }

    /**
     * Asks the user for the permission to show notifications, and sends the token once the user answered.
     *
     * @param options what to ask for; 0 asks for badge, sound and alert
     * @param completion told the user's answer. It is also told when nothing was asked, without push consent or
     * before the push code is initialized: that the permission was not granted
     */
    public fun askForNotificationPermission(options: UNAuthorizationOptions, completion: ((granted: Boolean, error: NSError?) -> Unit)?) {
        guarded("askForNotificationPermission") {
            L.i("[CountlyPush, askForNotificationPermission] notification permission requested, options: [$options], completionProvided: [${completion != null}]")

            if (configFor("askForNotificationPermission") == null) {
                tell(completion, false, null)
                return
            }

            if (!hasPushConsent()) {
                L.d("[CountlyPush, askForNotificationPermission] no push consent given, notification permission is not requested")
                tell(completion, false, null)
                return
            }

            val asked = if (options == 0uL) UNAuthorizationOptionBadge or UNAuthorizationOptionSound or UNAuthorizationOptionAlert else options
            system.requestAuthorization(asked) { granted, error ->
                guarded("askForNotificationPermission") {
                    if (error != null) {
                        L.e("[CountlyPush, askForNotificationPermission] notification permission request returned an error, granted: [$granted], error: [${error.localizedDescription}]")
                    } else {
                        L.i("[CountlyPush, askForNotificationPermission] notification permission result received, granted: [$granted]")
                    }

                    tell(completion, granted, error)

                    sendToken()
                }
            }
        }
    }

    /** Tells the app's [completion] the answer; what it throws is logged, and does not keep the token from being sent. */
    private fun tell(completion: ((granted: Boolean, error: NSError?) -> Unit)?, granted: Boolean, error: NSError?) {
        guarded("askForNotificationPermission") { completion?.invoke(granted, error) }
    }

    /**
     * To be called from the notification centre delegate's `userNotificationCenter(_:willPresent:withCompletionHandler:)`.
     *
     * @param notification the notification that arrived while the app is in the foreground
     * @return what to present for it; null when it is not Countly's
     */
    public fun willPresent(notification: UNNotification): UNNotificationPresentationOptions? =
        presentationOptions(notification.request.content.userInfo)

    /** [willPresent] for a notification with the user info [userInfo]. */
    internal fun presentationOptions(userInfo: Map<Any?, *>): UNNotificationPresentationOptions? =
        guarded("willPresent", null) {
            val config = configFor("willPresent") ?: return null
            L.d("[CountlyPush, willPresent] notification received while the app is in the foreground, showNotificationsInForeground: [${config.showNotificationsInForeground}]")

            if (payload(userInfo) == null) {
                return null
            }

            if (config.showNotificationsInForeground) UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList else UNNotificationPresentationOptionNone
        }

    /**
     * To be called from the notification centre delegate's `userNotificationCenter(_:didReceive:withCompletionHandler:)`.
     * Records the action and opens the link of a tapped notification or notification button.
     *
     * @param response the user's response to a notification
     * @return false when the notification or the action is not Countly's, or there is no push consent
     */
    public fun didReceive(response: UNNotificationResponse): Boolean =
        handleResponse(response.notification.request.content.userInfo, response.actionIdentifier)

    /** [didReceive] for the action [actionIdentifier] on a notification with the user info [userInfo]. */
    internal fun handleResponse(userInfo: Map<Any?, *>, actionIdentifier: String): Boolean =
        guarded("didReceive", false) {
            val config = configFor("didReceive") ?: return false
            L.d("[CountlyPush, didReceive] notification response received, actionIdentifier: [$actionIdentifier]")

            if (!hasPushConsent()) {
                L.d("[CountlyPush, didReceive] no push consent given, the response is not handled")
                return false
            }

            val payload = payload(userInfo) ?: return false

            val buttonIndex = when {
                actionIdentifier == UNNotificationDefaultActionIdentifier -> 0
                actionIdentifier.startsWith(ACTION_IDENTIFIER) ->
                    actionIdentifier.removePrefix(ACTION_IDENTIFIER).toIntOrNull()?.takeIf { it in 1..payload.buttonLinks.size }
                else -> null
            }
            if (buttonIndex == null) {
                L.d("[CountlyPush, didReceive] the action is neither the notification's own nor one of its buttons, the response is not handled")
                return false
            }
            val link = if (buttonIndex == 0) payload.link else payload.buttonLinks[buttonIndex - 1]

            recordAction(payload.id, buttonIndex)
            openLink(link, config)
            true
        }

    /**
     * Records the action on a notification that the app showed or handled itself.
     *
     * @param userInfo the user info of the notification
     * @param clickedButtonIndex 0 for the notification itself, or the number of its button, from 1
     */
    public fun recordActionForNotification(userInfo: Map<Any?, *>, clickedButtonIndex: Int) {
        guarded("recordActionForNotification") {
            L.i("[CountlyPush, recordActionForNotification] notification action recording requested, buttonIndex: [$clickedButtonIndex]")

            if (configFor("recordActionForNotification") == null) {
                return
            }

            if (!hasPushConsent()) {
                L.d("[CountlyPush, recordActionForNotification] no push consent given, notification action is not recorded")
                return
            }

            val id = payload(userInfo)?.id
            if (id == null) {
                L.w("[CountlyPush, recordActionForNotification] notification action event is dropped, the notification has no Countly notification ID")
                return
            }

            recordAction(id, clickedButtonIndex)
        }
    }

    /**
     * Does what the push consent of the SDK asks of the push code. With consent the app is registered for remote
     * notifications, and the token the app handed over before goes to the server. Without it, a registration the
     * push code made is undone; one it did not make is the app's own and stays.
     */
    private fun onPushConsent(consent: Boolean) {
        guarded("onPushConsent") {
            if (consent) {
                L.d("[CountlyPush, onPushConsent] push consent given, registering for remote notifications")
                registered = true
                system.registerForRemoteNotifications()
                sendToken()
            } else if (registered) {
                L.d("[CountlyPush, onPushConsent] push consent removed, unregistering from remote notifications")
                registered = false
                system.unregisterForRemoteNotifications()
            }
        }
    }

    /**
     * Sends the token the app handed over to the server: an empty one after a registration that failed; the token
     * itself while notifications are allowed, or always when the configuration says so; and an empty one, once,
     * when notifications were allowed at the last send and are not any more.
     */
    private fun sendToken() {
        val config = config ?: return

        if (!hasPushConsent()) {
            L.d("[CountlyPush, sendToken] no push consent given or the SDK is not initialized, push token is not sent")
            return
        }

        val token = token
        if (token == null) {
            L.d("[CountlyPush, sendToken] push token is not sent, no token has been received yet")
            return
        }

        if (token.isEmpty()) {
            L.d("[CountlyPush, sendToken] the registration failed, an empty token will be sent to the server instead")
            send("", config)
            return
        }

        if (config.sendTokenAlways) {
            L.i("[CountlyPush, sendToken] push token is being sent without checking the permission state")
            send(token, config)
            return
        }

        val allowedBefore = storage.getString(NOTIFICATION_PERMISSION_KEY).toBoolean()
        system.notificationsAllowed { allowed ->
            guarded("sendToken") {
                if (allowed) {
                    L.i("[CountlyPush, sendToken] notification permission is granted, push token is being sent")
                    send(token, config)
                    storage.putString(NOTIFICATION_PERMISSION_KEY, true.toString())
                } else if (allowedBefore) {
                    L.i("[CountlyPush, sendToken] notification permission has been revoked, the stored push token is being cleared")
                    send("", config)
                    storage.putString(NOTIFICATION_PERMISSION_KEY, false.toString())
                } else {
                    L.d("[CountlyPush, sendToken] notification permission is not granted and was not granted before, push token is not sent")
                }
            }
        }
    }

    /** Registers [token] with the server for the current user; an empty one makes the server drop the token it has. */
    private fun send(token: String, config: CountlyConfigPush) {
        val testMode = when (config.testMode) {
            CountlyPushTestMode.Development -> 1
            CountlyPushTestMode.TestFlightOrAdHoc -> 2
            null -> 0
        }
        Countly.sharedInstance().onRegistrationId(IosPushToken(token, testMode))
    }

    private fun recordAction(notificationId: String, buttonIndex: Int) {
        L.d("[CountlyPush] notification action taken, notificationID: [$notificationId], buttonIndex: [$buttonIndex]")
        Countly.sharedInstance().recordPushAction(notificationId, buttonIndex, InternalEvents.pushActionPlatformIos)
    }

    /** Opens [link], unless there is none, the app's own handler takes it, or its scheme is not one the app allows. */
    private fun openLink(link: String?, config: CountlyConfigPush) {
        if (link == null) {
            L.v("[CountlyPush, didReceive] no URL is attached to the notification action, nothing will be opened")
            return
        }

        guarded("didReceive") {
            if (config.notificationButtonURLHandler?.onClick(link) == true) {
                L.d("[CountlyPush, didReceive] Link handled by custom URL handler, skipping default link opening.")
                return
            }

            if (!isLinkSchemeAllowed(link, config.allowedLinkSchemes)) {
                L.w("[CountlyPush, didReceive] the scheme of the URL attached to the notification action is not among the allowed ones, nothing will be opened")
                return
            }

            L.d("[CountlyPush, didReceive] opening the URL attached to the notification action")
            system.openURL(link)
        }
    }

    /**
     * Whether the SDK may open [link]: any link while [allowedSchemes] is empty, otherwise one whose scheme is among
     * them. The entries of [allowedSchemes] are in lower case, and a link without a scheme is not among them.
     */
    private fun isLinkSchemeAllowed(link: String, allowedSchemes: Set<String>): Boolean {
        if (allowedSchemes.isEmpty()) {
            return true
        }
        val scheme = NSURL.URLWithString(link)?.scheme?.lowercase() ?: return false
        return scheme in allowedSchemes
    }

    /** What the push code reads of the server's part of a notification: its ID, its link, and the link of each button. */
    private class Payload(val id: String, val link: String?, val buttonLinks: List<String?>)

    /**
     * The server's part of the user info of a notification; null when the notification is not Countly's, which is
     * one without an ID of the server's. What is not of the type it should be is left out.
     */
    private fun payload(userInfo: Map<Any?, *>): Payload? {
        val countly = userInfo[PAYLOAD_KEY] as? Map<*, *> ?: return null
        val id = countly[PAYLOAD_ID_KEY] as? String ?: return null
        val buttons = countly[PAYLOAD_BUTTONS_KEY] as? List<*> ?: emptyList<Any?>()
        return Payload(id, countly[PAYLOAD_LINK_KEY] as? String, buttons.map { button -> (button as? Map<*, *>)?.get(BUTTON_LINK_KEY) as? String })
    }

    /** The configuration [init] was given; without one, logs that [function] can not be served and gives null. */
    private fun configFor(function: String): CountlyConfigPush? {
        val config = config
        if (config == null) {
            L.w("[CountlyPush, $function] CountlyPush is not initialized, call CountlyPush.init first")
        }
        return config
    }

    /** Whether the SDK is initialized and has push consent. */
    private fun hasPushConsent(): Boolean {
        val countly = Countly.sharedInstance()
        return countly.isInitialized() && countly.moduleConsent?.getConsent(Countly.CountlyFeatureNames.push) == true
    }

    /** The bytes of [data] as lower case hex, two digits each, as the server knows a device token. */
    private fun hex(data: NSData): String {
        val bytes = data.bytes?.reinterpret<ByteVar>()?.readBytes(data.length.toInt()) ?: return ""
        return bytes.joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    /**
     * Runs [block], which [function] of the push code consists of. Swift calls these functions, where an exception
     * ends the app, so what [block] throws is logged and goes no further.
     */
    private inline fun guarded(function: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            L.e("[CountlyPush, $function] Failed, the call ends here [$t]", t)
        }
    }

    /** [guarded] for a function that answers: [onFailure] when [block] throws. */
    private inline fun <T> guarded(function: String, onFailure: T, block: () -> T): T =
        try {
            block()
        } catch (t: Throwable) {
            L.e("[CountlyPush, $function] Failed, the call ends here [$t]", t)
            onFailure
        }
}
