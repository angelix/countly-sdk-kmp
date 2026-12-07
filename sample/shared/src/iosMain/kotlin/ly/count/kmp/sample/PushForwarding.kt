// The functions the iOS app's Swift delegates call for push: the SDK has no Swift API of its own, so the app
// delegate and the notification centre delegate forward the system's calls here, and these hand them to the SDK.
// They also keep the token's state for the push section.
package ly.count.kmp.sample

import ly.count.kmp.sdk.messaging.CountlyConfigPush
import ly.count.kmp.sdk.messaging.CountlyPush
import ly.count.kmp.sdk.messaging.CountlyPushTestMode
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse

/** Initialises the SDK's push code for a development build, which Apple's sandbox push service reaches. */
fun startCountlyPush() {
    val pushConfig = CountlyConfigPush()
        .setTestMode(CountlyPushTestMode.Development)
    CountlyPush.init(pushConfig)
}

/** Hands the SDK the device token the system gave the app delegate. */
fun onPushToken(deviceToken: NSData) {
    CountlyPush.onTokenRefresh(deviceToken)
    PushStatus.token.value = "received, ${deviceToken.length} bytes"
}

/** Tells the SDK that the registration for remote notifications failed. */
fun onPushTokenError(error: NSError) {
    CountlyPush.onTokenError(error)
    PushStatus.token.value = "registration failed: ${error.localizedDescription}"
}

/** How to present [notification] in the foreground; null when it is not the Countly server's. */
fun presentationOptions(notification: UNNotification): UNNotificationPresentationOptions? =
    CountlyPush.willPresent(notification)

/** Whether the SDK took [response] as a tap on a Countly notification; false leaves it to the app. */
fun onNotificationResponse(response: UNNotificationResponse): Boolean =
    CountlyPush.didReceive(response)
