# Push notifications on iOS

The SDK sends the device token of Apple's push service (APNs) to your Countly server, presents the server's
notifications while your app is in the foreground, records what the user taps and opens the link of the notification
or of its button. It follows the Countly iOS SDK's rules. Its classes are in the package `ly.count.kmp.sdk.messaging`.

The Countly iOS SDK takes these calls by itself: it makes itself the notification centre's delegate and replaces
methods of your app delegate at run time. This SDK does not: your delegates forward the calls, so an app's own
notification handling keeps working, and a notification that is not the Countly server's is left to it. The one
place where this SDK replaces a method is [automatic view tracking](getting-started-ios.md#automatic-view-tracking),
when it is turned on.

## What your app adds

### The capability

Add the Push Notifications capability to your app target in Xcode. It puts the `aps-environment` entitlement into the
app, without which the system gives no device token.

### The forwarding functions

As for the rest of the SDK, your Swift code calls Kotlin functions of your shared module, and those call the SDK:

```kotlin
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
```

None of the SDK's push functions throws: what goes wrong inside one is logged. A call the SDK can not serve, such as
one before `CountlyPush.init`, is logged as well.

### The delegates

If the functions are in a file named `PushForwarding.kt` of a framework named `Shared`, the app delegate forwards to
them like this:

```swift
import Shared
import UIKit
import UserNotifications

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        CountlyStartKt.startCountly()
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
            // not a notification of the Countly server: present it as your app's own
            completionHandler([])
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if !PushForwardingKt.onNotificationResponse(response: response) {
            // not the Countly server's, or an action of your own: handle it as your app's own
        }
        completionHandler()
    }
}
```

A SwiftUI app names the delegate in its `App` with `@UIApplicationDelegateAdaptor(AppDelegate.self)`.

`CountlyPush.init` and the SDK's own init can come in either order. A device token that arrives before both are done
is kept and sent then.

A tap is not kept. A notification that starts your app is handed to `didReceive` as soon as `didFinishLaunching`
returns, and a response that comes while the SDK is not initialised is not handled: nothing is recorded, no link is
opened, and `didReceive` answers `false`. So start the SDK in `didFinishLaunching`, as the delegate above does.

## The test mode

The server has to know which of Apple's push services reaches a build:

| Build | `setTestMode` |
|---|---|
| A development build, signed with a development profile | `CountlyPushTestMode.Development` |
| A TestFlight or ad hoc build, signed with a distribution profile | `CountlyPushTestMode.TestFlightOrAdHoc` |
| A build from the App Store | none |

For a message to reach a build with a test mode, mark the message for test users when you create it in the server's
dashboard.

## The permission and the token

Registering for remote notifications needs no permission; showing notifications does. Ask for it at a moment of your
choosing:

```kotlin
fun askForNotificationPermission() {
    CountlyPush.askForNotificationPermission(0u) { granted, error ->
        // the user answered, or was not asked: without push consent nothing is asked and granted is false
    }
}
```

The completion is called on a queue of the system's, not on the main thread. The first argument is the
`UNAuthorizationOptions` to ask for; 0 asks for the badge, the sound and the alert. Once the
user answered, the SDK sends the token.

The token is sent while notifications are allowed, fully or provisionally. The SDK remembers that it was sent, and
when it finds later that the user turned notifications off, it tells the server to drop the token, once; a
registration that failed does the same. `CountlyConfigPush.setSendTokenAlways(true)` sends the token whatever the permission says, for an app
that sends silent notifications, which show the user nothing to act on.

## Consent

When your app requires consent, push needs the `push` consent (`Countly.CountlyFeatureNames.push`). With the consent
the SDK registers your app for remote notifications, at `CountlyPush.init` or whenever the consent is given later, and
the system then hands the device token to your app delegate. Without it the SDK neither registers nor sends a token,
does not ask for the permission, and records no taps.

When the consent is removed, the server is told so and drops the token, and the SDK unregisters your app from remote
notifications if it registered it. That stops your app's own remote notifications too; an app that has some registers
again itself.

## Notifications in the foreground

A notification of the Countly server that arrives while your app is in the foreground is presented as a banner and in
the notification list. `CountlyConfigPush.setShowNotificationsInForeground(false)` turns that off: `willPresent` then
answers with no options. For a notification that is not the Countly server's it answers `null`, and your delegate
decides.

## Taps and links

A tap on a notification of the Countly server, or on one of its buttons, records a `[CLY]_push_action` event with the
notification's ID and the index of what was tapped: 0 for the notification itself, 1 and up for its buttons. Then the
link of the notification or of the button is opened, as the system opens any link. `didReceive` answers `true` for
these, and `false` for everything that is your app's to handle: a notification that is not the Countly server's, an
action that is neither the tap on the notification nor one of the Countly buttons (a dismissal, an action of your own
category), and any response while there is no push consent or the SDK is not initialised.

To open links in the app itself, give the push config a handler:

```kotlin
val pushConfig = CountlyConfigPush()
    .setNotificationButtonURLHandler { url ->
        // open the link in the app and return true, or return false to have the SDK open it
        false
    }
CountlyPush.init(pushConfig)
```

The action is recorded whether or not the handler takes the link.

By default every link the system can open is opened. To have the SDK open only the links of some schemes, name
them:

```kotlin
val pushConfig = CountlyConfigPush()
    .setAllowedLinkSchemes(listOf("https", "myapp"))
CountlyPush.init(pushConfig)
```

A link of another scheme is then not opened; the tap on it is recorded all the same. The handler is asked about
every link first, whatever its scheme.

An app that shows a Countly notification's content its own way records the taps itself:

```kotlin
val userInfo = response.notification.request.content.userInfo
CountlyPush.recordActionForNotification(userInfo, 0) // the notification itself
CountlyPush.recordActionForNotification(userInfo, 1) // its first button
```

## Buttons and pictures: the notification service extension

The buttons and the picture of a rich notification are added before the notification is shown, by a notification
service extension of your app, which the system runs for notifications sent with `mutable-content`. The extension
does not link your shared framework: it uses one Swift file of this repository,
[`CountlyNotificationService.swift`](../notification-service-ios/Sources/CountlyNotificationService/CountlyNotificationService.swift),
which needs Foundation and UserNotifications only.

1. Add a Notification Service Extension target to your app in Xcode.
2. Add `CountlyNotificationService.swift` to that target. An app that uses [the Swift package](swift-api.md) adds the
   package's product `CountlyNotificationService` to the target instead, which is this file and does not bring the SDK
   into the extension. The extension's deployment target is then iOS 18.0 or later, as the package's is.
3. Call it from the extension's class. With the package's product, the class also needs
   `import CountlyNotificationService`:

```swift
import UserNotifications

class NotificationService: UNNotificationServiceExtension {
    override func didReceive(
        _ request: UNNotificationRequest,
        withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void
    ) {
        CountlyNotificationService.didReceive(request, withContentHandler: contentHandler)
    }
}
```

For a notification of the Countly server the file registers the notification's buttons as a notification category,
downloads the attachment the payload names and attaches it, then hands the content on. Any other notification is
handed on as it came.

- **Your app's own categories stay registered.** The Countly iOS SDK's extension code replaces them all with its one.
  Of the Countly notifications only the latest has its buttons: the category of an earlier one is dropped when the
  next arrives, so that their number does not grow. The other way round your app has to take care: when it calls
  `setNotificationCategories`, the set it gives replaces every category, the Countly one included, and a Countly
  notification that is still on the screen loses its buttons. Add your categories to the ones the centre has
  (`getNotificationCategories`) instead of setting yours alone.
- **The attachment** is downloaded from `http` and `https` addresses only, and plain `http` needs an App Transport
  Security exception in the extension, as any download does. When the download fails, the server answers with an
  error, or the file is not one the system takes as a picture, a sound or a video, the notification is shown without
  it. A download that takes longer than twenty seconds is given up, and the notification is shown with its buttons
  and without the attachment. That is less than the system gives an extension, about thirty seconds: when an
  extension runs out of its time, the system shows the notification as it came, without the buttons too.
- **A tap on a button** opens your app, where `didReceive` records it and opens the button's link.
- The file writes to the device's log in debug builds only.

To try a notification on a simulator, put a payload like this one in a file and send it with
`xcrun simctl push booted <your bundle ID> <the file>`. The simulator shows the notification and your app gets the
taps on it. Where this was tried, on an iOS 18 simulator, the extension was not run for a notification sent this way:
the buttons and the picture need a notification that comes through Apple's push service.

```json
{
  "aps": {
    "alert": { "title": "Hello", "body": "A message from the Countly server" },
    "mutable-content": 1
  },
  "c": {
    "i": "the-message-id",
    "l": "https://example.com/offer",
    "a": "https://example.com/picture.png",
    "b": [
      { "t": "Yes", "l": "https://example.com/yes" },
      { "t": "No", "l": "https://example.com/no" }
    ]
  }
}
```

## Not verified on a device

The SDK's tests run on a simulator with the system's notification centre replaced by a test's own, and the extension's
file has unit tests on macOS. With the [sample app](../sample/README.md) on a simulator and notifications sent by
`xcrun simctl push`, these were tried: the permission request, the token request to a Countly server, a notification
with the app in the foreground and in the background, and the taps that record the action and open the link. These
were not tried:

- a notification sent by a Countly server through APNs to a device;
- the registration of a device token on an iPhone, in each test mode;
- the extension run by the system, which limits its memory and its time: the buttons and the picture on a
  notification, and a tap on one of the buttons.
