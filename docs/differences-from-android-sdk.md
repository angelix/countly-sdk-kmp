# Differences from the Android SDK

The SDK follows the official Countly Android SDK 26.8.1: the same API, the same behavior and the same requests to the
server. This page lists where it differs: what Kotlin and the other platforms change, what each platform does
differently, and what is not supported yet. [Upstream sources](../UPSTREAM.md) maps the Android SDK's files to this
SDK's.

## Types

Android and Java types that common Kotlin does not have are replaced by their Kotlin counterparts.

| Android SDK | This SDK |
|---|---|
| `Map<String, Object>` segmentation and properties | `Map<String, Any?>` |
| `String[]` | `Array<String>` |
| `Exception` parameters, as in `recordHandledException` | `Throwable` |
| `org.json.JSONObject` and `JSONArray` in feedback widget data (`getFeedbackWidgetData`, `RetrieveFeedbackWidgetData`, `reportFeedbackWidgetManually`) | kotlinx.serialization `JsonObject` and `JsonArray` |
| Remote config values holding JSON: `JSONObject`, `JSONArray`, `JSONObject.NULL` | `JsonObject`, `JsonArray`, `JsonNull` |
| Java callback interfaces, such as `RCDownloadCallback` | `fun interface`s with the same names and methods, so a lambda can stand for them |

## Behavior

- **Module accessors before init.** `events()`, `views()` and the other module accessors log the same warning as the
  Android SDK before `init`, then throw `IllegalStateException` where the Android SDK returns null.
- **`MetricProvider`** has no `Context` parameters (`getResolution`, `getDensity` and `getCarrier` take none) and no
  `getDisplayMetrics`. Every method returns null by default, which leaves that metric to the SDK, so a provider
  overrides only the metrics it replaces.
- **SDK identity.** Requests carry `sdk_name` `kmp-native-android`, `kmp-native-ios` or `kmp-native-jvm`, and this
  SDK's own version, `0.1.0`, as `sdk_version`. The server tells this SDK's data from the official SDKs' by them.
- **Storage.** The SDK keeps its data apart from the official SDKs' and does not read what they stored. An app moving
  from the official SDK starts with a new device ID, unless it sets one, and without the requests the official SDK had
  not sent.
- **Android 8.0 (API 26)** is the oldest Android version, where the Android SDK runs from API 21: the SDK reads time
  zones through kotlinx-datetime, which needs `java.time`.
- **Sockets.** Android's `TrafficStats` socket tagging is not done, as the OkHttp engine opens its sockets on threads
  of its own. An app using StrictMode's `detectUntaggedSockets()` sees the SDK's sockets reported.
- **`setCustomSSLSocketFactory`** is not available: the SDK's HTTP engine is Ktor's. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) work on every platform.
- **Internal classes.** Classes the Android SDK leaves public for its own use, such as `CountlyStore`,
  `ConnectionProcessor`, `DeviceId`, `BreadcrumbHelper`, `HealthCheckCounter`, `PerformanceCounterCollector` and the
  `Utils` classes, are internal, as are the modules' internal methods and `ModuleLog.trackLogCode`. Apps reach the SDK
  through `Countly`, `CountlyConfig` and the module accessors, as with the Android SDK. `Countly.TAG` is not available:
  the SDK logs under the tag `Countly`.

## Platforms

| | Android | iOS | JVM |
|---|---|---|---|
| Config | `CountlyConfig(application or context, appKey, serverURL)` | `CountlyConfig(appKey, serverURL)` | `CountlyConfig(appKey, serverURL)` with `setStorageDirectory` and `setApplicationVersion` |
| Lifecycle | The activities, heard by the SDK, or the app's `onStart(activity)`/`onStop()` | The system's notifications | The app's `onStart()`/`onStop()` |
| Sessions | Automatic, or manual | Automatic, or manual | From `onStart()`/`onStop()`, or manual |
| Automatic view tracking | Yes | No: `enableAutomaticViewTracking()` logs a warning | No: `enableAutomaticViewTracking()` logs a warning |
| Orientation | Yes | Yes, the interface's | Not applicable |
| Unhandled crashes | The default uncaught exception handler | Kotlin and Objective-C exceptions | The default uncaught exception handler |
| All threads in a crash report (`enableRecordAllThreadsWithCrash`) | Yes | No: the crashing thread only | Yes |
| App start time | From the process's start | From the process's start | From the JVM's start |
| Storage | A `SharedPreferences` file per instance | A `NSUserDefaults` suite per instance | A properties file per instance in the storage directory |
| HTTP engine | Ktor with OkHttp | Ktor with Darwin | Ktor with OkHttp |

The guides for [Android](getting-started-android.md), [iOS](getting-started-ios.md) and the [JVM](getting-started-jvm.md)
describe each platform.

## Not supported yet

These parts of the Android SDK are left for later releases. Their API is not in the SDK, so code using them does not
compile.

- **Feedback widget and rating presentation**: `presentFeedbackWidget`, `presentNPS`, `presentSurvey`,
  `presentRating`, `presentRatingWidgetWithID` and `FeedbackRatingCallback`. Listing the widgets, reading a widget's
  data and reporting a widget's result (`getAvailableFeedbackWidgets`, `getFeedbackWidgetData`,
  `reportFeedbackWidgetManually`, `recordRatingWidgetWithID`) are supported.
- **The star-rating dialog**: `showStarRating`, the automatic star-rating dialog and the session counting behind it
  (`getCurrentVersionsSessionCount`, `clearAutomaticStarRatingSessionCount`, `getAutomaticStarRatingSessionLimit`),
  `StarRatingCallback`, and the config's star-rating settings (`setStarRatingTextTitle`, `setStarRatingTextMessage`,
  `setStarRatingTextDismiss`, `setStarRatingSessionLimit`, `setStarRatingCallback`, `setIfStarRatingShownAutomatically`,
  `setIfStarRatingDialogIsCancellable`, `setStarRatingDisableAskingForEachAppVersion`).
- **Content and journeys**: `contents()`, the config's `content` settings, `setWebviewDisplayOption` and
  `disableWebView`. The server's content settings are read and ignored.
- **Push notifications**: `CountlyPush`, `CountlyConfigPush`, `onRegistrationId`, `setPushIntentAddMetadata` and
  `Countly.CONSENT_BROADCAST`. The `push` consent can be given and removed, but nothing uses it yet.
- **Native crashes**: NDK crashes on Android and signal crashes on iOS. Kotlin, Java and Objective-C exceptions are
  reported.
- **Automatic view tracking on iOS.**
- **A Swift API**: iOS apps call the SDK from their shared Kotlin code.
