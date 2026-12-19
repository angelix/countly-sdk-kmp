<h1 align="center">Countly SDK for Kotlin Multiplatform</h1>

<p align="center">
  One Kotlin API for <a href="https://countly.com">Countly</a> analytics on Android, iOS and the JVM.
</p>

<p align="center">
  <a href="https://github.com/angelix/countly-sdk-kmp/actions/workflows/publish-snapshot.yml"><img src="https://img.shields.io/github/actions/workflow/status/angelix/countly-sdk-kmp/publish-snapshot.yml?branch=main&amp;label=build" alt="Build"></a>
  <a href="#installation"><img src="https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo1.maven.org%2Fmaven2%2Fio%2Fgithub%2Fangelix%2Fcountly-sdk-kmp%2Fmaven-metadata.xml&amp;label=release" alt="Release"></a>
  <a href="#installation"><img src="https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fcentral.sonatype.com%2Frepository%2Fmaven-snapshots%2Fio%2Fgithub%2Fangelix%2Fcountly-sdk-kmp%2Fmaven-metadata.xml&amp;label=snapshot" alt="Snapshot"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg?logo=kotlin&amp;logoColor=white" alt="Kotlin 2.5.0">
  <img src="https://img.shields.io/badge/Platform-Android%20%7C%20iOS%20%7C%20JVM-green.svg" alt="Platforms: Android, iOS, JVM">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-orange.svg" alt="License: MIT"></a>
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#installation">Installation</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#usage">Usage</a> ·
  <a href="#platform-support">Platform support</a> ·
  <a href="#documentation">Documentation</a>
</p>

A Kotlin Multiplatform SDK for [Countly](https://countly.com), the product analytics platform. It is a port of the
official [Countly Android SDK](https://github.com/Countly/countly-sdk-android) 26.8.1 to Kotlin: the same API and the
same behavior, written once in common code, so an app records sessions, events, views, crashes, user profiles,
remote config and performance traces with one API on Android, iOS and the JVM desktop. On top of the Android SDK's API
it adds `suspend` functions and flows for Kotlin callers.

> [!NOTE]
> This SDK is unofficial: Countly does not make or support it. Questions and bug reports about it belong in
> [this repository's issues](https://github.com/angelix/countly-sdk-kmp/issues), not with Countly.

## Features

- **One API on Android, iOS and the JVM**: the SDK is written once in common code, so one set of calls serves every
  platform.
- **The Countly Android SDK's API**: a port of version 26.8.1 with the same calls and the same behavior.
  [Differences from the Android SDK](docs/differences-from-android-sdk.md) lists what departs from it.
- **Sessions, events and views**: sessions that follow the app's lifecycle or your own calls, events with
  segmentation, timed events, and views, which Android and iOS can also track automatically.
- **Crash reporting**: the exceptions nothing caught, the ones you report yourself, and breadcrumbs. On iOS also
  Objective-C exceptions and the signals that end the app, on Android native crashes with Countly's `sdk-native`.
- **User profiles, consent and device IDs**: profile properties, consent per feature, and device ID changes with or
  without merging the data recorded so far.
- **Remote config and A/B testing**: download the values, read them from the cache, and enroll users in tests.
- **Performance monitoring**: custom traces, network traces and the app's start time.
- **Push notifications**: through Firebase or Huawei's push kit on Android and Apple's push service on iOS.
- **Coroutines and flows**: every callback-based call has a `suspend` counterpart, and the SDK's state is observable
  through flows.
- **A Swift API**: on iOS 18 and later an app written in Swift calls the SDK itself, through a Swift package that
  Kotlin's Swift export generates.
- **Privacy options**: an HTTP or SOCKS5 proxy for every request, an onion server URL for Tor, and a timestamp
  offset that hides the device's clock. [Privacy options](docs/privacy.md) describes them.
- **And more**: location, attribution, feedback widget data, certificate and public key pinning, and more than one
  SDK instance in an app.

## Installation

The SDK is one artifact for every platform. Add it to your version catalog, `gradle/libs.versions.toml`:

```toml
[versions]
countly-sdk = "0.3.0"

[libraries]
countly-sdk = { module = "io.github.angelix:countly-sdk-kmp", version.ref = "countly-sdk" }
```

Then add the dependency to your shared module's `commonMain`:

```kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.countly.sdk)
        }
    }
}
```

Without a version catalog the dependency is `implementation("io.github.angelix:countly-sdk-kmp:0.3.0")`.

A release is on [Maven Central](https://central.sonatype.com/artifact/io.github.angelix/countly-sdk-kmp) and needs no
repository beside `mavenCentral()`. Until version 1.0.0 a release can change the API or what a call does; the
[changelog](CHANGELOG.md) names every such change.

Every commit to `main` also publishes a snapshot to Maven Central's snapshot repository. A snapshot has the patch
version that follows the latest release, with `-SNAPSHOT`; the badge at the top of this page shows it. To use one, add
that repository to your project's `settings.gradle.kts`:

```kts
dependencyResolutionManagement {
    repositories {
        maven("https://central.sonatype.com/repository/maven-snapshots/")
    }
}
```

The repository keeps a snapshot for 90 days. Gradle looks for a newer snapshot once a day; run a build with
`--refresh-dependencies` to make it look at once.

To use a build of your own instead, run `./gradlew :sdk:publishToMavenLocal` in a clone of this repository and add
`mavenLocal()` to your project's repositories.

[Platform support](#platform-support) lists what each platform needs. Everything the SDK offers is in the package
`ly.count.kmp.sdk`; push notifications are in `ly.count.kmp.sdk.messaging`.

## Quick start

Initialise the SDK once, when the app starts, with your app key and your Countly server's URL. Each platform's guide
covers the details: [Android](docs/getting-started-android.md), [iOS](docs/getting-started-ios.md),
[JVM](docs/getting-started-jvm.md).

### Android

Initialise in your `Application`. The SDK then follows the app's activities by itself: sessions begin and end as the
app comes to and leaves the foreground.

```kotlin
class ExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = CountlyConfig(this, "YOUR_APP_KEY", "https://your.countly.server")
            .setLoggingEnabled(true)
        Countly.sharedInstance().init(config)
    }
}
```

### iOS

Initialise from your shared Kotlin code and call that function when the app starts. The SDK follows the app's
lifecycle through the system's notifications.

```kotlin
fun startCountly() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    Countly.sharedInstance().init(config)
}
```

On iOS 18 and later, an app written in Swift can call the SDK itself, without Kotlin code of its own. It adds the
SDK's Swift package, [countly-sdk-kmp-swift](https://github.com/angelix/countly-sdk-kmp-swift), which has a version for
each release from 0.2.0 on: [The Swift API](docs/swift-api.md) shows how.

### JVM

Tell the SDK where to keep its files and which app version to report. Sessions on the JVM are manual: the app begins
and ends them. The [JVM guide](docs/getting-started-jvm.md) shows how they follow the app's foreground instead.

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setStorageDirectory(System.getProperty("user.home") + "/.example-app/countly")
    .setApplicationVersion("1.4.0")
val countly = Countly.sharedInstance().init(config)

countly.sessions().beginSession()
// ... the app is in use
countly.sessions().endSession()
```

## Usage

The examples run in common code, after init.

### Events and timed events

```kotlin
val events = Countly.sharedInstance().events()
events.recordEvent("purchase", mapOf("item" to "premium", "tier" to 2), 1, 9.99)

events.startEvent("level")
// ... the player plays the level
events.endEvent("level", mapOf("result" to "won"), 1, 0.0)
```

### Views

```kotlin
val views = Countly.sharedInstance().views()
val viewId = views.startView("Settings", mapOf("opened_from" to "menu"))
// ... the user leaves the screen
views.stopViewWithID(viewId)
```

### Sessions

On Android and iOS, sessions follow the app's lifecycle by default; on the JVM they are manual. To begin and end them
yourself on Android and iOS, turn on manual session control:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .enableManualSessionControl()
Countly.sharedInstance().init(config)

val sessions = Countly.sharedInstance().sessions()
sessions.beginSession()
sessions.updateSession()
sessions.endSession()
```

### Crashes

With crash reporting on, the SDK reports the exceptions nothing caught. Report the ones you catch yourself, and leave
breadcrumbs that show what led to a crash:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
config.crashes.enableCrashReporting()
Countly.sharedInstance().init(config)

val crashes = Countly.sharedInstance().crashes()
crashes.addCrashBreadcrumb("profile screen opened")
try {
    loadProfile()
} catch (e: Exception) {
    crashes.recordHandledException(e)
}
```

### User profile

```kotlin
val profile = Countly.sharedInstance().userProfile()
profile.setProperties(mapOf("name" to "Jane Doe", "email" to "jane@example.com", "plan" to "pro"))
profile.incrementBy("logins", 1)
profile.save()
```

### Consent

When the app asks the user before tracking, the SDK records only the features the user agreed to.

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setRequiresConsent(true)
    .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.events))
Countly.sharedInstance().init(config)

// later, as the user changes their choices
Countly.sharedInstance().consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.crashes))
Countly.sharedInstance().consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
```

### Remote config

```kotlin
val remoteConfig = Countly.sharedInstance().remoteConfig()
remoteConfig.downloadAllKeys { result, error, _, _ ->
    if (result == RequestResult.Success) {
        println("button color: ${remoteConfig.getValue("button_color").value}")
    } else {
        println("remote config download failed: $error")
    }
}
```

### Performance monitoring

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
config.apm.enableAppStartTimeTracking()
Countly.sharedInstance().init(config)

val apm = Countly.sharedInstance().apm()
apm.startTrace("image_processing")
// ... the work being measured
apm.endTrace("image_processing", mapOf("images" to 12))
```

### Device ID

```kotlin
val deviceId = Countly.sharedInstance().deviceId()
// after the user logs in: the data recorded so far becomes theirs
deviceId.changeWithMerge("user-42")
// after the user logs out: what follows belongs to a new user
deviceId.changeWithoutMerge("guest-7c1e")
```

### Push notifications

Push is set up on each platform, with Firebase or Huawei's push kit on Android and Apple's push service on iOS.
The guides for [Android](docs/push-notifications-android.md) and [iOS](docs/push-notifications-ios.md) show each
step.

### Coroutines and flows

Every callback-based call has a `suspend` counterpart that returns what the callback would receive, and the SDK's
state is observable through flows.

```kotlin
suspend fun refreshRemoteConfig() {
    val remoteConfig = Countly.sharedInstance().remoteConfig()
    val result = remoteConfig.downloadAllKeys()
    if (result.requestResult == RequestResult.Success) {
        println("button color: ${remoteConfig.getValue("button_color").value}")
    }
}
```

```kotlin
fun CoroutineScope.observeCountly() {
    val countly = Countly.sharedInstance()
    launch { countly.remoteConfig().cachedValues.collect { values -> println("remote config keys: ${values.keys}") } }
    launch { countly.deviceId().state.collect { state -> println("device ID ${state.id} (${state.type})") } }
    launch { countly.consent().state.collect { consents -> println("consents: $consents") } }
    launch { countly.sessions().isRunning.collect { running -> println("session running: $running") } }
    launch { countly.logMessages.collect { message -> println("${message.level}: ${message.message}") } }
}
```

[Kotlin additions](docs/kotlin-additions.md) lists them all.

## Platform support

| Platform | Kotlin targets | Requirements |
|---|---|---|
| Android | `android` | minSdk 24 (Android 7.0); compileSdk 37 |
| iOS | `iosArm64` (devices), `iosSimulatorArm64` (simulators on Apple silicon) | iOS 15; iOS 18 for the [Swift API](docs/swift-api.md) |
| JVM (desktop and server) | `jvm` | Java 17 |

The SDK is built with Kotlin 2.5.0; apps use Kotlin 2.5.0 or later.

| Feature | Android | iOS | JVM |
|---|---|---|---|
| Sessions | Automatic or manual | Automatic or manual | Manual, or from the app's `onStart`/`onStop` |
| Events and timed events | Yes | Yes | Yes |
| Views | Manual and automatic | Manual and automatic | Manual |
| Crash reporting | Yes | Kotlin and Objective-C exceptions, and signals | Yes |
| Consent | Yes | Yes | Yes |
| User profiles | Yes | Yes | Yes |
| Remote config and A/B testing | Yes | Yes | Yes |
| Performance monitoring (APM) | Yes | Yes | Yes |
| Device ID management | Yes | Yes | Yes |
| Location and attribution | Yes | Yes | Yes |
| Feedback widgets: listing, data, manual reporting | Yes | Yes | Yes |
| Orientation tracking | Yes | Yes | Not applicable |
| Certificate and public key pinning | Yes | Yes | Yes |
| Proxy, onion server URL and timestamp offset | Yes | Yes | Yes |
| Multiple SDK instances | Yes | Yes | Yes |
| Push notifications | Yes, through FCM or HMS | Yes, through APNs | Not applicable |
| Feedback widget and star-rating presentation | No | No | No |
| Content and journeys | No | No | No |
| Native (NDK, signal) crashes | Yes, with Countly's `sdk-native` | Yes: the signals that end the app | Not applicable |

[Differences from the Android SDK](docs/differences-from-android-sdk.md) lists what each platform does differently and
everything that is not supported.

Push notifications were tried on an emulator and a simulator, not yet with a message sent through Firebase, Huawei's
push kit or Apple's push service. The guides for [Android](docs/push-notifications-android.md#not-verified-on-a-device)
and [iOS](docs/push-notifications-ios.md#not-verified-on-a-device) list what was not verified.

## Sample app

[`sample`](sample/README.md) holds an Android, an iOS and a desktop app that share one Compose Multiplatform screen,
with a section for each feature of the SDK, and a local Countly server to report to. The sample builds the SDK from
this repository.

## Documentation

- Getting started on [Android](docs/getting-started-android.md), [iOS](docs/getting-started-ios.md) and the
  [JVM](docs/getting-started-jvm.md)
- Push notifications on [Android](docs/push-notifications-android.md) and [iOS](docs/push-notifications-ios.md)
- [Kotlin additions](docs/kotlin-additions.md): `suspend` functions and flows
- [Privacy options](docs/privacy.md): a proxy, Tor and the onion URL, the timestamp offset
- [The Swift API](docs/swift-api.md): calling the SDK from Swift, on iOS 18 and later
- [Moving from an official Countly SDK](docs/moving-from-the-official-sdk.md): taking over its device ID and unsent
  requests
- [Differences from the Android SDK](docs/differences-from-android-sdk.md)
- The API reference: `./gradlew :sdk:dokkaGenerate` writes it to `sdk/build/dokka/html`
- [Changelog](CHANGELOG.md)
- [Releasing](RELEASING.md): how a snapshot and a release are published
- [Upstream sources](UPSTREAM.md): the upstream releases this SDK follows, and which of their files it ports

## Build

```bash
./gradlew :sdk:check                # the tests on the JVM, on Android's host and on an iOS simulator, and the ABI check
./gradlew :swift-package:check      # exports the Swift package and checks its API against the SDK's
./gradlew :end-to-end-tests:jvmTest # the SDK against a real Countly server, which it runs in Docker
./gradlew :sdk:publishToMavenLocal  # a build of your own, for mavenLocal()
./gradlew :sdk:dokkaGenerate        # the API reference, in sdk/build/dokka/html
```

The build uses a Java 17 toolchain. The iOS targets and the Swift package build on a Mac with Xcode.

## Contributing

Bug reports and pull requests are welcome. The SDK follows the Countly Android SDK: [Upstream sources](UPSTREAM.md)
names the release it ports and the files it ports from, and
[Differences from the Android SDK](docs/differences-from-android-sdk.md) what departs from it.

## License

MIT, see [LICENSE](LICENSE). The SDK is a port of the Countly Android SDK, whose copyright the license keeps.
