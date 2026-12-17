# The Swift API

An app written in Swift can call the SDK through a Swift API that Kotlin's
[Swift export](https://kotlinlang.org/docs/native-swift-export.html) generates from the SDK's Kotlin API. The app
writes `import Countly` and gets Swift strings, dictionaries and optionals, `async` functions for the `suspend` ones
and `AsyncSequence`s for the flows. No Objective-C header is in between, and the app needs no Kotlin code of its own.

Swift export is in Beta in Kotlin 2.5.0. The generated API can change with a later Kotlin version, and some of the
SDK's API does not come through it yet: [What is different or missing](#what-is-different-or-missing) lists it.

## Requirements

- A deployment target of iOS 18.0 or later, and Xcode 16 or later. Swift export sets both.
- Kotlin 2.5.0 or later, for an app that has a Kotlin module of its own.

An app with a lower deployment target uses the SDK from its shared Kotlin module, through the Objective-C framework
that module builds, as [Getting started on iOS](getting-started-ios.md) describes. Do not link both into one Xcode
target: it would hold two Kotlin runtimes.

## An app without Kotlin code

From version 0.2.0 on, each release of the SDK is a version of the Swift package in
[countly-sdk-kmp-swift](https://github.com/angelix/countly-sdk-kmp-swift). In Xcode choose File > Add Package
Dependencies, enter `https://github.com/angelix/countly-sdk-kmp-swift`, choose the version, and add the product
`CountlySDKLibrary` to the app's target. A package manifest names it as
`.package(url: "https://github.com/angelix/countly-sdk-kmp-swift", from: "0.2.0")`.

For what is not released yet, every commit to `main` publishes the package on the branch `swift-package` of the SDK's
own repository: `.package(url: "https://github.com/angelix/countly-sdk-kmp", branch: "swift-package")`, or in Xcode
that address with the branch as the dependency rule. The branch holds the package of the last commit only, as one
commit that each publication replaces. Xcode keeps the commit an app was resolved to in `Package.resolved`. Once that
package was replaced, a fresh checkout of the app may not find it: File > Packages > Update to Latest Package Versions
moves the app to the package the branch holds.

To use a build of your own instead, run `./gradlew :swift-package:exportReleaseSwiftPackage` in a clone of this
repository, on a Mac with Xcode. It writes the package to `swift-package/SwiftPackage/Release`. In Xcode choose File >
Add Package Dependencies > Add Local, select that directory, and add the product `CountlySDKLibrary` to the app's
target.

`./gradlew :swift-package:exportDebugSwiftPackage` writes a package with the debug binary to
`swift-package/SwiftPackage/Debug`. The directory the app added decides which binary it gets, not Xcode's build
configuration.

The package holds the generated Swift sources and a static library with the SDK, the libraries it uses and the Kotlin
runtime, once for devices and once for simulators on Apple silicon. The release package is 41 MB, 20 MB for each
library, and the debug package 155 MB. The published package is the release one. A version's library is downloaded as a
zip file of 11 MB from the SDK's release on GitHub.

Its second product, `CountlyNotificationService`, is for an app's notification service extension, which adds the buttons
and the picture of a push notification: [Push notifications on iOS](push-notifications-ios.md) shows how. It does not
link the SDK into the extension.

The package brings the SDK's privacy manifest, which gives Apple the reasons for the system's APIs the SDK uses.
[Getting started on iOS](getting-started-ios.md#privacy-manifest) says what it holds, and what an app adds to its own.

The app starts the SDK when it launches. `Countly.shared` is then the instance it calls:

```swift
import Countly

func startCountly() {
    let config = CountlyConfig(appKey: "YOUR_APP_KEY", serverURL: "https://your.countly.server")
    _ = config.setLoggingEnabled(enabled: true)
    Countly.start(config)
}
```

## An app with its own Kotlin module

An app that exports a Kotlin module of its own to Swift gets the SDK through that module, and does not add the package
above as well. The module depends on the SDK with `api`, so that the whole of the SDK's API is exported and not only
the part the module's own API names:

```kts
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

kotlin {
    export {
        @OptIn(ExperimentalSwiftExportDsl::class)
        swift {
            moduleName = "Shared"
            swiftPackageIntegration {}
        }
    }

    sourceSets {
        commonMain.dependencies {
            api("io.github.angelix:countly-sdk-kmp:0.1.0")
        }
    }
}
```

The SDK names its Swift module itself: whatever the app's module is called, the SDK arrives as the module `Countly`,
with its types at the top level, as in this guide.

This was tried with the SDK taken from a Maven repository and with `swiftPackageIntegration`, which writes a Swift
package as above. `xcodeIntegration`, which builds the Kotlin code in a build phase of Xcode, was not tried.
[Kotlin's setup guide](https://kotlinlang.org/docs/native-swift-export-setup.html) describes both, and what is known
not to work yet.

Such an app gets the generated API alone, without [what the package adds](#what-the-package-adds) to it. In the code of
this guide it writes `Countly.Companion.shared.sharedInstance()` for `Countly.shared`.

## What the package adds

Most of the Swift API is generated. The package adds a few calls written for Swift, in
[`SwiftCalls.swift`](../swift-package/Sources/Countly/SwiftCalls.swift), which an app gets with `import Countly` too:

| Call | What it does |
|---|---|
| `Countly.start(config)` | Starts the shared instance |
| `Countly.shared` | The shared instance |
| `record("purchase", segmentation: …, count: …, sum: …)` | Records an event. All but the name can be left out |
| `record(error, segmentation: …)` | Reports a Swift error as a crash that did not end the app |
| `crash.segmentation`, `crash.metrics`, `crash.breadcrumbs` | What a crash filter reads and changes |
| `experiment.variantValues` | The values of an experiment's variants |

Their dictionaries are `[String: Any]` and take Swift's own values: a text, a number, an `Int` too, a flag, or a list of
them. Any other value, such as a `Date`, is left out. A whole number they give is an `Int`.

## How the API reads in Swift

The generated API is the Kotlin API under the names Kotlin gave it. Kotlin's
[mapping of Kotlin to Swift](https://kotlinlang.org/docs/native-swift-export-mappings.html) has the rules; these are
the ones an app meets first.

| In Kotlin | In Swift |
|---|---|
| `Countly.sharedInstance()` | `Countly.Companion.shared.sharedInstance()` |
| `countly.init(config)` | ``countly.`init`(config: config)``, as `init` is a word of Swift's own |
| The arguments of a call | Each carries the name of its Kotlin parameter: `recordEvent(key: "purchase", count: 1)` |
| A parameter with a default value | Has none in Swift. The SDK's API is overloads nearly everywhere, as the Android SDK's |
| `Int` | `Int32`. A number written out is taken as it is; a Swift `Int` is converted, `Int32(items)` |
| `Map<String, Any?>` segmentation and properties | A dictionary: `["plan": "yearly", "trial": false]` |
| A number in such a dictionary, or given as a value of type `Any?` | An `Int32`, an `Int64` or a `Double`: `["items": Int32(items)]`. A Swift `Int` does not compile there |
| `Array<String>` of feature names, keys or certificates | The form that takes a list: `giveConsent(featureNames: ["events"])` |
| A setter that returns the config, for chaining | Returns it in Swift too; `_ =` drops it without a warning |
| A callback interface, such as `RCDownloadCallback` | A closure handed to the function named after it: `rcDownloadCallback { … }` |
| A `suspend` function | An `async` function that throws: `try await` |
| A `StateFlow` | `.value` for what it holds now, `.asAsyncSequence()` for that and each change |
| A `SharedFlow`, such as `logMessages` | `.asAsyncSequence()` |
| An enum entry, such as `RequestResult.Success` | `.Success` |
| A value of type `Any?`, such as a remote config value | Cast to its Swift type: `value as? String`. A number is an `Int32`, an `Int64` when it is beyond one, or a `Double`, and never an `Int` |
| An `Array<String>` the SDK returns, as `testingGetVariantsForKey` does | Kotlin's `Array`: `variants.size`, `variants[0] as? String` |
| `ly.count.kmp.sdk.messaging.CountlyPush` | `messaging.CountlyPush.shared` |
| `UNAuthorizationOptions`, `UNNotificationPresentationOptions` | Their raw value as a `UInt64` |

### Events and consent

```swift
func recordPurchase(items: Int) {
    Countly.shared.record("purchase", segmentation: ["plan": "yearly", "items": items], sum: 49.9)
}
```

In a dictionary for the generated API a number is written with its type. A number written out, as `["items": 3]`, is a
`Double` there. An event's segmentation takes it all the same, and so does the result of an NPS or rating widget, whose
`rating` may be a whole number of any type: the SDK reports `["rating": 9]` as the integer 9. A Swift `Int` does not
compile in the dictionary, so it is converted:

```swift
func reportNpsRating(of widget: ModuleFeedback.CountlyFeedbackWidget, rating: Int, comment: String) {
    let feedback = Countly.shared.feedback()
    feedback.reportFeedbackWidgetManually(
        widgetInfo: widget, widgetData: nil, widgetResult: ["rating": Int32(rating), "comment": comment]
    )
}
```

```swift
func giveAnalyticsConsent() {
    let consent = Countly.shared.consent()
    consent.giveConsent(featureNames: ["sessions", "events", "views"])
}
```

### Crashes

A crash filter is a closure that returns true for a crash that is not to be sent:

```swift
func leaveOutCrashesOfThePlayer(config: CountlyConfig) {
    _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
        crash.getStackTrace().contains("VideoPlayer")
    })
}
```

A filter also reads and changes the crash's segmentation, metrics and breadcrumbs:

```swift
func leaveCardNumbersOutOfCrashes(config: CountlyConfig) {
    _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
        crash.segmentation["card"] = nil
        crash.breadcrumbs.removeAll { $0.contains("card") }
        return false
    })
}
```

A Swift error is reported with its description and the stack of the call that reports it:

```swift
func report(_ error: Error) {
    Countly.shared.record(error, segmentation: ["screen": "checkout"])
}
```

### Remote config, awaited or with a callback

```swift
func refreshRemoteConfig() async throws {
    let remoteConfig = Countly.shared.remoteConfig()
    let result = try await remoteConfig.downloadAllKeys()
    if result.requestResult == .Success, let color = remoteConfig.getValue(key: "button_color").value as? String {
        print("button color: \(color)")
    }
}
```

A download that fails does not throw: its result says so, as in Kotlin. What an awaited call throws is the
`CancellationError` of a task that was cancelled.

```swift
func refreshRemoteConfig(completion: @escaping (Bool) -> Void) {
    let remoteConfig = Countly.shared.remoteConfig()
    remoteConfig.downloadAllKeys(callback: rcDownloadCallback { result, error, fullValueUpdate, downloadedValues in
        completion(result == .Success)
    })
}
```

### Flows

A flow that holds a state gives it at once:

```swift
func isCountlyStarted() -> Bool {
    Countly.shared.initialized.value
}
```

Every flow is followed as an asynchronous sequence. Cancelling the task ends it:

```swift
func followRemoteConfig() -> Task<Void, Error> {
    let cachedValues = Countly.shared.remoteConfig().cachedValues
    return Task {
        for try await values in cachedValues.asAsyncSequence() {
            print("remote config keys: \(values.keys.sorted())")
        }
    }
}
```

[Kotlin additions](kotlin-additions.md) lists the SDK's `suspend` functions and flows.

### Automatic view tracking

With automatic view tracking on, the SDK records a view for each view controller that appears. An exclusion is the
name of a view or of a class; the name of a Swift class starts with its module, and a private or generic class has a
longer generated name, which NSStringFromClass gives:

```swift
func startCountlyWithAutomaticViews() {
    let config = CountlyConfig(appKey: "YOUR_APP_KEY", serverURL: "https://your.countly.server")
    _ = config.enableAutomaticViewTracking()
        .setAutomaticViewTrackingExclusions(names: ["Debug menu", "MyApp.OnboardingViewController"])
    Countly.start(config)
}
```

A view controller names its own view with this function, which has to be visible to Objective-C. Without it the
view takes the controller's title, or else the name of its class.
[Getting started on iOS](getting-started-ios.md#automatic-view-tracking) describes what is recorded and when:

```swift
class CheckoutViewController: UIViewController {
    @objc func countlyAutoViewTrackingName() -> String { "Checkout" }
}
```

### Push notifications

With the Swift API the app's delegates call the SDK's push code themselves, where an app on the Objective-C framework
forwards to functions of its Kotlin module. [Push notifications on iOS](push-notifications-ios.md) describes what each
call does, what the app has to set up, and what was not verified on a device.

```swift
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
```

```swift
func askForNotificationPermission() {
    let options: UNAuthorizationOptions = [.alert, .badge, .sound]
    messaging.CountlyPush.shared.askForNotificationPermission(options: UInt64(options.rawValue)) { granted, error in
        // the user answered, or was not asked: without push consent nothing is asked and granted is false
    }
}
```

The delegate above compiles against the generated API and was not run in an app. Of its calls, the Swift tests make
the one that asks for the permission.

## What is different or missing

- **A Kotlin exception ends the app.** Swift can not catch what a Kotlin function throws, unless the function is
  `async`. The SDK throws on purpose in three places:
  - `init`, for a config without a server URL or an app key, with an empty device ID, or with certificate pinning
    given a list that is empty or holds a certificate it can not read;
  - the module accessors, `events()`, `consent()` and the others, when they are called before `init`: ask
    `isInitialized()` first where the order is not certain;
  - `ratings().recordRatingWidgetWithID`, for a widget ID that is nil or empty.
- **Three getters of a crash end the app**: `getCrashSegmentation()`, `getCrashMetrics()` and `getBreadcrumbs()` of the
  `CrashData` that a crash filter sees. They return Kotlin's changeable collections, which Swift export does not
  support: the generated call fails when it is made. A filter written in Swift uses the package's `segmentation`,
  `metrics` and `breadcrumbs` instead. Without the package it reads `crashSegmentationKeys()` and the
  `crashSegmentationValue(key:)` of each, `crashMetricsKeys()` and `crashMetricsValue(key:)`, and `breadcrumbList()`.
- **A map of mixed values that the SDK returns ends the app** when a value in it is a string: the generated code can
  not turn it into a Swift dictionary. In the SDK's API that is `ExperimentInformation.variants`, of the experiments
  that `testingGetAllExperimentInfo()` returns: the package's `variantValues` gives them, or else `variantNames()`,
  `variantKeys(variantName:)` and `variantValue(variantName:key:)`. Maps of the SDK's own types, such as the remote
  config values, and maps the app gives to the SDK are not affected.
- **The functions that take an `Array<String>`** are not in the Swift API. Each has a form that takes a list, which
  is.
- **No default arguments**: every argument of a call is written out.
- **Warnings in the generated code.** A clean build reports warnings in the package's generated Swift sources, 163
  of them with Xcode 27.2: code that is never run, casts that always succeed, and the SDK's deprecated callbacks. None
  is in the app's code.

The first three hold for Kotlin 2.5.0, the version the SDK is built with.

## The Swift tests

`swift-package/SwiftTests` is a Swift package of tests that call the generated API on a simulator, with a local HTTP
listener for the server. They are not part of `./gradlew check`. To run them, run
`swift-package/run-swift-tests.sh`: it builds the debug package with
`./gradlew :swift-package:exportDebugSwiftPackage`, then runs `xcodebuild test -scheme CountlySwiftTests` in
`swift-package/SwiftTests`, on the simulator whose identifier it is given or else on the first iPhone of the newest
iOS the Mac has a simulator for. With `SWIFT_PACKAGE_BUILD=Release` in its environment, the script does the same with
the release package. The Swift code of this guide is built with the tests, from
`swift-package/SwiftTests/Sources/GuideSamples`. The package was run on simulators only, not on a device.

`./gradlew :swift-package:check` builds the debug package and compares its Swift API with the SDK's ABI dump,
`sdk/api/sdk.klib.api`. It fails when a function of the SDK is not in the Swift API, apart from the forms that take
an `Array`, and when Swift export marked something as unavailable.

On every commit to `main`, the workflow `.github/workflows/publish-swift-package.yml` runs that check and the Swift
tests, on the debug package and on the release one, and publishes the release package only when all pass.
For a release, `.github/workflows/publish-release.yml` runs the check and the tests on the release package before it
publishes the version.
