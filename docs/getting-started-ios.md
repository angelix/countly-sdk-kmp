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
  item's title; the name of its class as `NSStringFromClass` gives it, which for a Swift class has the module first,
  as in `MyApp.CheckoutViewController`, and for a private or generic Swift class is a longer generated name. A
  controller of the name of the view that runs starts no second view.
- **Left out** are the controllers that hold other screens or belong to the system, by the Countly iOS SDK's list:
  navigation, tab bar, split and page view controllers, alerts, the share sheet's and others. This SDK also leaves
  out four controllers of the keyboard that the list lacks, which appear as a text field takes the focus and would
  end the view of your screen. `setAutomaticViewTrackingExclusions` leaves out more: a name leaves out the
  controllers whose view has that name, the controllers of the class of that name, and the controllers of every
  class below that class.
- **A page sheet** that goes away brings back the view of the controller that presented it, which UIKit does not
  report as appearing again. As in the Countly iOS SDK, this holds for a controller whose `modalPresentationStyle`
  is `.pageSheet`. A sheet of another style brings back no view, and the view that ran goes on until another
  controller appears. That includes a controller presented without a style of its own, whose style read as
  `.formSheet` on the iOS 18.5 and iOS 27.0 simulators.
- **In the background** the view ends, and it starts again when the app returns, as on Android. The Countly iOS SDK
  starts none on return until another controller appears. The view that returns is the one of the controller that
  appeared last, or, when that controller is left out, the view that ran.
- **Before the app first became active, and in the background,** no view starts: a controller that appears then, as
  the first one does at launch, starts its view as the app becomes active.
- **Turned on later**, by an init with screens already in view or by the server's settings, tracking starts from
  the controller on top: the one the window's root controller shows, through the controllers presented over it, the
  top of a navigation controller and the selected tab. Its view starts a moment after the init, once the session
  began.

Consent for `views` and the server's settings are honoured at each appearance, as on Android. When consent is given
while a screen is in view, its view starts at the next appearance or return to the foreground, where the Countly iOS
SDK starts it at once. `enableAutomaticViewShortNames()` changes nothing on iOS.

A controller written in Swift names its own view like this:

```swift
class CheckoutViewController: UIViewController {
    @objc func countlyAutoViewTrackingName() -> String { "Checkout" }
}
```

To hear of the controllers, the SDK replaces `viewDidAppear:` and `viewDidDisappear:` of `UIViewController` at run
time, as the Countly iOS SDK does. It does so the first time automatic view tracking is on for an instance, whether
the config or the server turned it on, and the methods stay replaced for the life of the process. Each runs the
method it replaced first. While tracking is on for no instance, after a `halt` or when the server turned it off, that
is all they do, and without automatic view tracking the SDK replaces no method. A controller whose own
`viewDidAppear` does not call `super` is not seen. The SDK reads a controller's names as it appears and keeps no
controller alive: each is deallocated as your app lets go of it.

SwiftUI and Compose screens are not view controllers of their own: the SDK sees the controllers that host them. In
the [sample app](../sample/README.md), whose one screen is a Compose screen inside a SwiftUI app, Compose's controller
is recorded as `ComposeHostingViewController`, whichever composable it shows, and SwiftUI's root hosting controller
under the name of its class, a long generated name that starts with `_TtGC7SwiftUI19UIHostingController`. When both
appear at once, as after a full-screen controller over them goes away, each starts a view, and the outer one's
lasts a moment. An app of such screens records its views itself, through `Countly.sharedInstance().views()`.

With SwiftUI's own navigation the hosting controllers are these:

- **A screen of a `NavigationStack`** is recorded by its `navigationTitle`. Without a title it is recorded under the
  name of its hosting controller's class, which starts with `_TtGC7SwiftUI32NavigationStackHostingController` and is
  the same for every such screen.
- **A `sheet` or a `fullScreenCover`** is recorded under a class name that starts with
  `_TtGC7SwiftUI29PresentationHostingController`, whatever it shows. When it goes away no view starts for the
  screen below it: the view that ran goes on until another controller appears.
- **A tab of a `TabView`** is recorded as `SwiftUI.TabHostingController`, whichever tab it is. A tab that holds a
  `NavigationStack` is recorded by the stack's screen, after a moment as `SwiftUI.TabHostingController` when the
  `TabView` first shows.
- SwiftUI's navigation and tab bar controllers are left out, as UIKit's are, of which they are subclasses.

Tried with the sample app's `--view-tour` launch option, as a Release build on an iOS 18.5 simulator against a local
Countly server: screens that were presented, pushed and shown as a page sheet, the way back, and the app sent to
the background and brought back. The server counted each view as often as it was shown. A text field that takes
the focus was tried on iOS 18.5 and iOS 27.0 simulators: the keyboard came up and the screen's view ran on.
SwiftUI's `NavigationStack`, `TabView`, `sheet` and `fullScreenCover` were tried on the same two simulators, in a
build of the sample app with such screens added. A start with screens already in view was tried on iOS 18.5, in a
build that starts the SDK three seconds into the tour: the first view was that of the tour's screen on top. Not
tried: an iPhone, an iPad app with more than one window, and the keyboard on other iOS versions, where other
controllers of the system may appear. Exclude one that shows up among your views by its name.

## Privacy manifest

App Store Connect does not accept an app that uses one of Apple's
[required reason APIs](https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api)
without giving the reason in a privacy manifest. The SDK uses three kinds of them:

| In the manifest, after `NSPrivacyAccessedAPICategory` | Reason | What the SDK does |
|---|---|---|
| `UserDefaults` | `CA92.1` | Keeps its data in `NSUserDefaults` suites of its own |
| `FileTimestamp` | `C617.1` | Looks up whether the path of a user's picture names a file, through the library okio |
| `DiskSpace` | `7D9E.1` | Reads the disk space for crash reports, when the app asks for it |

The SDK reaches your app inside your shared module's framework, which brings no manifest of the SDK's. Copy what
[`PrivacyInfo.xcprivacy`](../swift-package/PrivacyInfo.xcprivacy) holds into the privacy manifest of your app, or into
the one of the framework when it is a dynamic one: Kotlin's guide to
[privacy manifests](https://kotlinlang.org/docs/multiplatform/multiplatform-privacy-manifest.html) shows how a framework
gets one. The disk space needs its entry also in an app that does not ask for it, as the SDK's code for it is in the
app. An app that adds the SDK as a [Swift package](swift-api.md) gets the manifest with it.

The file also lists the data the SDK collects by itself: the device ID, sessions and views, crashes, performance and
diagnostics. Add what your app gives the SDK beside that, such as a user's name, email or location. The manifest was
checked against the SDK's library, and not with an upload to App Store Connect.

A crash report has the device's disk space only after `config.enableDiskSpaceInCrashReports()`. Reason `7D9E.1` is for a
bug report that the person using the device chooses to submit, and that shows them the disk space, so an app that calls
this has to meet that condition.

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
  meanwhile are held in memory only, and are lost if the app ends first. The suite gives no values then either, so the
  SDK keeps a copy of the device ID and its type in files without
  [file protection](https://developer.apple.com/documentation/foundation/nsfileprotectionnone), and goes on with the
  same device ID. Someone who can read the files of a phone that was not unlocked since its restart can read that ID:
  leave names and email addresses out of an ID the app sets. This was tried on the simulator, with files the app may
  not read, and not on a locked iPhone.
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
[moving from an official Countly SDK](moving-from-the-official-sdk.md),
[differences from the Android SDK](differences-from-android-sdk.md).
