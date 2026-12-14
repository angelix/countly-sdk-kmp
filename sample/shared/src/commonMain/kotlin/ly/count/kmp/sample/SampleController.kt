// The link between the sample's screens and the SDK: it starts and stops the shared instance from the
// setup form, turns each button into an SDK call, and exposes the SDK's state and log for the screens.
package ly.count.kmp.sample

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.DeviceIdState
import ly.count.kmp.sdk.LogMessage
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.RCData
import kotlin.time.Clock

/**
 * Drives the shared SDK instance for the sample. [platformSetup] adds what the platform needs to the
 * configuration before init, such as the Android application or the desktop storage directory.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SampleController(
    private val scope: CoroutineScope,
    private val platformSetup: (CountlyConfig) -> Unit,
) {
    private val countly = Countly.sharedInstance()

    /** The SDK's log lines and the sample's own, for the activity panel. */
    val log = LogBuffer(LOG_CAPACITY)

    /** Whether the SDK is initialised. */
    val running: StateFlow<Boolean> = countly.initialized

    /** Whether a session is running; false while the SDK is not. */
    val sessionRunning: StateFlow<Boolean> = whileRunning(false) { sessions().isRunning }

    /** The device ID and its type; null while the SDK is not running. */
    val deviceIdState: StateFlow<DeviceIdState?> = whileRunning(null) { deviceId().state }

    /** Each feature's consent; empty while the SDK is not running. */
    val consents: StateFlow<Map<String, Boolean>> = whileRunning(emptyMap()) { consent().state }

    /** The remote config values kept on the device; empty while the SDK is not running. */
    val remoteConfigValues: StateFlow<Map<String, RCData>> = whileRunning(emptyMap()) { remoteConfig().cachedValues }

    init {
        //one collection for the controller's life: a halt keeps the shared instance and its log
        //unconfined, so it collects from construction on and appends each line on the thread that logs it: the SDK
        //keeps no lines from before a collector and drops lines a collector waiting for a busy thread falls behind on
        scope.launch(Dispatchers.Unconfined) { countly.logMessages.collect(log::append) }
    }

    /** Initialises the SDK with [settings], unless it is running already or the settings can not start it. */
    fun start(settings: SampleSettings) {
        if (countly.isInitialized()) {
            note("The SDK is already running; stop or halt it first.")
            return
        }
        val problems = validate(settings)
        if (problems.isNotEmpty()) {
            problems.forEach(::note)
            return
        }
        val config = CountlyConfig(settings.appKey.trim(), settings.serverUrl.trim())
            .setLoggingEnabled(settings.loggingEnabled)
            .setRequiresConsent(settings.requireConsent)
            //each event is sent as it is recorded, so the dashboard shows it right away
            .setEventQueueSizeToSend(1)
            .setProxy(settings.proxy.ifBlank { null })
        if (settings.deviceId.isNotBlank()) {
            config.setDeviceId(settings.deviceId.trim())
        }
        config.crashes.enableCrashReporting()
        config.apm.enableAppStartTimeTracking()
        platformSetup(config)
        //init turns console logging on when the config asks, but never off, and a halt leaves it as it was
        countly.setLoggingEnabled(settings.loggingEnabled)
        try {
            countly.init(config)
            note("Started the SDK for ${settings.serverUrl.trim()}.")
        } catch (e: Exception) {
            note("Starting the SDK failed: $e")
        }
    }

    /**
     * Applies [options] from the app's launch: the server, app key and proxy they carry replace the saved ones, with
     * autorun the SDK starts and runs every action, with a native crash the SDK starts, unless it runs already,
     * and the app ends with that crash, and with a view tour the SDK starts, unless it runs already, for the screens
     * the iOS app then shows.
     */
    fun launch(options: LaunchOptions, store: SettingsStore) {
        val saved = store.load()
        val settings = saved.copy(
            serverUrl = options.serverUrl ?: saved.serverUrl,
            appKey = options.appKey ?: saved.appKey,
            proxy = options.proxy ?: saved.proxy,
        )
        store.save(settings)
        if (options.autorun) {
            start(settings)
            runEveryAction()
        }
        if (options.viewTour && !countly.isInitialized()) {
            start(settings)
        }
        if (options.nativeCrash) {
            if (!countly.isInitialized()) {
                start(settings)
            }
            crashNatively()
        }
    }

    /** Runs one action of each feature with the example values, so the dashboard has data for each. */
    fun runEveryAction() {
        if (!countly.isInitialized()) {
            note("Start the SDK first.")
            return
        }
        //Android and iOS sessions follow the app, so only a manual setup needs one begun
        if (!sessionRunning.value) {
            beginSession()
        }
        recordEvent(Examples.EVENT_KEY, Examples.EVENT_SEGMENTATION, Examples.EVENT_COUNT, Examples.EVENT_SUM)
        startTimedEvent(Examples.TIMED_EVENT_KEY)
        endTimedEvent(Examples.TIMED_EVENT_KEY, Examples.TIMED_EVENT_SEGMENTATION)
        startView(Examples.VIEW_NAME, Examples.VIEW_SEGMENTATION)
        stopView(Examples.VIEW_NAME)
        addBreadcrumb(Examples.BREADCRUMB)
        recordHandledException()
        saveUserProfile(Examples.PROFILE_NAME, Examples.PROFILE_EMAIL, Examples.PROFILE_CUSTOM)
        incrementProfileCounter(Examples.PROFILE_COUNTER)
        setLocation(Examples.COUNTRY_CODE, Examples.CITY, Examples.GPS, "")
        startTrace(Examples.TRACE)
        endTrace(Examples.TRACE, Examples.TRACE_METRICS)
        recordNetworkTrace(Examples.NETWORK_REQUEST, Examples.RESPONSE_CODE)
        downloadRemoteConfig()
        sendStoredRequests()
    }

    /** Stops the SDK and keeps what it stored, so the next start sends what is still queued. */
    fun stop() = act("Stopped the SDK; what it stored is kept.") { countly.stop() }

    /** Stops the SDK and erases what it stored, its device ID included. */
    fun halt() = act("Halted the SDK and erased what it stored.") { countly.halt() }

    fun beginSession() = act("Began a session.") { sessions().beginSession() }

    fun updateSession() = act("Updated the session.") { sessions().updateSession() }

    fun endSession() = act("Ended the session.") { sessions().endSession() }

    fun recordEvent(key: String, segmentation: String, count: Int = 1, sum: Double = 0.0) =
        act("Recorded the event $key.") { events().recordEvent(key, parseSegmentation(segmentation), count, sum) }

    fun startTimedEvent(key: String) = act("Started the timed event $key.") { events().startEvent(key) }

    fun endTimedEvent(key: String, segmentation: String) =
        act("Ended the timed event $key.") { events().endEvent(key, parseSegmentation(segmentation), 1, 0.0) }

    fun startView(name: String, segmentation: String) =
        act("Started the view $name.") { views().startView(name, parseSegmentation(segmentation)) }

    fun stopView(name: String) = act("Stopped the view $name.") { views().stopViewWithName(name) }

    fun addBreadcrumb(text: String) = act("Left the breadcrumb \"$text\".") { crashes().addCrashBreadcrumb(text) }

    fun recordHandledException() = act("Recorded a handled exception.") {
        crashes().recordHandledException(IllegalStateException("A handled exception from the sample"))
    }

    /** Throws an exception nothing catches, so the SDK reports a crash and the app ends. */
    fun crash(): Nothing = throw IllegalStateException("An unhandled crash from the sample")

    /**
     * Ends the app with a crash in native code, where the sample has such code: a signal on iOS, which the SDK
     * reports as it arrives, and a crash in Countly's native library on Android, whose dump the SDK reports at its
     * next start.
     */
    fun crashNatively() {
        val crash = nativeCrash
        if (crash == null) {
            note("This platform has no native crash to end the sample with.")
            return
        }
        crash()
    }

    fun saveUserProfile(name: String, email: String, custom: String) = act("Saved the user profile.") {
        val properties = buildMap {
            if (name.isNotBlank()) put("name", name.trim())
            if (email.isNotBlank()) put("email", email.trim())
            putAll(parseSegmentation(custom))
        }
        userProfile().setProperties(properties)
        userProfile().save()
    }

    fun incrementProfileCounter(key: String) = act("Incremented the user property $key.") {
        userProfile().incrementBy(key, 1)
        userProfile().save()
    }

    fun giveAllConsent() = act("Gave every consent.") { consent().giveConsentAll() }

    fun removeAllConsent() = act("Removed every consent.") { consent().removeConsentAll() }

    fun setConsent(feature: String, given: Boolean) =
        act(if (given) "Gave consent for $feature." else "Removed consent for $feature.") {
            consent().setConsent(arrayOf(feature), given)
        }

    /** Downloads every remote config value; the result reaches the log when the server answers. */
    fun downloadRemoteConfig() = act("Asked the server for the remote config values.") {
        val remoteConfig = remoteConfig()
        scope.launch {
            val result = remoteConfig.downloadAllKeys()
            note("Remote config download: ${result.requestResult}, keys ${result.downloadedValues.keys}" + (result.error?.let { ", $it" } ?: ""))
        }
    }

    fun changeDeviceIdWithMerge(id: String) = act("Changed the device ID to $id, merging.") { deviceId().changeWithMerge(id) }

    fun changeDeviceIdWithoutMerge(id: String) =
        act("Changed the device ID to $id, without merging.") { deviceId().changeWithoutMerge(id) }

    fun enterTemporaryIdMode() = act("Entered temporary device ID mode.") { deviceId().enableTemporaryIdMode() }

    fun startTrace(name: String) = act("Started the trace $name.") { apm().startTrace(name) }

    /** Ends the trace [name]; the whole-number values of [segmentation] become its metrics. */
    fun endTrace(name: String, segmentation: String) = act("Ended the trace $name.") {
        val metrics = parseSegmentation(segmentation).mapNotNull { (key, value) -> (value as? Int)?.let { key to it } }.toMap()
        apm().endTrace(name, metrics)
    }

    /** Records a network request to [name] that took a quarter of a second and answered [responseCode]. */
    fun recordNetworkTrace(name: String, responseCode: Int) = act("Recorded a network trace for $name.") {
        val end = Clock.System.now().toEpochMilliseconds()
        apm().recordNetworkTrace(name, responseCode, 512, 2048, end - 250, end)
    }

    fun setLocation(countryCode: String, city: String, gpsCoordinates: String, ipAddress: String) =
        act("Set the location.") {
            location().setLocation(countryCode.ifBlank { null }, city.ifBlank { null }, gpsCoordinates.ifBlank { null }, ipAddress.ifBlank { null })
        }

    fun disableLocation() = act("Disabled location.") { location().disableLocation() }

    fun sendStoredRequests() = act("Asked the SDK to send its stored requests.") { requestQueue().attemptToSendStoredRequests() }

    fun eraseStoredRequests() = act("Erased the stored requests and events.") { requestQueue().flushQueues() }

    /** Makes [proxy] the running SDK's proxy, a blank text for none, and notes the proxy the SDK then reports. */
    fun setProxy(proxy: String) = act({ "The SDK's proxy: ${requestQueue().getProxy() ?: "none"}" }) {
        requestQueue().setProxy(proxy.ifBlank { null })
    }

    /** Runs [action] on the SDK when it is running and notes [done]; otherwise notes that it needs starting. */
    private fun act(done: String, action: Countly.() -> Unit) = act({ done }, action)

    /**
     * Runs [action] on the SDK when it is running and notes what [done] reads from the SDK after it; otherwise notes
     * that it needs starting.
     */
    private fun act(done: Countly.() -> String, action: Countly.() -> Unit) {
        if (!countly.isInitialized()) {
            note("Start the SDK first.")
            return
        }
        try {
            countly.action()
            note(countly.done())
        } catch (e: Exception) {
            note("Failed: $e")
        }
    }

    /** A line of the sample's own in the activity panel. */
    internal fun note(text: String) = log.append(LogMessage(ModuleLog.LogLevel.Info, "[Sample] $text"))

    /**
     * Runs [action] when [waitMs] have passed. The wait belongs to the controller and not to the screen that asked,
     * which may be gone by then, as when the app is left meanwhile.
     */
    internal fun afterAWait(waitMs: Long, action: () -> Unit) {
        scope.launch {
            delay(waitMs)
            action()
        }
    }

    /** [source]'s values while the SDK is running, [stopped] while it is not. */
    private fun <T> whileRunning(stopped: T, source: Countly.() -> Flow<T>): StateFlow<T> =
        countly.initialized
            .flatMapLatest { ready -> if (ready && countly.isInitialized()) countly.source() else flowOf(stopped) }
            .stateIn(scope, SharingStarted.Eagerly, stopped)

    private companion object {
        const val LOG_CAPACITY = 500
    }
}
