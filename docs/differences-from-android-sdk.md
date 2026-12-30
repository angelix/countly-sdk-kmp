# Differences from the Android SDK

The SDK follows the official Countly Android SDK 26.8.1: the same API, the same behavior and the same requests to the
server. This page lists where it differs: what Kotlin and the other platforms change, what each platform does
differently, and what is not supported. [Upstream sources](../UPSTREAM.md) maps the Android SDK's files to this
SDK's.

## Types

Android and Java types that common Kotlin does not have are replaced by their Kotlin counterparts.

| Android SDK | This SDK |
|---|---|
| `Map<String, Object>` segmentation and properties | `Map<String, Any?>` |
| `String[]` | `Array<String>`, and beside each function that takes one a form that takes a `List<String>`, which Kotlin and Swift see and Java does not |
| `Exception` parameters, as in `recordHandledException` | `Throwable` |
| `org.json.JSONObject` and `JSONArray` in feedback widget data (`getFeedbackWidgetData`, `RetrieveFeedbackWidgetData`, `reportFeedbackWidgetManually`) | kotlinx.serialization `JsonObject` and `JsonArray` |
| Remote config values holding JSON: `JSONObject`, `JSONArray`, `JSONObject.NULL` | `JsonObject`, `JsonArray`, `JsonNull` |
| A `JSONArray` as a segmentation or user property value | A `JsonArray`, such as a remote config value, or a `List` |
| Java callback interfaces, such as `RCDownloadCallback` | `fun interface`s with the same names and methods, so a lambda can stand for them |
| Classes of constants with a constructor: `AttributionIndirectKey`, `Countly.CountlyFeatureNames` | Kotlin `object`s, with no constructor |
| `ModuleFeedback.CountlyFeedbackWidget`, built empty and filled field by field, its `tags` a `String[]` | Built with its values, `CountlyFeedbackWidget(widgetId, type, name, tags)`, which can not be changed after; its `tags` a `List<String>` |

## Behavior

- **Module accessors before init.** `events()`, `views()` and the other module accessors log the same warning as the
  Android SDK before `init`, then throw `IllegalStateException` where the Android SDK returns null.
- **JSON the app passes as text**, the campaign data of `recordDirectAttribution` and `setSDKBehaviorSettings`, is
  read as standard JSON. The Android SDK's org.json also reads single quotes, unquoted names, `=` between a name and its
  value, comments and text after the end; this SDK logs that it can not read such text and leaves it out.
- **`MetricProvider`**: none of its methods takes a `Context`, and it has no `getDisplayMetrics`. Every method returns
  null by default, which leaves that metric to the SDK, so a provider overrides only the metrics it replaces.
- **SDK identity.** Requests carry `sdk_name` `kotlin-kmp-android`, `kotlin-kmp-ios` or `kotlin-kmp-jvm`, and this
  SDK's own version as `sdk_version`. The server tells this SDK's data from the official SDKs' by them.
- **Storage.** The SDK keeps its data apart from the official SDKs' and does not read what they stored, unless the
  config says so: with `enableMigrationFromOfficialSdk()` the SDK takes over the official SDK's device ID, the
  requests it had not sent and, on Android, its events. See
  [moving from an official Countly SDK](moving-from-the-official-sdk.md). Without the option an app moving from the
  official SDK starts with a new device ID, unless it sets one, and without the requests the official SDK had not
  sent.
- **Android 7.0 (API 24)** is the oldest Android version, where the Android SDK runs from API 21. As the Android SDK,
  it asks no core library desugaring of an app.
- **The compile SDK** of an app is Android 17 (API 37) or later, which OkHttp 5.5 asks for; the SDK's own code asks for
  API 33. The Android SDK asks for API 24.
- **Sockets.** Android's `TrafficStats` socket tagging is not done, as the OkHttp engine opens its sockets on threads
  of its own. An app using StrictMode's `detectUntaggedSockets()` sees the SDK's sockets reported.
- **The app's callbacks.** The remote config and feedback callbacks run on the main thread on Android and iOS; the
  table under [Platforms](#platforms) says where they run on the JVM. A call made off the main thread hears a refusal
  on the main thread too, after the call returns, where the Android SDK calls back on the calling thread at once. A
  callback that throws is logged as an error, and the other callbacks still hear how the download or request ended.
- **`setCustomSSLSocketFactory`** is not available: the SDK's HTTP engine is Ktor's. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) work on every platform.
- **A proxy, an onion server URL and a timestamp offset** are this SDK's own, and the Android SDK has none of them:
  `setProxy`, `setServerURLOnion` and `setTimestampOffset` on the config, `setProxy` and `getProxy` on the request
  queue, and `changeWithoutMerge(deviceId, timestampOffsetMs)`. [Privacy options](privacy.md) describes them.
- **Device metrics with a remote config download** are sent under the consent for `sessions` or the one for
  `metrics`. The Android SDK sends them under `sessions` alone.
- **The `rating` of a widget's result.** `reportFeedbackWidgetManually` takes a whole number of any type as the
  `rating` of an NPS or rating widget, `9L` and `9.0` as well as `9`, and reports it as an integer. The Android SDK
  reports the result only when the rating is an `Integer`. A number with a fraction, or one that an `Int` can not
  hold, is refused as there.
- **`CrashData`'s setters** copy the map or list they are given, where the Android SDK keeps the one given: changing
  that map or list afterwards does not change the crash. They take read-only maps and lists as well.
- **The dumps of native crashes.** They are reported oldest first, and a named instance warns that it leaves them
  only when there are some. The Android SDK reports them in the order the file system lists them, and a named
  instance warns at every init.
- **Limits on the dumps of native crashes.** A dump of more than 3 MB is removed unreported. A dump that finds more
  than about 1 MB waiting in the request queue is not reported at that start: the newest such dump stays on the disk
  for a later start, and the others are removed. Each dump that is reported is removed before its report is made.
  The Android SDK queues every dump, whatever its size and however many wait. An app that crashes natively at each
  start sends nothing, so each start adds a dump to the queue, which this SDK reads and writes whole: without the
  limits a sample app ran out of memory in `init` that way, at every start from then on. Whether the Android SDK
  ends the same way was not tried.

## Bugs of the Android SDK

Where the Android SDK 26.8.1 has a bug, the SDK does what the Android SDK documents, or what it does on its other paths:

- **Halt and a later init.** Custom request headers added while the SDK runs and forced HTTP POST end with the run that
  set them: the next `init` takes both from its own config.
- **Handles kept past a stop or a halt.** A feature handle the app took before a stop or a halt, such as `events()`,
  belongs to a module the instance no longer runs. A call through it that changes something is ignored with a warning
  and a `w101`: a remote config download or feedback widget callback hears an error, as do the suspend calls, and a
  read goes through. The Android SDK checks this only for `changeServerUrl` and `changeAppKey`, so its other handles
  record into the storage the next `init` sends from, under the consent of the run that ended.
- **The app start of a later init.** Measured from the process's start, it is recorded only by the instances
  initialised before the process's app start was recorded, at their first screen or at `setAppIsLoaded`. The Android
  SDK records one at every `init`, so an `init` after a halt sends an app start that runs from the process's start to
  that instance's first screen, or to its `setAppIsLoaded` call.
- **Where the app start is measured from.** On Android, from when the system started the app's process. The Android
  SDK measures it from when its `Countly` class is loaded, which its `Countly.applicationOnCreate()` asks the app to do
  in `Application.onCreate`, and an app that calls the SDK later loses the time before.
- **The automatic app start of a process started in the background.** A first screen more than a minute after the
  process started records no automatic app start, unless the app gave the start: the system started the process for a
  push, a broadcast or a job, and the user opened the app later. The Android SDK records the whole time between, which
  can be hours.
- **Stop and a later init.** A request on its way when the instance stops is sent once, in explicit storage mode too:
  the next `init` starts sending after it, and when no instance uses the storage at its answer, the caches are written
  once more, so the app's next launch does not find it in storage.
- **Logging in production builds.** `disableSDKLoggingInProduction` also turns off console logging that the app turned
  on with `setLoggingEnabled` before `init`.
- **Pinning with an http server URL.** With certificate or public key pins the SDK sends nothing over http, as
  `changeServerUrl` already asks: the queued requests wait and the others fail. The Android SDK sends them without
  checking the pins: every request with certificate pins, and those it waits for an answer to with public key pins.
- **Request timeouts beyond 24 days.** A `setRequestTimeoutDuration` whose milliseconds do not fit an `Int` is the
  longest timeout that does, where the Android SDK fails every request.
- **NaN and infinite numbers.** A NaN or infinite number, or a list or array holding one, is an unsupported value in
  segmentation, user properties and feedback results: it is left out with a warning, as other unsupported values are.
  The Android SDK takes it, then can not write the request it belongs in.
- **Trace names and metric keys JSON escapes.** A quote, a backslash or a control character in a trace's name or a
  custom metric key is escaped in the trace's JSON. The Android SDK writes it as it is, and the server can not read
  the trace.
- **Consent required by the behavior settings while the SDK runs.** When the server's settings turn the consent
  requirement on or off, the features without the user's consent lose or get it as a consent call changes it: a
  running session ends first, and once consent is required the consent state goes to the server. The consents the
  config gives count from then, also when the settings the SDK started with did not require consent, and so does what
  the app gave or removed, or a device ID change without merge removed, while consent was not required. The Android
  SDK changes the consent without telling its features, so a running session never ends, drops the config's consents
  when it starts without the requirement, and ignores the consent calls made without it.
- **Session tracking turned off by the behavior settings.** A session that ends while it is off ends without a
  request, so once it is back on the next session begins anew. The Android SDK keeps that session running: it ignores
  the next begin, and reports a duration that includes the time in between.
- **Automatic session tracking turned off by the behavior settings.** A session that began automatically still ends
  when the app leaves the foreground. The Android SDK leaves it running, with the same outcome once automatic session
  tracking is back on.
- **Views the app stops or pauses after the app went to the background.** The background already ended them, so the
  app's stop only forgets the view and its pause records nothing; a paused view still comes back with the foreground.
  The Android SDK records a second end, and a view the app stopped comes back with the foreground beside the one the
  app starts itself, one more on every return.
- **Segmentation added to a view that restarts.** It stays with the view through every background and foreground. The
  Android SDK carries it into the first restart only, and drops it from that view's end and from later restarts.
- **View tracking turned off by the behavior settings.** A view stopped while it is off ends without an event. The
  Android SDK keeps that view open, and a later stop, once view tracking is back on, reports a duration that includes
  the time in between.
- **Breadcrumbs of an uncaught exception.** The report copies them whole while the app adds a breadcrumb on another
  thread. The Android SDK copies the live list, which can fail and lose the report of the crash.
- **A lowered breadcrumb limit.** The next breadcrumb drops every oldest one beyond the limit. The Android SDK drops one
  per breadcrumb, so it holds more than the limit in memory, though a crash report still carries no more.
- **Events recorded within one millisecond.** Each gets a timestamp after the one before, however many there are, so
  they keep their order, and the timestamps of a burst run ahead of the clock by a millisecond an event until the
  clock passes them. The Android SDK remembers its last ten timestamps, and the twelfth in one millisecond gets the
  first one's again, so the event queue, which it sorts by timestamp, reorders them.
- **Gathered log lines that are long.** A batch is complete at the batch size or at 64 KiB of messages, whichever
  comes first, so long lines go out before the buffer's 128 KiB ceiling drops them. The Android SDK completes a batch
  only at the batch size, which long lines never reach in the buffer: the oldest are dropped until a flush.
- **The health check in explicit storage mode.** A change of its counters is written by the next
  `esWriteCachesToPersistence()`. The Android SDK writes it only along with a change of the request or event queue, so
  after a failed request the counters are lost when the process ends.
- **Foreground and background time after an init in the foreground.** Performance monitoring starts from every
  activity started at init, so the app goes to the background with the stop of the last of them. The Android SDK
  starts from one, so with several started it sends the time in the foreground at the first stop, while the app is
  still in front, and nothing for the rest of the run.
- **Behavior settings answers.** An answer applies as one step against the app's calls, so a device ID the app
  changes meanwhile does not take the log gathering the answer carries for the device before, and the features hear
  the change as they hear the app's calls. The Android SDK applies the answer on its network thread while the app's
  calls go on.
- **Listing filters changed by the behavior settings.** Each new filter replaces the one before whole, so a thread
  filtering while the settings arrive uses the list and type of one of them. The Android SDK writes the list and the
  type apart, so such a thread can filter with the new list as the old type: a whitelist read as a blacklist.
- **Crash reporting turned off by the behavior settings.** Uncaught exceptions are then not reported either, as
  recorded ones are not. The Android SDK still reports them while its handler is in place.
- **Remote config downloads given empty key arrays.** They replace the stored values, as a download of every value
  does. The Android SDK keeps the stored values the answer no longer has, while telling the callback the update was
  full.
- **Remote config answers after a device ID change.** An answer that arrives after the device ID changed is reported
  as an error and not stored, as one after an app key change is. The Android SDK stores it as the values of the user
  after the change.
- **Remote config at an init that leaves temporary ID mode.** With automatic triggers, the values download once. The
  Android SDK downloads them twice, and calls the download callbacks twice.
- **Rewriting the stored requests.** Overwriting or erasing the app keys of the stored requests, and putting the
  device ID in place of the temporary one, read and write the queue as one step, so a request sent and removed in
  between is not written back and sent again. The Android SDK reads and writes the queue apart. A request on its way
  while the app keys are overwritten is removed as the queue holds it after the answer, so it is not sent again to
  the app of the current key; the Android SDK leaves the rewritten copy in the queue.
- **Leaving temporary ID mode.** The requests held under the temporary ID get the device ID URL encoded, as every
  other request has it. The Android SDK writes it unencoded, so the server reads an ID with `&`, `+`, `%` or a space
  as another ID, or the request's other parameters wrong.

## Push notifications

On Android, push is the Android SDK's, in the package `ly.count.kmp.sdk.messaging`: `CountlyPush`, `CountlyConfigPush`,
`CountlyPushActivity` and `CountlyNotificationButtonURLHandler`. The [Android guide](push-notifications-android.md)
shows how an app uses it. These things differ:

- **Names.** The values of `CountlyPush.CHANNEL_ID` and of the intent extras begin with `ly.count.kmp.sdk`, so an app
  moving from the Android SDK creates its notification channel under the new ID.
- **`Countly.onRegistrationId`** is internal: an app hands its token to `CountlyPush.onTokenRefresh`.
  `Countly.CountlyMessagingMode`, which the Android SDK only declares, is not there, and neither is the field
  `CountlyPush.useAdditionalIntentRedirectionChecks`, which has no effect there. `setPushIntentAddMetadata` is kept
  and has no effect, as in the Android SDK.
- **No consent broadcast.** The push code hears of the push consent inside the SDK. `Countly.CONSENT_BROADCAST`, the
  broadcast's receiver and the permission the Android SDK adds to the app's manifest for its broadcasts are not there.
- **The Firebase token** is the app's to hand over. The Android SDK also asks Firebase for it, through
  `FirebaseInstanceId`, a class that current versions of Firebase's library do not have.
- **A call of `onTokenRefresh` without a token** is ignored. The Android SDK sends the empty token, which takes the
  user's token away on the server.
- **Huawei's token** is asked for on a background thread on every version of EMUI, whenever push consent is given and
  the SDK has no token. The Android SDK asks on the main thread, where the push kit refuses the call, except at init
  on EMUI 10.
- **The minute in which the same token is not sent again** for the same user is measured by a clock that setting the
  device's time does not move.
- **A notification's sound** is its channel's from Android 8.0 on. A sound named in the message is not applied
  there: the system ignores it. Before 8.0 the notification has the sound its message names, as with the Android SDK.
- **Pictures and large icons** are read from `http` and `https` addresses only.
- **A redirect of a picture or a large icon** that leads to the SDK's own server is checked against that server's
  pins. The Android SDK leaves redirects to the system's HTTP client, which reads such a one without the pins. As
  that client, the SDK follows five redirects at most, and none between `http` and `https`.
- **Whether Firebase's or Huawei's classes are there** is found out without initialising them. With the Android SDK
  a class that fails to initialise ends the app at `CountlyPush.init`.
- **The push activity's task** is named after the app, `<application ID>.CountlyPushActivity`. The Android SDK names
  it `.CountlyPushActivity` in every app.
- **A tapped button is recorded with its own index**, also when the server's message holds a button before it that
  could not be read. The Android SDK records the button's place among the ones it could read, which names another
  button on the server. A tap whose index names no button records nothing.
- **Buttons after an entry that is not a button** are still read. The Android SDK reads no button after such an
  entry.
- **A button of the dialog is recorded** whether or not the app's URL handler takes its link, as a button of a
  notification is. The Android SDK does not record it when the handler takes the link.
- **A tap that fails** does not end the app: an intent whose extras can not be read, a URL handler that throws and a
  link no app opens are logged. A message without an ID records no action.
- **The intent a tap starts** loses all four flags that grant access to a URI, on every Android version; the Android
  SDK removes the two for reading and writing, and before Android 8.0 does not start an intent that has them.
- **The dialog's OK button** hands the message and the index 0 on with the link only to an activity of the app
  itself, as every other tap does. The Android SDK puts the index on the intent for whichever app opens the link.
- **An app without a launch activity** that passes no intent gets notifications whose tap does nothing: no action is
  recorded and no link is opened. The Android SDK throws while it builds such a notification.
- **The limits on what a tap may start** (`enableRecommendedSecuritySettings` and the allow-lists) apply from the
  moment `CountlyPush.init` was given them, also when it found no push provider.
- **Stored push data** is not counted when the SDK checks at init whether it ran before. The Android SDK counts it,
  to find installs from before its storage versions; this SDK has no such installs.
- **Android versions before 7.0** are not supported, so their branches of the push code are not there.

On iOS, push follows the Countly iOS SDK's rules; the [iOS guide](push-notifications-ios.md) shows how an app uses
it. Where it differs from that SDK:

- **The app's delegates forward the calls.** The iOS SDK makes itself the notification centre's delegate and replaces
  methods of the app delegate; here an app's own notification handling stays in place.
- **Giving the push consent** registers the app for remote notifications and sends a token the app handed over
  before. Removing it unregisters the app only when the SDK registered it; the iOS SDK unregisters whenever the
  consent is taken away, also an app it did not register.
- **`askForNotificationPermission`** always calls its completion: with `false` when nothing was asked, without push
  consent. The iOS SDK does not call it then.
- **An action that is not the notification's own or one of its Countly buttons**, such as a dismissal or an action of
  the app's own category, is left to the app and not recorded. The iOS SDK records it as a tap on the notification.
  An action whose number names no button of the notification is left to the app in the same way.
- **The link of a tapped notification** can go to the app's `CountlyNotificationButtonURLHandler`, as on Android.
- **The schemes of the links the SDK opens** can be limited with `CountlyConfigPush.setAllowedLinkSchemes`. The iOS
  SDK has no such setting and opens every link.
- **In the notification service extension** the app's own notification categories stay registered, where the iOS SDK
  replaces them with its one; an attachment is downloaded from `http` and `https` addresses only and attached only
  when the server answered without an error; and a download is given up after twenty seconds, so that a slow one
  does not cost the notification its buttons.
- **`recordPushNotificationToken` and `clearPushNotificationToken`** are not there: the app forwards the token and a
  failed registration.

Of the limits Android's push configuration puts on what a tap may open, iOS has the one on a link's scheme:
`setAllowedLinkSchemes` is what `setAllowedIntentSchemes` is on Android, except that without it iOS opens every link
the system can open, where Android refuses a few schemes. `enableRecommendedSecuritySettings` and the allow-lists of
classes and packages have no counterpart on iOS, where a tap opens a link and never an intent.

## The Android SDK's own API

The Android SDK leaves public, for its own code, much that apps have no use for. Here all of it is internal: apps reach
the SDK through `Countly`, `CountlyConfig`, the `Config` classes and the interfaces the module accessors return, as with
the Android SDK.

- **Every protected member** of the Android SDK's classes, such as the fields behind `CountlyConfig`'s and the `Config`
  classes' setters, `Countly`'s session state and `CrashData`'s change tracking.
- **These classes**: `BreadcrumbHelper`, `CertificateTrustManager`, `ConfigurationProvider.FilterList`,
  `ConnectionProcessor`, `CountlyInitProvider`, `CountlyStore`, `DeviceId`, `HealthCheckCounter`,
  `ImmediateRequestMaker.InternalImmediateRequestCallback`, `ModuleConsent.ConsentChangeSource`,
  `PerformanceCounterCollector`, `Utils`, `UtilsInternalLimits`, `UtilsNetworking`, `UtilsTime` and `UtilsTime.Instant`.
- **The constructors of the module interfaces** that the accessors return: `ModuleAPM.Apm`,
  `ModuleAttribution.Attribution`, `ModuleConsent.Consent`, `ModuleCrash.Crashes`, `ModuleDeviceId.DeviceId`,
  `ModuleEvents.Events`, `ModuleFeedback.Feedback`, `ModuleLocation.Location`, `ModuleRatings.Ratings`,
  `ModuleRemoteConfig.RemoteConfig`, `ModuleRequestQueue.RequestQueue`, `ModuleSessions.Sessions`,
  `ModuleUserProfile.UserProfile` and `ModuleViews.Views`.
- **These members**:

| Class | Members |
|---|---|
| `Countly` | `onConfigurationChangedInternal`; `TAG`, as the SDK logs under the tag `Countly`; `L` can be read but not replaced |
| `CountlyConfig` | `pcc` |
| `ModuleAttribution` | `halt` |
| `ModuleConsent` | `anyConsentGiven`, `checkAllConsentInternal`, `getConsent`, `getConsentSilently`, `removeConsentAllInternal`, `removeConsentInternal` |
| `ModuleCrash` | `sendCrashReportToQueue` |
| `ModuleDeviceId` | `PREFS_NAME`, `PREF_KEY`, `getDeviceId`, `getDeviceIdInstance`, `getUUID`, `initFinished`, `isTemporaryIdEnabled` |
| `ModuleEvents` | `recordEventInternal` |
| `ModuleLog` | `trackLogCode` |
| `ModuleRemoteConfig` | `halt`, `initFinished` |
| `ModuleRequestQueue` | `addDirectRequestInternal`, `attemptToSendStoredRequestsInternal`, `flushQueuesInternal`, `getAppKey`, `getServerURL`, `requestQueueEraseAppKeysRequestsInternal`, `requestQueueOverwriteAppKeysInternal` |
| `ModuleSessions` | `sessionIsRunning` |
| `ModuleViews` | `addSegmentationToViewWithIDInternal`, `addSegmentationToViewWithNameInternal`, `getCurrentViewId`, `getPreviousViewId`, `resetFirstView`, `updateGlobalViewSegmentationInternal` |

## Platforms

| | Android | iOS | JVM |
|---|---|---|---|
| Config | `CountlyConfig(application or context, appKey, serverURL)` | `CountlyConfig(appKey, serverURL)` | `CountlyConfig(appKey, serverURL)` with `setStorageDirectory` and `setApplicationVersion` |
| Lifecycle | The activities, heard by the SDK, or the app's `onStart(activity)`/`onStop()` | The system's notifications | The app's `onStart()`/`onStop()` |
| Sessions | Automatic, or manual | Automatic, or manual | Manual, or from `onStart()`/`onStop()` with `disableManualSessionControl()` |
| Automatic view tracking | Yes: a view for each activity, named by its class | Yes: a view for each view controller that appears, named by the Countly iOS SDK's rules; exclusions are names, with `setAutomaticViewTrackingExclusions(List<String>)`, and `enableAutomaticViewShortNames()` changes nothing | No: `enableAutomaticViewTracking()` logs a warning |
| Device and manufacturer | `Build.MODEL` and `Build.MANUFACTURER` | The model `hw.machine` gives, and no manufacturer | The machine's model and manufacturer, as the operating system tells them; the Countly Java SDK sends neither |
| Orientation | Yes | Yes, the interface's | Not applicable |
| Remote config and feedback callbacks | On the main thread | On the main thread | Where the SDK calls them: on its background thread, or on the calling thread for a refusal |
| Unhandled crashes | The default uncaught exception handler | Kotlin and Objective-C exceptions, and the signals that end the app | The default uncaught exception handler |
| All threads in a crash report (`enableRecordAllThreadsWithCrash`) | Yes | No: the crashing thread only | Yes |
| Crash stack trace lines | Cut to 200 characters, or to `setMaxStackTraceLineLength` | Whole, as the iOS SDK sends them, or cut to `setMaxStackTraceLineLength` | Cut to 200 characters, or to `setMaxStackTraceLineLength` |
| Disk space in a crash report | Yes | Only with `enableDiskSpaceInCrashReports()`, as Apple accepts few reasons for sending it | Yes |
| What a crash report carries to symbolicate its stack trace | Nothing: the trace names its frames | The binary images of the trace and the app's executable, as the iOS SDK sends them | Nothing: the trace names its frames |
| Native crashes | The dumps that Countly's `sdk-native` writes, reported at the next init | The signals that end the app, recorded as they arrive, as the iOS SDK records them | Not applicable |
| App start time | From the process's start; none when the first screen comes over a minute later | From the process's start; none for a prewarmed launch, or when the first screen comes over a minute later | From the JVM's start; none when the first screen comes over a minute later |
| Storage | A `SharedPreferences` file per instance | A `NSUserDefaults` suite per instance, and files in Application Support for its request queue and a copy of its device ID | A properties file per instance in the storage directory |
| HTTP engine | Ktor with OkHttp | Ktor with Darwin | Ktor with OkHttp |
| Push notifications | FCM or HMS; the app's messaging service hands the token and the messages to the SDK | APNs; the app's delegates forward to the SDK | Not applicable |

The guides for [Android](getting-started-android.md), [iOS](getting-started-ios.md) and the [JVM](getting-started-jvm.md)
describe each platform.

## Not supported

These parts of the Android SDK show screens of their own, and this SDK leaves them out. Their API is not in the SDK, so
code using them does not compile.

- **Feedback widget and rating presentation**: `presentFeedbackWidget`, `presentNPS`, `presentSurvey`,
  `presentRating`, `presentRatingWidgetWithID`, `ModuleFeedback.FeedbackCallback` and `FeedbackRatingCallback`. Listing the widgets, reading a widget's
  data and reporting a widget's result (`getAvailableFeedbackWidgets`, `getFeedbackWidgetData`,
  `reportFeedbackWidgetManually`, `recordRatingWidgetWithID`) are supported.
- **The star-rating dialog**: `showStarRating`, the automatic star-rating dialog and the session counting behind it
  (`getCurrentVersionsSessionCount`, `clearAutomaticStarRatingSessionCount`, `getAutomaticStarRatingSessionLimit`),
  `StarRatingCallback`, and the config's star-rating settings (`setStarRatingTextTitle`, `setStarRatingTextMessage`,
  `setStarRatingTextDismiss`, `setStarRatingSessionLimit`, `setStarRatingCallback`, `setIfStarRatingShownAutomatically`,
  `setIfStarRatingDialogIsCancellable`, `setStarRatingDisableAskingForEachAppVersion`).
- **Content and journeys**: `contents()`, its `ModuleContent.Content` and `ModuleContent`, the config's `content` settings (`ConfigContent`),
  `ContentCallback`, `ContentStatus`, `ContentUrlHandler`, `setWebviewDisplayOption` with `WebViewDisplayOption`,
  `WebViewPageLoadedListener` and `disableWebView`. The server's content settings are read and ignored.
