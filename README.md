# Countly SDK for Kotlin Multiplatform

A Kotlin Multiplatform SDK for [Countly](https://countly.com), the product analytics platform. It is a port of the
official [Countly Android SDK](https://github.com/Countly/countly-sdk-android) 26.8.1 to Kotlin: the same API and the
same behavior, written once in common code, so an app records sessions, events, views, crashes, user profiles,
remote config and performance traces with one API on Android, iOS and the JVM desktop. On top of the Android SDK's API
it adds `suspend` functions and flows for Kotlin callers.

## Platforms

| Platform | Kotlin targets | Requirements |
|---|---|---|
| Android | `android` | minSdk 26 (Android 8.0) |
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
| Multiple SDK instances | Yes | Yes | Yes |
| Push notifications | Yes, through FCM or HMS | Yes, through APNs | Not applicable |
| Feedback widget and star-rating presentation | Not yet | Not yet | Not yet |
| Content and journeys | Not yet | Not yet | Not yet |
| Native (NDK, signal) crashes | Yes, with Countly's `sdk-native` | Yes: the signals that end the app | Not applicable |

[Differences from the Android SDK](docs/differences-from-android-sdk.md) lists what each platform does differently and
everything that is not supported yet.

Push notifications were tried on an emulator and a simulator, not yet with a message sent through Firebase, Huawei's
push kit or Apple's push service. The guides for [Android](docs/push-notifications-android.md#not-verified-on-a-device)
and [iOS](docs/push-notifications-ios.md#not-verified-on-a-device) list what was not verified.

## Installation

Every commit to `main` publishes a snapshot of the SDK to Maven Central's snapshot repository. Add that repository
to your project's `settings.gradle.kts`:

```kts
dependencyResolutionManagement {
    repositories {
        maven("https://central.sonatype.com/repository/maven-snapshots/")
    }
}
```

Then add the dependency to your shared module's `commonMain`:

```kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.angelix:countly-sdk-kmp:0.1.0-SNAPSHOT")
        }
    }
}
```

The repository keeps a snapshot for 90 days. Gradle looks for a newer snapshot once a day; run a build with
`--refresh-dependencies` to make it look at once.

A release goes to Maven Central itself, under the same coordinates without `-SNAPSHOT`, and needs no repository
beside `mavenCentral()`.

To use a build of your own instead, run `./gradlew :sdk:publishToMavenLocal` in a clone of this repository and add
`mavenLocal()` to your project's repositories.

Everything the SDK offers is in the package `ly.count.kmp.sdk`; push notifications are in
`ly.count.kmp.sdk.messaging`.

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

On iOS 18 and later, an app written in Swift can call the SDK itself, without Kotlin code of its own. It adds this
repository as a Swift package, with the branch `swift-package`: [The Swift API](docs/swift-api.md) shows how.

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

## Using the SDK

The examples run in common code, after init.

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

## Kotlin additions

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

## Sample app

[`sample`](sample/README.md) holds an Android, an iOS and a desktop app that share one Compose Multiplatform screen,
with a section for each feature of the SDK, and a local Countly server to report to. The sample builds the SDK from
this repository.

## Documentation

- Getting started on [Android](docs/getting-started-android.md), [iOS](docs/getting-started-ios.md) and the
  [JVM](docs/getting-started-jvm.md)
- Push notifications on [Android](docs/push-notifications-android.md) and [iOS](docs/push-notifications-ios.md)
- [Kotlin additions](docs/kotlin-additions.md): `suspend` functions and flows
- [The Swift API](docs/swift-api.md): calling the SDK from Swift, on iOS 18 and later
- [Differences from the Android SDK](docs/differences-from-android-sdk.md)
- The API reference: `./gradlew :sdk:dokkaGenerate` writes it to `sdk/build/dokka/html`
- [Changelog](CHANGELOG.md)
- [Releasing](RELEASING.md): how a snapshot and a release are published
- [Upstream sources](UPSTREAM.md): the upstream releases this SDK follows, and which of their files it ports

## License

MIT, see [LICENSE](LICENSE). The SDK is a port of the Countly Android SDK, whose copyright the license keeps.
