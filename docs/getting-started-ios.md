# Getting started on iOS

On iOS the SDK runs in your app's shared Kotlin module, on iOS 15 and later, on devices (`iosArm64`) and on simulators
on Apple silicon (`iosSimulatorArm64`). Add it to the shared module's `commonMain` as the
[README](../README.md#installation) shows. The SDK has no Swift API of its own: your Kotlin code calls it, and your
Swift code calls your Kotlin code.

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

## What the SDK does on iOS

- **Lifecycle**: from the first init on, the SDK follows the system's notifications. A session begins when the app
  becomes active and ends when it enters the background, and when the app is about to terminate the SDK writes what it
  holds in memory to storage. The app's calls `onStart`, `onStop` and `onConfigurationChanged` exist on Android and the
  JVM only.
- **Views**: the app records its views through `Countly.sharedInstance().views()`. Automatic view tracking is not
  available on iOS: `enableAutomaticViewTracking()` logs a warning at init and changes nothing.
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
  Signal crashes (a bad memory access, for example) are not reported yet.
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
