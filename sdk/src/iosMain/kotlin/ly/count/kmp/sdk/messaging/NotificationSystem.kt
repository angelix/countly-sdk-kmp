// UIKit and the notification centre as the push code on iOS uses them, behind an interface: a test binary has no app
// and no notification centre, so the tests put their own in its place. The real one makes the calls the Countly iOS
// SDK's CountlyPushNotifications makes.
package ly.count.kmp.sdk.messaging

import ly.count.kmp.sdk.runOnMainThread
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.registerForRemoteNotifications
import platform.UIKit.unregisterForRemoteNotifications
import platform.UserNotifications.UNAuthorizationOptions
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** UIKit and the notification centre as the push code uses them; the real one calls UIKit on the main queue. */
internal interface NotificationSystem {
    fun registerForRemoteNotifications()

    fun unregisterForRemoteNotifications()

    fun requestAuthorization(options: UNAuthorizationOptions, completion: (granted: Boolean, error: NSError?) -> Unit)

    /** Tells [result] whether notifications are authorized or provisional. */
    fun notificationsAllowed(result: (Boolean) -> Unit)

    fun openURL(url: String)
}

/** The app and its notification centre. */
internal object AppNotificationSystem : NotificationSystem {
    /** How long after the tap a link is opened, in nanoseconds: a hundredth of a second, as in the Countly iOS SDK. */
    private const val OPEN_URL_DELAY_NS = 10_000_000L

    override fun registerForRemoteNotifications() {
        runOnMainThread { UIApplication.sharedApplication.registerForRemoteNotifications() }
    }

    override fun unregisterForRemoteNotifications() {
        runOnMainThread { UIApplication.sharedApplication.unregisterForRemoteNotifications() }
    }

    override fun requestAuthorization(options: UNAuthorizationOptions, completion: (granted: Boolean, error: NSError?) -> Unit) {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(options) { granted, error -> completion(granted, error) }
    }

    override fun notificationsAllowed(result: (Boolean) -> Unit) {
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            result(status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional)
        }
    }

    override fun openURL(url: String) {
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, OPEN_URL_DELAY_NS), dispatch_get_main_queue()) {
            NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
        }
    }
}
