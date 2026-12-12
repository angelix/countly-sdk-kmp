# Kotlin additions

The SDK keeps the Android SDK's API, callbacks included, so code written against the Android SDK reads the same here.
For Kotlin callers it adds `suspend` functions and flows next to that API. They replace nothing. Java does not see the
`suspend` functions, so a call such as `downloadAllKeys(null)` in Java code names the callback form, as it does with
the Android SDK.

## Suspend functions

Each call that reports its result to a callback has a `suspend` counterpart of the same name, without the callback,
that returns what the callback would hear. It suspends until the result is in; the SDK does the work on its own
background threads, so the counterparts can be called from any dispatcher, the main one included. Cancelling the
coroutine ends the wait, not the request: a download still finishes and still updates the stored values.

| Module | Suspend function | Returns |
|---|---|---|
| `remoteConfig()` | `downloadAllKeys()` | `RCDownloadResult` |
| `remoteConfig()` | `downloadSpecificKeys(keys)` | `RCDownloadResult` |
| `remoteConfig()` | `downloadOmittingKeys(keys)` | `RCDownloadResult` |
| `remoteConfig()` | `testingDownloadVariantInformation()` | `RCVariantResult` |
| `remoteConfig()` | `testingDownloadExperimentInformation()` | `RCVariantResult` |
| `remoteConfig()` | `testingEnrollIntoVariant(key, variant)` | `RCVariantResult` |
| `feedback()` | `getAvailableFeedbackWidgets()` | `FeedbackWidgetsResult` |
| `feedback()` | `getFeedbackWidgetData(widget)` | `FeedbackWidgetDataResult` |
| `requestQueue()` | `esWriteCachesToPersistenceAndWait()` | `Boolean` |

`esWriteCachesToPersistenceAndWait()` has a name of its own, because the Android SDK already has an
`esWriteCachesToPersistence()` without a callback, which returns at once.

```kotlin
suspend fun refreshRemoteConfig() {
    val remoteConfig = Countly.sharedInstance().remoteConfig()
    val result = remoteConfig.downloadAllKeys()
    if (result.requestResult == RequestResult.Success) {
        println("button color: ${remoteConfig.getValue("button_color").value}")
    }
}
```

A download is heard by the global download callbacks first, then by the `downloads` flow below, then by the callback
of the call that started it. A suspend download does not wait for them: it returns once the answer was applied. On
Android and iOS, where the global callbacks run on the main thread, it can return before they and the flow heard of
the download.

```kotlin
suspend fun loadFirstSurvey() {
    val feedback = Countly.sharedInstance().feedback()
    val available = feedback.getAvailableFeedbackWidgets()
    val survey = available.widgets?.firstOrNull { it.type == ModuleFeedback.FeedbackWidgetType.survey }
    if (survey == null) {
        println("no survey: ${available.error}")
        return
    }
    val surveyData = feedback.getFeedbackWidgetData(survey)
    println("survey ${survey.name}: ${surveyData.data}")
}
```

## Flows

The SDK's state is observable through flows. A `StateFlow` always holds the current value and hands it to each new
collector; a `SharedFlow` carries events as they happen and replays none to a late collector.

| Flow | Type | Carries |
|---|---|---|
| `Countly.initialized` | `StateFlow<Boolean>` | Whether the instance is initialised: true from the end of `init` until `halt` or `stop` |
| `Countly.logMessages` | `SharedFlow<LogMessage>` | Every line the instance logs while the flow is collected, whether console logging is on or not. A collector that falls behind gets the newest 64 lines it has not taken |
| `remoteConfig().cachedValues` | `StateFlow<Map<String, RCData>>` | The stored remote config values, published again whenever a download, a device ID change or `clearAll` changes them |
| `remoteConfig().downloads` | `SharedFlow<RCDownloadResult>` | The result of every finished download |
| `deviceId().state` | `StateFlow<DeviceIdState>` | The device ID and its type |
| `consent().state` | `StateFlow<Map<String, Boolean>>` | Whether each feature has consent, by feature name |
| `sessions().isRunning` | `StateFlow<Boolean>` | Whether a session is running |

Collect a module's flows after init: before it, the module accessors throw, where the Android SDK's return null.
`Countly.initialized` and `Countly.logMessages` can be collected at any time.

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

```kotlin
fun CoroutineScope.reportDownloads() {
    val countly = Countly.sharedInstance()
    launch {
        countly.initialized.collect { initialized -> println("SDK initialised: $initialized") }
    }
    launch {
        countly.remoteConfig().downloads.collect { result ->
            println("remote config download: ${result.requestResult}, ${result.downloadedValues.size} values")
        }
    }
}
```

## Plain Kotlin

Kotlin needs nothing more from the SDK to read well. The fluent config works inside `apply`, and maps written with
`mapOf` are the segmentation the SDK takes:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server").apply {
    setLoggingEnabled(true)
    setRequiresConsent(true)
    giveAllConsents()
    crashes.enableCrashReporting()
}
Countly.sharedInstance().init(config)
Countly.sharedInstance().events().recordEvent("signup", mapOf("plan" to "pro", "trial_days" to 14))
```
