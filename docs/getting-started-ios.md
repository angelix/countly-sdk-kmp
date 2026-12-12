# Getting started on iOS

On iOS the SDK runs in your app's shared Kotlin module, on iOS 15 and later, on devices (`iosArm64`) and on simulators
on Apple silicon (`iosSimulatorArm64`). Add it to the shared module's `commonMain` as the
[README](../README.md#installation) shows. Your Kotlin code calls the SDK, and your Swift code calls your Kotlin code.
An app on iOS 18 or later can call the SDK from Swift instead: see [The Swift API](swift-api.md).

## Initialising

Write a function in your shared module that initialises the SDK:

```kotlin
fun startCountly() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    Countly.sharedInstance().init(config)
}
```

Call it once, when the app starts. If the function is in a file named `CountlyStart.kt` of a framework named `Shared`,
a SwiftUI app calls it like this:

```swift
import SwiftUI
import Shared

@main
struct ExampleApp: App {
    init() {
        CountlyStartKt.startCountly()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
```

A UIKit app calls it from `application(_:didFinishLaunchingWithOptions:)`.

Keep the SDK's calls in Kotlin. An exception thrown by Kotlin code that Swift called, such as the one `init` throws for
pinned certificates it can not read, ends the app.

## Automatic view tracking

The SDK can record a view for each view controller that appears, by the rules of the Countly iOS SDK:

```kotlin
fun startCountlyWithAutomaticViews() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .enableAutomaticViewTracking()
        .setAutomaticViewTrackingExclusions(listOf("Debug menu", "MyApp.OnboardingViewController"))
    Countly.sharedInstance().init(config)
}
```

A view starts when a view controller appeared, which is when its `viewDidAppear` ran, while the app is active. It
ends when the next one starts.

- **Its name** is the first that is there of: what the controller's own `countlyAutoViewTrackingName` method
  returns; the controller's `title`; the text of a label that is its navigation item's title view; its navigation
  item's title; the name of its class, which for a Swift class starts with the module, as in
  `MyApp.CheckoutViewController`. A controller of the name of the view that runs starts no second view.
- **Left out** are the controllers that hold other screens or belong to the system, by the Countly iOS SDK's list:
  navigation, tab bar, split and page view controllers, alerts, the keyboard's, the share sheet's and others.
  `setAutomaticViewTrackingExclusions` leaves out more: a name leaves out the controllers whose view has that name,
  the controllers of the class of that name, and the controllers of every class below that class.
- **A page sheet** that goes away brings back the view of the controller that presented it, which UIKit does not
  report as appearing again.
- **In the background** the view ends, and it starts again when the app returns, as on Android. The Countly iOS SDK
  starts none on return until another controller appears.
- **While the app is not active** no view starts: a controller that appears before the app became active, as the
  first one does at launch, starts its view as the app becomes active.
- **Turned on later**, by an init with screens already in view or by the server's settings, tracking starts from
  the controller on top: the one the window's root controller shows, through the controllers presented over it, the
  top of a navigation controller and the selected tab.

Consent for `views` and the server's settings are honoured at each appearance, as on Android.
`enableAutomaticViewShortNames()` changes nothing on iOS.

A controller written in Swift names its own view like this:

```swift
class CheckoutViewController: UIViewController {
    @objc func countlyAutoViewTrackingName() -> String { "Checkout" }
}
```

To hear of the controllers, the SDK replaces `viewDidAppear:` and `viewDidDisappear:` of `UIViewController` at run
time, as the Countly iOS SDK does. It does so the first time automatic view tracking is on for an instance, whether
the config or the server turned it on, and the methods stay replaced for the life of the process. Each runs the
method it replaced first. Without automatic view tracking the SDK replaces no method.

SwiftUI and Compose screens are not view controllers of their own: the SDK sees the controllers that host them. In
the [sample app](../sample/README.md), whose one screen is a Compose screen inside a SwiftUI app, Compose's controller
is recorded as `ComposeHostingViewController`, whichever composable it shows, and SwiftUI's root hosting controller
under the name of its class, a long generated name that starts with `_TtGC7SwiftUI19UIHostingController`. When both
appear at once, as after a full-screen controller over them goes away, each starts a view, and the outer one's
lasts a moment. An app of such screens records its views itself, through `Countly.sharedInstance().views()`.

Tried with the sample app's `--view-tour` launch option, as a Release build on an iOS 18.5 simulator against a local
Countly server: screens that were presented, pushed and shown as a page sheet, the way back, and the app sent to
the background and brought back. The server counted each view as often as it was shown. Not tried: an iPhone, an
iPad app with more than one window, and SwiftUI's own navigation.

## What the SDK does on iOS

- **Lifecycle**: from the first init on, the SDK follows the system's notifications. A session begins when the app
  becomes active and ends when it enters the background, and when the app is about to terminate the SDK writes what it
  holds in memory to storage. The app's calls `onStart`, `onStop` and `onConfigurationChanged` exist on Android and the
  JVM only.
- **Views**: the app records its views through `Countly.sharedInstance().views()`, and with
  `enableAutomaticViewTracking()` the SDK records one for each view controller that appears: see
  [automatic view tracking](#automatic-view-tracking).
- **Orientation**: the SDK records the orientation of the app's interface, portrait or landscape, as it changes.
- **Storage**: each SDK instance keeps its data in a `NSUserDefaults` suite of its own, and its request queue, which can
  grow past the 4 MB a suite holds on devices, in a file in the app's Application Support directory, as the official
  iOS SDK does. The suites are not the official iOS SDK's, so an app moving from it starts with a new device ID unless
  it sets one. When the app runs before the device was first unlocked after a restart, the queue's file can not be read
  yet: its requests are kept, and the ones recorded meanwhile join them once it can be. Until then the ones recorded
  meanwhile are held in memory only, and are lost if the app ends first.
- **Crashes**: with `config.crashes.enableCrashReporting()`, the SDK reports Kotlin exceptions nothing caught and
  Objective-C exceptions nothing caught, then hands them on to the handlers that were in place before it. A crash
  report carries the crashing thread's stack trace only, so `enableRecordAllThreadsWithCrash()` adds nothing on iOS.
  Its lines are sent whole, as the iOS SDK sends them, unless `setMaxStackTraceLineLength` or the server sets a length.
  A report also carries what the server needs to turn the trace's addresses into names once the app's symbol files
  (dSYM) are uploaded, as the iOS SDK sends it: the binary images the addresses are in, each with the address it is
  loaded at and its build UUID (`_binary_images`), and the name, build UUID and architecture of the app's executable
  (`_executable_name`, `_build_uuid`, `_architecture`). The architecture is the one the app is built for, `arm64`,
  where the iOS SDK can name `arm64e` when system libraries are in the trace.
  The SDK also catches the signals that end an app, as the iOS SDK does: `SIGABRT`, `SIGILL`, `SIGSEGV`, `SIGFPE`,
  `SIGBUS`, `SIGTRAP`, and `SIGPIPE` unless the app handles it itself. A signal is reported as a fatal crash named
  after it, `Fatal Signal: App terminated by SIGSEGV`, with the stack of the thread it came to, and is then handed to
  the action that was in place before the SDK's, so the app ends as it would have. A signal the app ignores stays
  ignored, and the signal that follows an exception nothing caught is not reported as a second crash. A signal that
  comes to a second thread while the first one's crash is being recorded waits for that report, three seconds at
  most. The stack trace is the one `backtrace()` gives inside the handler, as the iOS SDK's is: the function the
  signal came in stands in it at its last call to another function, not at the instruction that failed, and a
  function that called no other is missing, so the trace starts at its caller. Not reported:
  a crash while a debugger is attached, which takes the signal first; a stack that ran out, which leaves the handler
  no room to run; and an app the system ends, for its memory or for not answering. The crash is recorded in the
  crashing process, as the iOS SDK records it, which can not work in every state a crash leaves a process in: when it
  does not, the app ends without a report, or, where the crash left its thread holding a lock the recording needs,
  stops answering until the system or the user ends it. PLCrashReporter, which the iOS SDK can use in place of its
  own handlers, is not supported. With the [sample app](../sample/README.md) on a simulator, an `abort()` and a
  write to a bad address were tried against a local Countly server, which listed each as a fatal crash with its
  stack trace and binary images. A crash on a thread of Swift code, symbols on the server and an iPhone were not
  tried.
- **Device metrics**: the device model, OS version, screen density, carrier, locale and app version are read as the
  official iOS SDK reads them. The screen resolution is the screen's own size in pixels, in portrait orientation,
  where the official iOS SDK reports the size of the app's window, which differs in landscape and in Split View.
- **App start time**: with `config.apm.enableAppStartTimeTracking()`, the time from the process's start until the app
  is loaded. A launch the system prewarmed the process for records none, nor does a first screen more than a minute
  after the process started, as after a launch in the background, since the process started long before the user
  opened the app; `setAppStartTimestampOverride` gives the start for them.
- **Networking**: requests go through Ktor with the Darwin engine. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) answer the server trust challenge: the system's evaluation
  first, then the pins.

Next: [push notifications](push-notifications-ios.md), [Kotlin additions](kotlin-additions.md),
[differences from the Android SDK](differences-from-android-sdk.md).
