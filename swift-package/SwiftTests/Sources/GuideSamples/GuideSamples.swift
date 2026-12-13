// The Swift code of the Swift API's guide, docs/swift-api.md. Each Swift block of the guide is in this file, which the
// tests' package builds, so the guide shows only code that compiles against the generated API.
import KotlinStdlib
import UIKit
import UserNotifications
import Countly

func startCountly() {
    let config = CountlyConfig(appKey: "YOUR_APP_KEY", serverURL: "https://your.countly.server")
    _ = config.setLoggingEnabled(enabled: true)
    _ = Countly.Companion.shared.sharedInstance().`init`(config: config)
}

func recordPurchase(items: Int) {
    let events = Countly.Companion.shared.sharedInstance().events()
    events.recordEvent(key: "purchase", segmentation: ["plan": "yearly", "items": Int32(items)], count: 1)
}

func reportNpsRating(of widget: ModuleFeedback.CountlyFeedbackWidget, rating: Int, comment: String) {
    let feedback = Countly.Companion.shared.sharedInstance().feedback()
    feedback.reportFeedbackWidgetManually(
        widgetInfo: widget, widgetData: nil, widgetResult: ["rating": Int32(rating), "comment": comment]
    )
}

func giveAnalyticsConsent() {
    let consent = Countly.Companion.shared.sharedInstance().consent()
    consent.giveConsent(featureNames: ["sessions", "events", "views"])
}

func leaveOutCrashesOfThePlayer(config: CountlyConfig) {
    _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
        crash.getStackTrace().contains("VideoPlayer")
    })
}

func report(_ error: Error) {
    let exception = ExportedKotlinPackages.kotlin.Throwable(message: String(describing: error))
    _ = Countly.Companion.shared.sharedInstance().crashes().recordHandledException(exception: exception)
}

func refreshRemoteConfig() async throws {
    let remoteConfig = Countly.Companion.shared.sharedInstance().remoteConfig()
    let result = try await remoteConfig.downloadAllKeys()
    if result.requestResult == .Success, let color = remoteConfig.getValue(key: "button_color").value as? String {
        print("button color: \(color)")
    }
}

func refreshRemoteConfig(completion: @escaping (Bool) -> Void) {
    let remoteConfig = Countly.Companion.shared.sharedInstance().remoteConfig()
    remoteConfig.downloadAllKeys(callback: rcDownloadCallback { result, error, fullValueUpdate, downloadedValues in
        completion(result == .Success)
    })
}

func isCountlyStarted() -> Bool {
    Countly.Companion.shared.sharedInstance().initialized.value
}

func followRemoteConfig() -> Task<Void, Error> {
    let cachedValues = Countly.Companion.shared.sharedInstance().remoteConfig().cachedValues
    return Task {
        for try await values in cachedValues.asAsyncSequence() {
            print("remote config keys: \(values.keys.sorted())")
        }
    }
}

func startCountlyWithAutomaticViews() {
    let config = CountlyConfig(appKey: "YOUR_APP_KEY", serverURL: "https://your.countly.server")
    _ = config.enableAutomaticViewTracking()
        .setAutomaticViewTrackingExclusions(names: ["Debug menu", "MyApp.OnboardingViewController"])
    _ = Countly.Companion.shared.sharedInstance().`init`(config: config)
}

class CheckoutViewController: UIViewController {
    @objc func countlyAutoViewTrackingName() -> String { "Checkout" }
}

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        startCountly()
        messaging.CountlyPush.shared.`init`(config: messaging.CountlyConfigPush().setTestMode(mode: .Development))
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        messaging.CountlyPush.shared.onTokenRefresh(deviceToken: deviceToken as NSData)
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        messaging.CountlyPush.shared.onTokenError(error: error as NSError)
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        if let options = messaging.CountlyPush.shared.willPresent(notification: notification) {
            completionHandler(UNNotificationPresentationOptions(rawValue: UInt(options)))
        } else {
            // not a notification of the Countly server: present it as your app's own
            completionHandler([])
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if !messaging.CountlyPush.shared.didReceive(response: response) {
            // not the Countly server's, or an action of your own: handle it as your app's own
        }
        completionHandler()
    }
}

func askForNotificationPermission() {
    let options: UNAuthorizationOptions = [.alert, .badge, .sound]
    messaging.CountlyPush.shared.askForNotificationPermission(options: UInt64(options.rawValue)) { granted, error in
        // the user answered, or was not asked: without push consent nothing is asked and granted is false
    }
}
