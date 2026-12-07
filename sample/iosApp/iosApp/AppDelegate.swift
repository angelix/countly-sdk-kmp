// The sample's app delegate and notification centre delegate: they forward what the system tells them about push
// (the device token, a failed registration, a notification that arrives in the foreground, a tapped notification)
// to the Kotlin functions of the Shared framework's PushForwarding.kt, which hand it to the SDK.
import Shared
import UIKit
import UserNotifications

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        // The SDK itself starts from the screen's Setup section; its push code can start before it.
        PushForwardingKt.startCountlyPush()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        PushForwardingKt.onPushToken(deviceToken: deviceToken)
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        PushForwardingKt.onPushTokenError(error: error)
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        if let options = PushForwardingKt.presentationOptions(notification: notification) {
            completionHandler(UNNotificationPresentationOptions(rawValue: options.uintValue))
        } else {
            // not a notification of the Countly server: an app with notifications of its own presents it here
            completionHandler([])
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if !PushForwardingKt.onNotificationResponse(response: response) {
            // not the Countly server's, or an action of the app's own: an app handles it here
        }
        completionHandler()
    }
}
