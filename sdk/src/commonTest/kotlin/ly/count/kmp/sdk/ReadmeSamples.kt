// The Kotlin samples of README.md and the guides in docs/ that run in common code, each as the documentation shows it,
// so the test compilations check them against the SDK's API on every platform. Nothing calls them;
// DocumentationSnippetsTest checks that every Kotlin block of the documentation is in a ReadmeSamples file.
@file:Suppress("unused")

package ly.count.kmp.sdk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Shown in README.md and docs/getting-started-ios.md. */
private fun startCountly() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    Countly.sharedInstance().init(config)
}

/** Shown in README.md. */
private fun consentSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setRequiresConsent(true)
        .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.events))
    Countly.sharedInstance().init(config)

    // later, as the user changes their choices
    Countly.sharedInstance().consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.crashes))
    Countly.sharedInstance().consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
}

/** Shown in README.md. */
private fun eventsAndTimedEventsSample() {
    val events = Countly.sharedInstance().events()
    events.recordEvent("purchase", mapOf("item" to "premium", "tier" to 2), 1, 9.99)

    events.startEvent("level")
    // ... the player plays the level
    events.endEvent("level", mapOf("result" to "won"), 1, 0.0)
}

/** Shown in README.md. */
private fun viewsSample() {
    val views = Countly.sharedInstance().views()
    val viewId = views.startView("Settings", mapOf("opened_from" to "menu"))
    // ... the user leaves the screen
    views.stopViewWithID(viewId)
}

/** Shown in README.md. */
private fun manualSessionsSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .enableManualSessionControl()
    Countly.sharedInstance().init(config)

    val sessions = Countly.sharedInstance().sessions()
    sessions.beginSession()
    sessions.updateSession()
    sessions.endSession()
}

/** Shown in README.md. */
private fun crashesSample() {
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
}

/** Shown in README.md. */
private fun userProfileSample() {
    val profile = Countly.sharedInstance().userProfile()
    profile.setProperties(mapOf("name" to "Jane Doe", "email" to "jane@example.com", "plan" to "pro"))
    profile.incrementBy("logins", 1)
    profile.save()
}

/** Shown in README.md. */
private fun remoteConfigWithCallbackSample() {
    val remoteConfig = Countly.sharedInstance().remoteConfig()
    remoteConfig.downloadAllKeys { result, error, _, _ ->
        if (result == RequestResult.Success) {
            println("button color: ${remoteConfig.getValue("button_color").value}")
        } else {
            println("remote config download failed: $error")
        }
    }
}

/** Shown in README.md. */
private fun performanceMonitoringSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    config.apm.enableAppStartTimeTracking()
    Countly.sharedInstance().init(config)

    val apm = Countly.sharedInstance().apm()
    apm.startTrace("image_processing")
    // ... the work being measured
    apm.endTrace("image_processing", mapOf("images" to 12))
}

/** Shown in README.md. */
private fun deviceIdChangesSample() {
    val deviceId = Countly.sharedInstance().deviceId()
    // after the user logs in: the data recorded so far becomes theirs
    deviceId.changeWithMerge("user-42")
    // after the user logs out: what follows belongs to a new user
    deviceId.changeWithoutMerge("guest-7c1e")
}

/** Shown in README.md and docs/kotlin-additions.md. */
private suspend fun refreshRemoteConfig() {
    val remoteConfig = Countly.sharedInstance().remoteConfig()
    val result = remoteConfig.downloadAllKeys()
    if (result.requestResult == RequestResult.Success) {
        println("button color: ${remoteConfig.getValue("button_color").value}")
    }
}

/** Shown in README.md and docs/kotlin-additions.md. */
private fun CoroutineScope.observeCountly() {
    val countly = Countly.sharedInstance()
    launch { countly.remoteConfig().cachedValues.collect { values -> println("remote config keys: ${values.keys}") } }
    launch { countly.deviceId().state.collect { state -> println("device ID ${state.id} (${state.type})") } }
    launch { countly.consent().state.collect { consents -> println("consents: $consents") } }
    launch { countly.sessions().isRunning.collect { running -> println("session running: $running") } }
    launch { countly.logMessages.collect { message -> println("${message.level}: ${message.message}") } }
}

/** Shown in docs/kotlin-additions.md. */
private suspend fun loadFirstSurvey() {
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

/** Shown in docs/kotlin-additions.md. */
private fun CoroutineScope.reportDownloads() {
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

/** Shown in docs/kotlin-additions.md. */
private fun fluentConfigInApplySample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server").apply {
        setLoggingEnabled(true)
        setRequiresConsent(true)
        giveAllConsents()
        crashes.enableCrashReporting()
    }
    Countly.sharedInstance().init(config)
    Countly.sharedInstance().events().recordEvent("signup", mapOf("plan" to "pro", "trial_days" to 14))
}

/** Shown in docs/privacy.md. */
private fun proxySample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setProxy("socks5://127.0.0.1:9050")
    Countly.sharedInstance().init(config)
}

/** Shown in docs/privacy.md. */
private fun proxyWhileRunningSample() {
    val requestQueue = Countly.sharedInstance().requestQueue()
    requestQueue.setProxy("http://proxy.example:8080")
    val proxy = requestQueue.getProxy() // the text as it was set
    requestQueue.setProxy(null) // no proxy
}

/** Shown in docs/privacy.md. */
private fun onionUrlSample(torSocksPort: Int) {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setServerURLOnion("http://youronionaddress.onion")
        .setProxy("tor is starting") // names no proxy, so nothing is sent yet
    Countly.sharedInstance().init(config)

    // once Tor listens for SOCKS connections
    Countly.sharedInstance().requestQueue().setProxy("socks5://127.0.0.1:$torSocksPort", useOnionUrl = true)
}

/** Shown in docs/privacy.md. */
private fun onionUrlChoiceSample(torSocksPort: Int, userProxy: String?) {
    val requestQueue = Countly.sharedInstance().requestQueue()
    // Tor: to the onion URL
    requestQueue.setProxy("socks5://127.0.0.1:$torSocksPort", useOnionUrl = true)
    // a proxy the user named: to the server URL
    requestQueue.setProxy(userProxy, useOnionUrl = false)
}

/** Shown in docs/privacy.md. */
private fun timestampOffsetSample(offsetMs: Long, nextDeviceId: String, nextOffsetMs: Long) {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setTimestampOffset(offsetMs)
    Countly.sharedInstance().init(config)

    // a device ID that starts as another user, with an offset of its own
    Countly.sharedInstance().deviceId().changeWithoutMerge(nextDeviceId, nextOffsetMs)
}

/** Shown in docs/privacy.md. */
private fun withoutCarrierSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setMetricProvider(object : MetricProvider {
            override fun getCarrier() = ""
        })
}

/** Stands for the app's own code that the crash sample calls. */
private fun loadProfile() {
}
