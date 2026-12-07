// The notification system of the iOS push tests, in place of UIKit and the notification centre, which a test binary
// has neither of. It keeps what the push code asked of it, in order, and answers at once with what the test set.
package ly.count.kmp.sdk.messaging

import platform.Foundation.NSError
import platform.UserNotifications.UNAuthorizationOptions

internal class FakeNotificationSystem : NotificationSystem {
    /** Whether the settings say that notifications are allowed. */
    var allowed = true

    /** What a permission request is answered with; the settings say the same from then on. */
    var granted = true

    /** The error a permission request is answered with. */
    var grantError: NSError? = null

    /** Thrown by a registration for remote notifications, when set. */
    var registrationFailure: Throwable? = null

    /**
     * What was asked, in order: "register", "unregister", "authorize:<options>", "settings" and "open:<url>". A test
     * adds its own marks to tell what came before and after them.
     */
    val calls = mutableListOf<String>()

    override fun registerForRemoteNotifications() {
        calls += "register"
        registrationFailure?.let { throw it }
    }

    override fun unregisterForRemoteNotifications() {
        calls += "unregister"
    }

    override fun requestAuthorization(options: UNAuthorizationOptions, completion: (granted: Boolean, error: NSError?) -> Unit) {
        calls += "authorize:$options"
        allowed = granted
        completion(granted, grantError)
    }

    override fun notificationsAllowed(result: (Boolean) -> Unit) {
        calls += "settings"
        result(allowed)
    }

    override fun openURL(url: String) {
        calls += "open:$url"
    }
}
