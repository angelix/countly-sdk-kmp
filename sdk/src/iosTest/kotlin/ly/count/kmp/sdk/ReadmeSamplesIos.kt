// The Kotlin samples of the iOS guides that use iOS's classes, each as the documentation shows it, so the iOS test
// compilation checks them against the SDK's API. Nothing calls them; DocumentationSnippetsTest checks that every
// Kotlin block of the documentation is in a ReadmeSamples file. They are the functions an app writes in its shared
// module for its Swift app delegate to call.
@file:Suppress("unused")

package ly.count.kmp.sdk

import ly.count.kmp.sdk.messaging.CountlyConfigPush
import ly.count.kmp.sdk.messaging.CountlyPush
import ly.count.kmp.sdk.messaging.CountlyPushTestMode
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse

/** Shown in docs/getting-started-ios.md, where it is a top-level function of an app's file. */
private object AutomaticViews {
    fun startCountlyWithAutomaticViews() {
        val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
            .enableAutomaticViewTracking()
            .setAutomaticViewTrackingExclusions(listOf("Debug menu", "MyApp.OnboardingViewController"))
        Countly.sharedInstance().init(config)
    }
}

/** Shown in docs/moving-from-the-official-sdk.md. */
private fun movingFromTheOfficialSdkSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .enableMigrationFromOfficialSdk()
    Countly.sharedInstance().init(config)
}

/** Shown in docs/push-notifications-ios.md, where they are the top-level functions of an app's file. */
private object PushForwarding {
    fun startCountlyPush() {
        val pushConfig = CountlyConfigPush()
            .setTestMode(CountlyPushTestMode.Development)
        CountlyPush.init(pushConfig)
    }

    fun onPushToken(deviceToken: NSData) {
        CountlyPush.onTokenRefresh(deviceToken)
    }

    fun onPushTokenError(error: NSError) {
        CountlyPush.onTokenError(error)
    }

    fun presentationOptions(notification: UNNotification): UNNotificationPresentationOptions? =
        CountlyPush.willPresent(notification)

    fun onNotificationResponse(response: UNNotificationResponse): Boolean =
        CountlyPush.didReceive(response)
}

/** Shown in docs/push-notifications-ios.md. */
private fun askForNotificationPermission() {
    CountlyPush.askForNotificationPermission(0u) { granted, error ->
        // the user answered, or was not asked: without push consent nothing is asked and granted is false
    }
}

/** Shown in docs/push-notifications-ios.md. */
private fun pushLinksSample() {
    val pushConfig = CountlyConfigPush()
        .setNotificationButtonURLHandler { url ->
            // open the link in the app and return true, or return false to have the SDK open it
            false
        }
    CountlyPush.init(pushConfig)
}

/** Shown in docs/push-notifications-ios.md. */
private fun pushLinkSchemesSample() {
    val pushConfig = CountlyConfigPush()
        .setAllowedLinkSchemes(listOf("https", "myapp"))
    CountlyPush.init(pushConfig)
}

/** Shown in docs/push-notifications-ios.md. */
private fun recordingAnActionYourselfSample(response: UNNotificationResponse) {
    val userInfo = response.notification.request.content.userInfo
    CountlyPush.recordActionForNotification(userInfo, 0) // the notification itself
    CountlyPush.recordActionForNotification(userInfo, 1) // its first button
}
