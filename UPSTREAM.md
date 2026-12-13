# Upstream sources

This SDK is a Kotlin Multiplatform port of the official Countly SDKs. The table lists the upstream
releases it follows and what each one is used for.

| SDK     | Tag     | Commit     | Role                                                        |
|---------|---------|------------|-------------------------------------------------------------|
| Android | 26.8.1  | `70fbfaf8` | Behavior and public API: the source this SDK is ported from |
| iOS     | 26.8.1  | `be0d702`  | iOS platform behavior (metrics, lifecycle, storage, push)   |
| Java    | 26.12.0 | `90c6d598` | JVM platform behavior (metrics, storage, lifecycle)         |
| C++     | 26.8.1  | `d04e5a14` | Secondary reference                                         |

Repositories:

- Android: https://github.com/Countly/countly-sdk-android
- iOS: https://github.com/Countly/countly-sdk-ios
- Java: https://github.com/Countly/countly-sdk-java
- C++: https://github.com/Countly/countly-sdk-cpp

## File mapping

Each source file of the Android SDK, `sdk/src/main/java/ly/count/android/sdk/X.java`, is ported to a Kotlin file of
the same name, `X.kt`, in the package `ly.count.kmp.sdk`; the files of its `internal` package go to
`ly.count.kmp.sdk.internal`. A file lives in `sdk/src/commonMain` unless it is bound to a platform: then it is in
`androidMain`, `iosMain`, `jvmMain` or `jvmAndAndroidMain`, or split between them through `expect` and `actual`
declarations. A change to an upstream file is ported to the file of the same name.

### Ported

`AttributionIndirectKey`, `BaseInfoProvider`, `BreadcrumbHelper`, `CertificateTrustManager`, `ConfigApm`,
`ConfigCrashes`, `ConfigExperimental`, `ConfigSdkInternalLimits`, `ConfigurationValueValidator`, `ConnectionQueue`,
`ConsentProvider`, `CountlyInitProvider`, `CountlyLifecycleDispatcher`, `CountlyStore`, `CountlyTimer`, `CrashData`,
`CrashFilterCallback`, `DeviceId`, `DeviceIdProvider`, `DeviceIdType`, `DeviceInfo`, `DiskMetric`, `Event`,
`EventProvider`, `EventQueueProvider`, `ExperimentInformation`, `ExplicitStorageCallback`, `GlobalCrashFilterCallback`,
`HealthCheckCounter`, `HealthTracker`, `ImmediateRequestGenerator`, `ImmediateRequestI`, `ImmediateRequestMaker`,
`InternalRequestCallback`, `ModuleAPM`, `ModuleAttribution`, `ModuleBase`, `ModuleConnectionTest`, `ModuleHealthCheck`,
`ModuleLocation`, `ModuleLog`, `ModuleRemoteConfig`, `ModuleRequestQueue`, `ModuleViews`, `OpenUDIDProvider`,
`PerformanceCounterCollector`, `PreflightRequestMaker`, `RCData`, `RCDownloadCallback`, `RCVariantCallback`,
`RemoteConfigCallback`, `RequestInfoProvider`, `RequestResult`, `SafeIDGenerator`, `StorageProvider`, `UtilsDevice`,
`UtilsInternalLimits`, `UtilsListingFilters`, `UtilsNetworking`, `UtilsTime`, `ViewIdProvider`,
`internal/RemoteConfigHelper`, `internal/RemoteConfigValueStore`.

`CertificateTrustManager`'s pin matching is common code, in `CertificatePins.kt`; the trust manager itself serves the
JVM and Android, and `ServerTrustEvaluator.kt` does its work on iOS.

The `messaging` package is ported to `ly.count.kmp.sdk.messaging` in `androidMain`: `CountlyConfigPush`,
`CountlyNotificationButtonURLHandler`, `CountlyPushActivity`, `ModulePush` and `UtilsMessaging`, and `CountlyPush`,
whose picture loading and dialog are in `PushMedia.kt` and `PushDialog.kt`. In `iosMain` the same package holds the
port of the iOS SDK's `CountlyPushNotifications`, and `notification-service-ios` holds the Swift counterpart of its
`CountlyNotificationService`.

Crash reporting on iOS follows the iOS SDK's `CountlyCrashReporter`: its signal handlers are in `CrashSignals.kt`, and
what its crash reports carry for symbolication is in `CrashSymbolication.kt`. Its PLCrashReporter support is not ported.

Automatic view tracking on iOS follows the iOS SDK's `CountlyViewTrackingInternal`. What touches a view controller is
Objective-C, in `sdk/src/nativeInterop/cinterop/viewControllers.def`, so that Kotlin holds no controller: the
replacement of `viewDidAppear:` and `viewDidDisappear:`, the name of a view, the presenter of a page sheet and the
controller on top. What happens with a screen that appears is in `IosAutomaticViews.kt`, and the controllers that are
always left out in `IosScreen.kt`: the iOS SDK's list, and the controllers of the keyboard that list lacks. The views
themselves are the Android SDK's `ModuleViews`, which the controllers reach as the screens of the app's lifecycle, so
the view starts again when the app returns to the foreground, as on Android.

### Partially ported

| File | Left out |
|---|---|
| `Countly.java` | `contents()` and the content hooks; push: `CONSENT_BROADCAST` and `CountlyMessagingMode` |
| `CountlyConfig.java` | The content, web view and star-rating settings; `setCustomSSLSocketFactory` |
| `ConfigurationProvider.java` | The content and journey members |
| `ModuleConfiguration.java` | Applying the content settings, which are read and ignored |
| `RequestQueueProvider.java` | `prepareFetchContents` (content) |
| `ConnectionProcessor.java` | `TrafficStats` socket tagging |
| `MetricProvider.java` | The `Context` parameters and `getDisplayMetrics` |
| `ModuleConsent.java` | The push consent broadcast, in whose place the push code is told inside the SDK, and the content trigger on consent changes |
| `ModuleCrash.java` | The content trigger on a crash |
| `ModuleDeviceId.java` | Resuming the content zone after temporary ID mode |
| `ModuleEvents.java` | The content triggers of events |
| `ModuleFeedback.java` | Presenting widgets (`presentFeedbackWidget`, `presentNPS`, `presentSurvey`, `presentRating`, `FeedbackCallback`) and the global content segmentation of widget events |
| `ModuleRatings.java` | The star-rating dialog and its session counting, and `presentRatingWidgetWithID` |
| `ModuleSessions.java` | The content trigger on a session's begin |
| `ModuleUserProfile.java` | The content trigger on save |
| `Utils.java` | The helpers nothing in this SDK calls: stream reading, `runInBackground`, the web view helpers |
| `messaging/CountlyPush.java` | The consent broadcast receiver and the permission of the SDK's broadcasts, the Firebase token request, and the branches for Android versions before 8.0 |

### Not ported

| Files | Why |
|---|---|
| `ConfigContent`, `ContentCallback`, `ContentOverlayView`, `ContentStatus`, `ContentTriggers`, `ContentUrlHandler`, `ModuleContent`, `CountlyWebView`, `CountlyWebViewClient`, `WebViewDisplayOption`, `WebViewPageLoadedListener`, `WebViewUrlListener`, `SafeAreaCalculator`, `SafeAreaDimensions`, `TransparentActivityConfig`, `CountlyActivityHolder` | Content, journeys and web views come with the web view features |
| `StarRatingCallback`, `FeedbackRatingCallback` | They serve the star-rating dialog and widget presentation, which come with the web view features |
| `MigrationHelper` | The SDK reads no data the official SDKs stored, so nothing needs migrating; `CountlyStore` records the storage schema version as `MigrationHelper` does, for a later version's migrations |

The Android SDK's tests are ported into `sdk/src/commonTest` under the same names, as far as they test what this SDK
ports. The requests its request scenarios record, `sdk/api/requests/*.json`, are kept in `RequestRecords.kt`, and
`scRQ_RequestScenarioTests` checks that this SDK queues the same requests.
