# Changelog

## 0.3.1

- JVM: the device metrics carry the machine's model as the device, and its manufacturer: on macOS the model `sysctl`
  gives, made by Apple; on Linux the firmware's `product_name` and `sys_vendor`; on Windows the BIOS's
  `SystemProductName` and `SystemManufacturer` in the registry. Versions 0.1.0 to 0.3.0 sent neither, as the Countly
  Java SDK does. [Getting started on the JVM](docs/getting-started-jvm.md#device-metrics) describes it.

## 0.3.0

- Requests go to the onion URL only when the app says so with its proxy: `setProxy(proxy, useOnionUrl = true)`, on the
  config and on the request queue, in one call with the proxy. `setProxy(proxy)` sends to the server URL through any
  proxy. This changes what versions 0.1.0 and 0.2.0 did, which sent to the onion URL through every SOCKS5 proxy, also
  one that is not the one of Tor and reaches no onion service: an app that sends through Tor adds
  `useOnionUrl = true`. The log says which of the two URLs requests go to, and warns of an onion URL that is chosen
  and not set. [Privacy options](docs/privacy.md#tor-and-the-onion-url) describes it.
- JVM: on a Java runtime without the module `jdk.management`, which an app packaged with jlink or jpackage has unless
  it names the module, a crash report leaves the memory out. Versions 0.1.0 and 0.2.0 threw `NoClassDefFoundError`
  there when an error was recorded.

## 0.2.0

- The SDK names itself `kotlin-kmp-android`, `kotlin-kmp-ios` or `kotlin-kmp-jvm` to the server, in the form the official
  SDKs' names have. What version 0.1.0 sent stays under `kmp-native-android`, `kmp-native-ios` and `kmp-native-jvm`.
- iOS: a privacy manifest, which gives the reasons for the system's APIs the SDK uses that Apple asks a reason for. The
  Swift package brings it; an app with a Kotlin module copies it into its own, as
  [Getting started on iOS](docs/getting-started-ios.md#privacy-manifest) describes.
- An app written in Swift adds the SDK by version, as the Swift package in
  [countly-sdk-kmp-swift](https://github.com/angelix/countly-sdk-kmp-swift).
- The Swift package adds calls written for Swift to the generated API: `Countly.start(config)`, `Countly.shared` and
  `record(...)` for events and errors, with Swift's own values. A crash filter reads and changes `segmentation`,
  `metrics` and `breadcrumbs`, and `variantValues` gives an experiment's variants, where the generated getters end the
  app. [The Swift API](docs/swift-api.md#what-the-package-adds) lists them.
- The Swift package has a second product, `CountlyNotificationService`: the Swift file for an app's notification service
  extension, which an app had to copy.
- iOS: an init before the first unlock after the device restarted goes on with the stored device ID, where it generated
  another one. It reads a copy of the ID, which an app updated from 0.1.0 has from its first init after an unlock:
  [Getting started on iOS](docs/getting-started-ios.md#what-the-sdk-does-on-ios) describes it.
- iOS: a crash report has the device's disk space only when the app calls `enableDiskSpaceInCrashReports()`.

## 0.1.0

The first version: the Countly Android SDK 26.8.1 for Kotlin Multiplatform, on Android, iOS and the JVM.

- The Android SDK's features that need no UI: sessions, events and timed events, views, crash reporting, consent,
  user profiles, remote config and A/B testing, performance monitoring, device ID management, location, attribution,
  feedback widget listing, data and reporting, the request queue and explicit storage mode, the SDK behavior settings
  from the server, the health check, the SDK connection test, server-requested log gathering, certificate and public
  key pinning, request compression and multiple SDK instances.
- The Android SDK's API, with Kotlin types where Java's have no common counterpart.
- `suspend` counterparts of the callback-based calls, and flows of the SDK's state: whether it is initialised, its log
  lines, the remote config values and downloads, the device ID, consent and whether a session is running.
- Android: the activity lifecycle, automatic view tracking and orientation tracking, as the Android SDK. It runs on
  Android 7.0 (API 24) and later, and asks no core library desugaring of an app. An app compiles against Android 17
  (API 37) or later.
- iOS: the app's lifecycle from the system's notifications, Kotlin and Objective-C crash reporting, orientation
  tracking and the iOS device metrics.
- Automatic view tracking on iOS, by the iOS SDK's rules: a view for each view controller that appears, named by
  the controller itself, its title or its class, without the system's containers and the controllers the app
  excludes. The view starts again when the app returns to the foreground, as on Android.
- JVM: file storage in a directory the app chooses, or else in one of the app key's own, manual sessions by default,
  the app's `onStart`/`onStop`, a shutdown hook that saves the SDK's state, and the JVM's device metrics.
- Push notifications. On Android, the Android SDK's push through Firebase Cloud Messaging or Huawei Push Kit: the
  token, notifications and dialogs with pictures and buttons, and the recorded actions. On iOS, after the iOS SDK's
  rules: the APNs token, notifications in the foreground, recorded taps and their links, and a Swift file for the
  app's notification service extension that adds a notification's buttons and picture. Tried on an emulator and a
  simulator, not yet with a message sent through a push service: each guide lists what was not verified.
- Native crashes on Android: the dumps that Countly's `sdk-native` library writes are reported at the next start.
- Signal crashes on iOS: a signal that ends the app, as a bad memory access sends one, is reported as a fatal crash,
  as the iOS SDK reports it. Crash reports on iOS carry the binary images of their stack trace, which the server
  needs to turn its addresses into names.
- A Swift API on iOS 18 and later, which Kotlin's Swift export generates: the module `swift-package` builds the SDK
  as a Swift package, which every commit to `main` publishes on the branch `swift-package`, and an app that exports a
  Kotlin module of its own gets the SDK as the Swift module `Countly`.
  Each function that takes an `Array<String>` of names also takes a `List<String>`, the form Swift can call.
  [The Swift API](docs/swift-api.md) lists what does not come through Swift export yet.
- Privacy options, which the Android SDK does not have: a proxy for every request, HTTP or SOCKS5, that can be changed
  while the SDK runs and that holds the requests while it is not known, an onion server URL for a SOCKS5 proxy such as
  Tor's, and a timestamp offset that hides the device's clock. Device metrics go with a remote config download under
  the consent for `metrics` as well as under the one for `sessions`. [Privacy options](docs/privacy.md) describes
  them.
- Moving from an official Countly SDK: with `enableMigrationFromOfficialSdk()` on the config, the SDK takes over
  what the Countly Android SDK or the Countly iOS SDK stored in the app, once: the device ID, the requests that were
  not sent and, on Android, the events. [Moving from an official Countly SDK](docs/moving-from-the-official-sdk.md)
  says what is taken and what happens to the official SDK's data.

Not supported: widget and star-rating presentation, and content and journeys.
See [differences from the Android SDK](docs/differences-from-android-sdk.md).
