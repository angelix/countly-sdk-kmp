// The settings a Countly instance is initialised with: the server and app key, device ID, logging,
// sessions, views, consent, networking, storage, metrics, location and user properties, set through
// chained setters. Platform-specific settings are extensions in the platform source sets.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlin.jvm.JvmSynthetic

/**
 * The settings a Countly instance is initialised with. Create one, set what the app needs through
 * the chained setters, and pass it to init.
 */
public open class CountlyConfig() {
    /**
     * Creates a config for the app with [appKey] on the Countly server at [serverURL].
     *
     * @param appKey app key for the application being tracked
     * @param serverURL URL of the Countly server to submit data to
     */
    public constructor(appKey: String, serverURL: String) : this() {
        setAppKey(appKey)
        setServerURL(serverURL)
    }

    /*
     * Internal fields and fields for testing
     */

    internal var countlyStore: CountlyStore? = null

    /**
     * Used to pass the consent provider to all modules and features
     */
    internal var consentProvider: ConsentProvider? = null

    /**
     * Used to pass the storage provider to all modules and features
     */
    internal var storageProvider: StorageProvider? = null

    /** The event queue recorded events join; the instance's store unless a test gives its own. */
    internal var eventQueueProvider: EventQueueProvider? = null

    /** Generates the ID of each recorded event; [Utils.safeRandomVal] unless a test gives its own. */
    internal var safeEventIDGenerator: SafeIDGenerator? = null

    /** Generates the ID of each started view; [Utils.safeRandomVal] unless a test gives its own. */
    internal var safeViewIDGenerator: SafeIDGenerator? = null

    /** The app's orientation in place of the one the platform reports, for tests. */
    internal var orientationOverride: Int? = null

    internal var eventProvider: EventProvider? = null
    internal var deviceIdProvider: DeviceIdProvider? = null
    internal var viewIdProvider: ViewIdProvider? = null
    internal var baseInfoProvider: BaseInfoProvider? = null
    internal var configProvider: ConfigurationProvider? = null
    internal var immediateRequestGenerator: ImmediateRequestGenerator? = null
    internal var requestQueueProvider: RequestQueueProvider? = null
    internal var healthTracker: HealthTracker? = null
    internal var metricProviderOverride: MetricProvider? = null
    internal var deviceInfo: DeviceInfo? = null
    internal var providedUserProperties: Map<String, Any?>? = null

    /**
     * THIS VARIABLE SHOULD NOT BE USED
     * IT IS ONLY FOR INTERNAL TESTING
     * BREAKING CHANGES WILL BE DONE WITHOUT WARNING
     */
    internal var pcc: PerformanceCounterCollector? = null

    /** What the SDK needs from the platform: the app's Context on Android, the storage directory on the JVM. */
    internal var platformContext: PlatformContext? = defaultPlatformContext()

    /** The screen already in front when the app initialises the SDK; init hands it to the modules and clears it. */
    internal var initialScreen: InitialScreen? = null

    /** Storage used in place of the platform's own, for tests. */
    internal var storageOverride: KeyValueStorage? = null

    /** Push storage used in place of the platform's own, for tests. */
    internal var pushStorageOverride: KeyValueStorage? = null

    /** The storage of the platform's official SDK used in place of the platform's own, for tests. */
    internal var officialSdkStorageOverride: OfficialSdkStorage? = null

    /** Where the instance notes that the app start was recorded: the process's own, or one a test gives. */
    internal var appStartRecord: AppStartRecord = AppStartRecord.process

    /** HTTP engine used in place of the platform's own, for tests. */
    internal var httpEngineOverride: HttpClientEngine? = null

    /** Dispatcher for the SDK's background work in place of its own, for tests. */
    internal var backgroundDispatcher: CoroutineDispatcher? = null

    /** The job the SDK's background work runs under, so that a test can cancel all of it at once. */
    internal var backgroundParentJob: Job? = null

    /** A module that joins the instance's modules last, so a test hears every hook the SDK calls. */
    internal var testModuleListener: ModuleBase? = null

    /** The storage namespace of the instance this config last initialised, null before its first init. */
    internal var initialisedForNamespace: String? = null

    /** What the SDK wrote onto this config at its first init, so a later init starts from the developer's values. */
    internal var derivedFieldSnapshot: DerivedFieldSnapshot? = null

    /**
     * Held while init derives the store, the queues and the providers onto this config, so that two instances
     * initialising from one config on two threads do not adopt each other's. Always taken after the instance's lock.
     */
    internal val derivedFieldsLock: SynchronizedObject = SynchronizedObject()

    // Fields used for SDK configuration during init

    /**
     * URL of the Countly server to submit data to.
     * Mandatory field.
     */
    internal var serverURL: String? = null

    /**
     * app key for the application being tracked; find in the Countly Dashboard under Management &gt; Applications.
     * Mandatory field.
     */
    internal var appKey: String? = null

    /**
     * unique ID for the device the app is running on; note that null in deviceID means that Countly will fall back to UUID.
     */
    internal var deviceID: String? = null

    internal var loggingEnabled: Boolean = false
    internal var disableSDKLoggingInProduction: Boolean = false
    internal var customNetworkRequestHeaders: Map<String, String>? = null
    internal var shouldRequireConsent: Boolean = false
    internal var enableAllConsents: Boolean = false
    internal var enabledFeatureNames: Array<String>? = null
    internal var httpPostForced: Boolean = false
    internal var temporaryDeviceIdEnabled: Boolean = false
    internal var clearStoredDeviceId: Boolean = false
    internal var tamperingProtectionSalt: String? = null
    internal var publicKeyPinningCertificates: Array<String>? = null
    internal var certificatePinningCertificates: Array<String>? = null
    internal var eventQueueSizeThreshold: Int? = null
    internal var manualSessionControlEnabled: Boolean = manualSessionsByDefault
    internal var manualSessionControlHybridModeEnabled: Boolean = false
    internal var disableUpdateSessionRequests: Boolean = false
    internal var shouldIgnoreAppCrawlers: Boolean = false
    internal var appCrawlerNames: Array<String>? = null
    internal var sessionUpdateTimerDelay: Int? = null
    internal var disableLocation: Boolean = false
    internal var locationCountyCode: String? = null
    internal var locationCity: String? = null
    internal var locationLocation: String? = null
    internal var locationIpAddress: String? = null
    internal var daCampaignType: String? = null
    internal var daCampaignData: String? = null
    internal var iaAttributionValues: Map<String, String?>? = null
    internal var metricOverride: Map<String, String?>? = null
    internal var maxRequestQueueSize: Int = 1000
    internal var providedLogCallback: ModuleLog.LogCallback? = null
    internal var explicitStorageModeEnabled: Boolean = false
    internal var migrationFromOfficialSdkEnabled: Boolean = false
    internal var healthCheckEnabled: Boolean = true

    // Requests older than this value in hours would be dropped (0 means this feature is disabled)
    internal var dropAgeHours: Int = 0

    // How far back the instance moves every time it sends, in milliseconds (0 means the times are the clock's)
    internal var timestampOffsetMs: Long = 0L

    // The proxy the instance sends through, as the app gave it (null means none)
    internal var proxy: String? = null

    // Whether requests go to the onion URL, as the app chose with the proxy
    internal var useOnionUrl: Boolean = false

    // The URL of the server as an onion service, which requests go to while the app chose it with the proxy (null means none)
    internal var serverURLOnion: String? = null
    internal var sdkBehaviorSettings: String? = null
    internal var backOffMechanismEnabled: Boolean = true
    internal var sdkBehaviorSettingsRequestsDisabled: Boolean = false
    internal var requestCompressionEnabled: Boolean = false
    internal var requestTimeoutDuration: Int = 30 // in seconds
    internal var useSerialExecutor: Boolean = false

    /** The request timeout in milliseconds, or the longest an Int holds when [requestTimeoutDuration] is longer. */
    internal fun requestTimeoutMillis(): Int = (requestTimeoutDuration.toLong() * 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    // If set to true, request queue cleaner will remove all overflow at once instead of gradually (loop limited) removing
    internal var disableGradualRequestCleaner: Boolean = false

    // Set by disableStoringDefaultPushConsent; when true and consent is not required, init does not store the push consent
    internal var disableStoringDefaultPushConsent: Boolean = false

    // Set by setPushIntentAddMetadata; nothing reads it, as in the Android SDK
    internal var pushIntentAddMetadata: Boolean = false

    internal var enableAutomaticViewTracking: Boolean = false
    internal var autoTrackingUseShortName: Boolean = false

    /** The names that exclude screens from automatic view tracking: class names, and on iOS view names as well. */
    internal var automaticViewTrackingExceptions: Array<String>? = null
    internal var globalViewSegmentation: Map<String, Any?>? = null
    internal var trackOrientationChange: Boolean = true

    // If set to true, the views the app started do not start again when the app comes back from the background
    internal var disableViewRestartForManualRecording: Boolean = false

    internal var enableRemoteConfigAutomaticDownloadTriggers: Boolean = false
    internal var enableAutoEnrollFlag: Boolean = false
    internal var enableRemoteConfigValueCaching: Boolean = false
    internal val remoteConfigGlobalCallbackList: MutableList<RCDownloadCallback> = mutableListOf()

    /**
     * URL of the Countly server to submit data to.
     * Mandatory field.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setServerURL(serverURL: String): CountlyConfig {
        this.serverURL = serverURL
        return this
    }

    /**
     * app key for the application being tracked; find in the Countly Dashboard under Management &gt; Applications.
     * Mandatory field.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setAppKey(appKey: String): CountlyConfig {
        this.appKey = appKey
        return this
    }

    /**
     * unique ID for the device the app is running on; note that null in deviceID means that Countly will fall back to UUID.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setDeviceId(deviceID: String?): CountlyConfig {
        this.deviceID = deviceID
        return this
    }

    /**
     * Set to true of you want to enable countly internal debugging logs
     * Those logs will be printed to the console
     *
     * @param enabled Set to true of you want to enable countly internal debugging logs
     * @return Returns the same config object for convenient linking
     */
    public fun setLoggingEnabled(enabled: Boolean): CountlyConfig {
        this.loggingEnabled = enabled
        return this
    }

    /**
     * Call this if you want the SDK to keep its console logging disabled
     * when the host app is built as a production build, even if
     * logging was enabled through [setLoggingEnabled] or through the
     * runtime call to enable logging on the Countly instance.
     * This only affects console output. A log listener provided
     * through [setLogListener] keeps receiving logs.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableSDKLoggingInProduction(): CountlyConfig {
        this.disableSDKLoggingInProduction = true
        return this
    }

    /**
     * Set a custom metric provider to override default device metrics.
     * Only the methods you override will replace the SDK defaults.
     * Methods that return null will fall back to the SDK's built-in values.
     *
     * @param metricProvider Your custom MetricProvider implementation
     * @return Returns the same config object for convenient linking
     */
    public fun setMetricProvider(metricProvider: MetricProvider?): CountlyConfig {
        this.metricProviderOverride = metricProvider
        return this
    }

    /**
     * Enable automatic view tracking. The SDK records a view for each screen of the app that comes into view, which
     * needs the platform to name its screens: on Android each Activity is a view, and on iOS each view controller
     * that appears. On the JVM the SDK logs a warning at init and records only the views the app starts.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableAutomaticViewTracking(): CountlyConfig {
        this.enableAutomaticViewTracking = true
        return this
    }

    /**
     * Enable short names for automatic view tracking
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableAutomaticViewShortNames(): CountlyConfig {
        this.autoTrackingUseShortName = true
        return this
    }

    /**
     * @param segmentation segmentation values that will be added for all recorded views (manual and automatic)
     * @return Returns the same config object for convenient linking
     */
    public fun setGlobalViewSegmentation(segmentation: Map<String, Any?>?): CountlyConfig {
        globalViewSegmentation = segmentation
        return this
    }

    /**
     * Allows you to add custom header key/value pairs to each request
     *
     * The config keeps a copy of these entries, so changing the map you passed in afterwards has
     * no effect on the requests the SDK sends. To change a header while the SDK is running - rotating an
     * authorization token, for example - use the request queue's `addCustomNetworkRequestHeaders`.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun addCustomNetworkRequestHeaders(customHeaderValues: Map<String, String>?): CountlyConfig {
        this.customNetworkRequestHeaders = customHeaderValues?.toMap()
        return this
    }

    /**
     * This would set a time frame in which the requests older than the given hours would be dropped while sending a request
     * Ex: Setting this to 10 would mean any requests created more than 10 hours ago would be dropped if they were in the queue
     *
     * @param dropAgeHours A positive integer. Requests older than the 'dropAgeHours' (with respect to now) would be dropped
     * @return Returns the same config object for convenient linking
     */
    public fun setRequestDropAgeHours(dropAgeHours: Int): CountlyConfig {
        this.dropAgeHours = dropAgeHours
        return this
    }

    /**
     * Moves every time the SDK sends back by [offsetMs], so that the server does not learn the device's clock: the
     * timestamp, hour and day of week of requests and events, the time inside event and view IDs, the start and end
     * of performance traces, and the times the app gives for past events, network traces and the app start. The
     * time zone and durations are not changed.
     *
     * @param offsetMs milliseconds, zero or more. A negative value is ignored
     * @return Returns the same config object for convenient linking
     */
    public fun setTimestampOffset(offsetMs: Long): CountlyConfig {
        this.timestampOffsetMs = offsetMs
        return this
    }

    /**
     * Sends every request of the SDK through a proxy: `host:port` or `http://host:port` names an HTTP proxy,
     * `socks5://host:port` a SOCKS5 proxy, which is handed the server's host name to resolve. Null or a blank text
     * means no proxy. The requests go to the server URL, whatever kind the proxy is; an app sends them to the onion
     * URL ([setServerURLOnion]) by saying so with the second parameter.
     *
     * While the text is none of these, nothing is sent: the requests stay stored and go out once a proxy that can
     * be read, or none, is set, and so do the fetch of the behavior settings, the automatic download of the remote
     * config values and the health check. An app whose proxy is not known yet can hold its requests that way.
     *
     * The proxy can be changed while the SDK runs, with `Countly.sharedInstance().requestQueue().setProxy(...)`.
     *
     * @param proxy the proxy as a text, or null for none
     * @return Returns the same config object for convenient linking
     */
    public fun setProxy(proxy: String?): CountlyConfig = setProxy(proxy, false)

    /**
     * Sends every request of the SDK through [proxy], as [setProxy] with the proxy alone does, and says which URL of
     * the server the requests go to: with [useOnionUrl] the onion URL, when one is set ([setServerURLOnion]), and
     * without it the server URL, whatever kind the proxy is. With an onion URL set the SDK logs which of the two it
     * is; with none set, it logs a warning when the onion URL is chosen.
     *
     * An app whose users run Tor or name a SOCKS5 proxy of their own tells the two apart that way: only the one of
     * Tor reaches an onion service. So does an app that reaches Tor through an HTTP proxy, or on a device whose whole
     * network is Tor's.
     *
     * The proxy and the choice can be changed while the SDK runs, with
     * `Countly.sharedInstance().requestQueue().setProxy(...)`.
     *
     * @param proxy the proxy as a text, or null for none
     * @param useOnionUrl true to send to the onion URL, false to send to the server URL
     * @return Returns the same config object for convenient linking
     */
    public fun setProxy(proxy: String?, useOnionUrl: Boolean): CountlyConfig {
        this.proxy = proxy
        this.useOnionUrl = useOnionUrl
        return this
    }

    /**
     * The URL of the Countly server as an onion service. While the app chose it with its proxy,
     * `setProxy(proxy, useOnionUrl = true)`, every request goes to this URL in place of the server URL, so that it
     * does not leave the Tor network. The SDK does not take a SOCKS proxy for the one of Tor: without that choice,
     * requests go to the server URL.
     *
     * It must be an http or https URL, or init throws; with certificate or public key pinning it must be https.
     * Null or a blank text means none: every request then goes to the server URL.
     *
     * @param serverURLOnion the onion URL of the server, or null for none
     * @return Returns the same config object for convenient linking
     */
    public fun setServerURLOnion(serverURLOnion: String?): CountlyConfig {
        this.serverURLOnion = serverURLOnion
        return this
    }

    /**
     * Set if consent should be required
     *
     * @param shouldRequireConsent if set to "true" then the SDK will require consent to be used. If consent for features is not given, they would not function
     * @return Returns the same config object for convenient linking
     */
    public fun setRequiresConsent(shouldRequireConsent: Boolean): CountlyConfig {
        this.shouldRequireConsent = shouldRequireConsent
        return this
    }

    /**
     * Sets which features are enabled in case consent is required
     *
     * @param featureNames the names of the features consent is given to at init
     * @return Returns the same config object for convenient linking
     */
    public fun setConsentEnabled(featureNames: Array<String>?): CountlyConfig {
        enabledFeatureNames = featureNames
        return this
    }

    /**
     * Sets which features have consent at init, in case consent is required, from a list of their names.
     *
     * @param featureNames the names of the features consent is given to at init
     * @return Returns the same config object for convenient linking
     */
    @JvmSynthetic
    public fun setConsentEnabled(featureNames: List<String>): CountlyConfig = setConsentEnabled(featureNames.toTypedArray())

    /**
     * Give consent to all features
     *
     * @return Returns the same config object for convenient linking
     */
    public fun giveAllConsents(): CountlyConfig {
        enableAllConsents = true
        return this
    }

    /**
     * Set the override for forcing to use HTTP POST for all connections to the server
     *
     * @param isForced the flag for the new status, set "true" if you want it to be forced
     * @return Returns the same config object for convenient linking
     */
    public fun setHttpPostForced(isForced: Boolean): CountlyConfig {
        httpPostForced = isForced
        return this
    }

    /**
     * Starts the SDK with a temporary device ID when no device ID is given: requests are kept on the
     * device until a device ID is set.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableTemporaryDeviceIdMode(): CountlyConfig {
        temporaryDeviceIdEnabled = true
        return this
    }

    /**
     * Clear the device ID that a previous SDK run stored, so that this init resolves a device ID the same way a
     * first init does: the value given to [setDeviceId] is used if there is one, otherwise the SDK
     * generates a new one. Without this, a stored device ID is sticky and a device ID given on a later init is
     * ignored.
     *
     * Only the device ID is cleared. No merge request is sent, and data that is still pending on the device, such
     * as unsent events and requests held back by temporary ID mode, is sent under the newly resolved device ID.
     *
     * The cleared device ID can't be recovered. Leaving this enabled in a released app creates a new user on every
     * app start, so it is meant for development and debugging.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableClearStoredDeviceId(): CountlyConfig {
        clearStoredDeviceId = true
        return this
    }

    /**
     * Sets the salt the SDK adds to each request's checksum, which the server checks to detect
     * requests that were tampered with.
     *
     * @param salt the salt also configured on the server
     * @return Returns the same config object for convenient linking
     */
    public fun setParameterTamperingProtectionSalt(salt: String?): CountlyConfig {
        tamperingProtectionSalt = salt
        return this
    }

    /**
     * Whether the SDK records the app's orientation, portrait or landscape, when a session begins and when it
     * changes. On by default. The JVM reports no orientation.
     *
     * @param shouldTrackOrientation false to record no orientation
     * @return Returns the same config object for convenient linking
     */
    public fun setTrackOrientationChanges(shouldTrackOrientation: Boolean): CountlyConfig {
        trackOrientationChange = shouldTrackOrientation
        return this
    }

    /**
     * Allows public key pinning.
     * Supply list of SSL certificates (base64-encoded strings between "-----BEGIN CERTIFICATE-----" and "-----END CERTIFICATE-----";
     * line breaks in them are ignored) along with server URL starting with "https://". Countly will only accept connections to the server
     * if public key of SSL certificate provided by the server matches one provided to this method.
     * The server's certificate also has to be one the system trusts. A certificate that can not be read makes init throw an
     * [IllegalStateException].
     *
     * @param certificates List of SSL public keys, null for none
     * @return Returns the same config object for convenient linking
     */
    public fun enablePublicKeyPinning(certificates: Array<String>?): CountlyConfig {
        publicKeyPinningCertificates = certificates
        return this
    }

    /**
     * Allows public key pinning, as the form that takes an array does, with the SSL public keys in a list.
     *
     * @param certificates List of SSL public keys
     * @return Returns the same config object for convenient linking
     */
    @JvmSynthetic
    public fun enablePublicKeyPinning(certificates: List<String>): CountlyConfig = enablePublicKeyPinning(certificates.toTypedArray())

    /**
     * Allows certificate pinning.
     * Supply list of SSL certificates (base64-encoded strings between "-----BEGIN CERTIFICATE-----" and "-----END CERTIFICATE-----";
     * line breaks in them are ignored) along with server URL starting with "https://". Countly will only accept connections to the server
     * if certificate provided by the server matches one provided to this method.
     * The server's certificate also has to be one the system trusts. A certificate that can not be read makes init throw an
     * [IllegalStateException].
     *
     * @param certificates List of SSL certificates, null for none
     * @return Returns the same config object for convenient linking
     */
    public fun enableCertificatePinning(certificates: Array<String>?): CountlyConfig {
        certificatePinningCertificates = certificates
        return this
    }

    /**
     * Allows certificate pinning, as the form that takes an array does, with the SSL certificates in a list.
     *
     * @param certificates List of SSL certificates
     * @return Returns the same config object for convenient linking
     */
    @JvmSynthetic
    public fun enableCertificatePinning(certificates: List<String>): CountlyConfig = enableCertificatePinning(certificates.toTypedArray())

    /**
     * Set if Countly SDK should ignore app crawlers
     *
     * @param shouldIgnore if crawlers should be ignored
     * @return Returns the same config object for convenient linking
     */
    public fun setShouldIgnoreAppCrawlers(shouldIgnore: Boolean): CountlyConfig {
        shouldIgnoreAppCrawlers = shouldIgnore
        return this
    }

    /**
     * List of app crawler names that should be ignored
     *
     * @param appCrawlerNames the names to be ignored
     * @return Returns the same config object for convenient linking
     */
    public fun setAppCrawlerNames(appCrawlerNames: Array<String>?): CountlyConfig {
        this.appCrawlerNames = appCrawlerNames
        return this
    }

    /**
     * The app crawler names that should be ignored, as a list.
     *
     * @param appCrawlerNames the names to be ignored
     * @return Returns the same config object for convenient linking
     */
    @JvmSynthetic
    public fun setAppCrawlerNames(appCrawlerNames: List<String>): CountlyConfig = setAppCrawlerNames(appCrawlerNames.toTypedArray())

    /**
     * Set the threshold for event grouping. Event count that is bellow the
     * threshold will be sent on update ticks.
     *
     * @param threshold the number of queued events at which they are sent
     * @return Returns the same config object for convenient linking
     */
    public fun setEventQueueSizeToSend(threshold: Int): CountlyConfig {
        eventQueueSizeThreshold = threshold
        return this
    }

    /**
     * Makes the app begin, update and end sessions itself, instead of the SDK following the app
     * coming to and leaving the foreground. On the JVM, sessions are manual by default.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableManualSessionControl(): CountlyConfig {
        manualSessionControlEnabled = true
        return this
    }

    /**
     * With manual session control, the app begins and ends sessions and the SDK sends the session
     * updates on its timer.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableManualSessionControlHybridMode(): CountlyConfig {
        manualSessionControlHybridModeEnabled = true
        return this
    }

    /**
     * Sets the interval for the automatic session update calls
     * min value 1 (1 second)
     *
     * @param delay in seconds
     * @return Returns the same config object for convenient linking
     */
    public fun setUpdateSessionTimerDelay(delay: Int): CountlyConfig {
        sessionUpdateTimerDelay = delay
        return this
    }

    /**
     * For use during testing
     *
     * @return Returns the same config object for convenient linking
     */
    internal fun setCountlyStore(store: CountlyStore?): CountlyConfig {
        countlyStore = store
        return this
    }

    /**
     * Disable periodic session time updates.
     * By default, Countly will send a request to the server each 60 seconds with a small update
     * containing session duration time. This method allows you to disable such behavior.
     * Note that event updates will still be sent every 100 events or 60 seconds after event recording.
     *
     * @param disable whether or not to disable session time updates
     * @return Returns the same config object for convenient linking
     */
    internal fun setDisableUpdateSessionRequests(disable: Boolean): CountlyConfig {
        disableUpdateSessionRequests = disable
        return this
    }

    /**
     * Disable location tracking
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setDisableLocation(): CountlyConfig {
        disableLocation = true
        return this
    }

    /**
     * Set location parameters.
     * This will be ignored if set together with `setDisableLocation`
     *
     * @param countryCode ISO Country code for the user's country
     * @param city Name of the user's city
     * @param gpsCoordinates comma separate lat and lng values. For example, "56.42345,123.45325"
     * @param ipAddress the user's IP address
     * @return Returns the same config object for convenient linking
     */
    public fun setLocation(countryCode: String?, city: String?, gpsCoordinates: String?, ipAddress: String?): CountlyConfig {
        locationCountyCode = countryCode
        locationCity = city
        locationLocation = gpsCoordinates
        locationIpAddress = ipAddress
        return this
    }

    /**
     * Set the metrics you want to override or additional custom metrics you want to provide
     *
     * @param providedMetricOverride metric keys and the values sent for them
     * @return Returns the same config object for convenient linking
     */
    public fun setMetricOverride(providedMetricOverride: Map<String, String?>?): CountlyConfig {
        metricOverride = providedMetricOverride
        return this
    }

    /**
     * Add a log callback that will duplicate all logs done by the SDK.
     * For each message you will receive the message string and it's targeted log level.
     *
     * @param logCallback receives each log line
     * @return Returns the same config object for convenient linking
     */
    public fun setLogListener(logCallback: ModuleLog.LogCallback?): CountlyConfig {
        providedLogCallback = logCallback
        return this
    }

    /**
     * Set's the new maximum size for the request queue.
     *
     * @param newMaxSize Minimum value is "1".
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxRequestQueueSize(newMaxSize: Int): CountlyConfig {
        maxRequestQueueSize = newMaxSize
        return this
    }

    /**
     * Report direct user attribution
     *
     * @param campaignType the type of the campaign: "countly"
     * @param campaignData the campaign's data: a JSON object with the campaign ID as "cid" and, optionally, the
     * campaign user ID as "cuid"
     * @return Returns the same config object for convenient linking
     */
    public fun setDirectAttribution(campaignType: String?, campaignData: String?): CountlyConfig {
        daCampaignType = campaignType
        daCampaignData = campaignData
        return this
    }

    /**
     * Report indirect user attribution
     *
     * @param attributionValues the user's IDs by their type, such as [AttributionIndirectKey.AdvertisingID]
     * @return Returns the same config object for convenient linking
     */
    public fun setIndirectAttribution(attributionValues: Map<String, String?>?): CountlyConfig {
        iaAttributionValues = attributionValues
        return this
    }

    /**
     * Used to provide user properties that would be sent as soon as possible
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setUserProperties(userProperties: Map<String, Any?>?): CountlyConfig {
        providedUserProperties = userProperties
        return this
    }

    /**
     * If this mode is enabled then the SDK not write the request and event queues to disk
     * until the explicit write signal is given.
     *
     * The explicit write signal is given with the request queue's `esWriteCachesToPersistence`.
     *
     * If not used properly, this mode will lead to data loss or data duplication.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableExplicitStorageMode(): CountlyConfig {
        explicitStorageModeEnabled = true
        return this
    }

    /**
     * Takes over what the platform's official Countly SDK stored in the app, for an app that moves from it to this
     * SDK: its device ID, the requests it had not sent and, on Android, the events it had not put in a request. The
     * first init of the default instance does it, once.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableMigrationFromOfficialSdk(): CountlyConfig {
        migrationFromOfficialSdkEnabled = true
        return this
    }

    /**
     * Disable the health check request that the SDK sends to the server once per initialization.
     * That request reports the SDK's error and warning log counts, the last failed request's status code and error, and back off counts.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableHealthCheck(): CountlyConfig {
        healthCheckEnabled = false
        return this
    }

    /**
     * Set the server configuration to be set while initializing the SDK
     *
     * @param sdkBehaviorSettings The server configuration to be set
     * @return Returns the same config object for convenient linking
     */
    public fun setSDKBehaviorSettings(sdkBehaviorSettings: String?): CountlyConfig {
        this.sdkBehaviorSettings = sdkBehaviorSettings
        return this
    }

    /**
     * Disable the back off mechanism
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableBackoffMechanism(): CountlyConfig {
        this.backOffMechanismEnabled = false
        return this
    }

    /**
     * Disable the SDK behavior settings update calls to the server
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableSDKBehaviorSettingsUpdates(): CountlyConfig {
        this.sdkBehaviorSettingsRequestsDisabled = true
        return this
    }

    /**
     * Compress request bodies between 1 KB and 1 MB with gzip before sending them.
     * The SDK compresses only after the server's SDK behavior settings answer said it reads compressed bodies,
     * so older servers keep getting plain requests. It needs the SDK behavior settings updates to be on.
     * A compressed request that the server, or something in front of it, answers without accepting stops compression
     * until the next SDK behavior settings answer says again that the server reads compressed bodies.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableRequestCompression(): CountlyConfig {
        this.requestCompressionEnabled = true
        return this
    }

    /**
     * Set the request timeout duration in seconds
     * Minimum value is "1" second
     * Default value is "30" seconds
     *
     * @param requestTimeoutDuration The request timeout duration in seconds
     * @return Returns the same config object for convenient linking
     */
    public fun setRequestTimeoutDuration(requestTimeoutDuration: Int): CountlyConfig {
        this.requestTimeoutDuration = requestTimeoutDuration.coerceAtLeast(1)
        return this
    }

    /**
     * Makes the requests whose answer the SDK waits for, such as remote config downloads, go one
     * after another instead of side by side. Default is false: they go side by side.
     *
     * @param useSerial set to true to send them one after another
     * @return Returns the same config object for convenient linking
     */
    public fun setUseSerialExecutor(useSerial: Boolean): CountlyConfig {
        this.useSerialExecutor = useSerial
        return this
    }

    /**
     * Applies the SDK's recommended security hardening in a single call. This SDK shows no
     * WebView-based UI, so this keeps console logging off in production builds
     * ([disableSDKLoggingInProduction]).
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableRecommendedSecuritySettings(): CountlyConfig {
        disableSDKLoggingInProduction()
        return this
    }

    /**
     * Disable the gradual request cleaner. By default when the request queue exceeds the configured
     * maximum size, only a limited number of the oldest requests are removed per cleanup cycle
     * (capped by an internal loop limit of 100) to gradually shrink the queue. Calling this method changes
     * the behavior so that whenever the queue exceeds the maximum size, all overflowing requests
     * (plus one extra slot for the new request) are removed in a single operation.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableGradualRequestCleaner(): CountlyConfig {
        this.disableGradualRequestCleaner = true
        return this
    }

    /**
     * Kept for apps that move from the Android SDK, where the setting has no effect either.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun setPushIntentAddMetadata(enable: Boolean): CountlyConfig {
        pushIntentAddMetadata = enable
        return this
    }

    /**
     * Disable storing the default push consent on initialization.
     * When consent is not required, the SDK stores at each initialization that push consent is given, so that a push
     * message which arrives while the SDK is not initialized is shown. With this setting it stores nothing then. When
     * consent is required, the push consent the user gave or removed is stored either way.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableStoringDefaultPushConsent(): CountlyConfig {
        this.disableStoringDefaultPushConsent = true
        return this
    }

    /**
     * Disable view restart when manual view recording is done.
     * By default, when automatic view tracking is not enabled, the views the app records end as the app goes to the
     * background and start again as it comes back, so that their durations count the time in the foreground. With
     * this option the views the app records keep running through the background and are not restarted.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun disableViewRestartForManualRecording(): CountlyConfig {
        this.disableViewRestartForManualRecording = true
        return this
    }

    /**
     * Calling this would enable automatic download triggers for remote config.
     * This way the SDK would automatically initiate remote config download at specific points.
     * For example, those include: the SDK finished initializing, device ID is changed, consent is given
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableRemoteConfigAutomaticTriggers(): CountlyConfig {
        enableRemoteConfigAutomaticDownloadTriggers = true
        return this
    }

    /**
     * Calling this would enable automatic enrollment of the user to the available experiments when RC is downloaded.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enrollABOnRCDownload(): CountlyConfig {
        enableAutoEnrollFlag = true
        return this
    }

    /**
     * If this option is not enabled then when the device ID is changed without merging, remote config values are
     * cleared. If this option is enabled then the previous values are not cleared but they are marked as not from the
     * current user.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableRemoteConfigValueCaching(): CountlyConfig {
        enableRemoteConfigValueCaching = true
        return this
    }

    /**
     * Calling this adds global listeners for remote config download callbacks.
     * Calling this multiple times would add multiple listeners
     *
     * @param callback The callback that will be called after a remote config download finished
     * @return Returns the same config object for convenient linking
     */
    public fun RemoteConfigRegisterGlobalCallback(callback: RCDownloadCallback): CountlyConfig {
        remoteConfigGlobalCallbackList.add(callback)
        return this
    }

    /**
     * SDK Internal Limits configuration interface to be used with CountlyConfig
     */
    public val sdkInternalLimits: ConfigSdkInternalLimits = ConfigSdkInternalLimits()

    /**
     * Crash Reporting configuration interface to be used with CountlyConfig
     */
    public val crashes: ConfigCrashes = ConfigCrashes()

    /**
     * APM configuration interface to be used with CountlyConfig
     */
    public val apm: ConfigApm = ConfigApm()

    /**
     * Experimental configuration interface to be used with CountlyConfig
     *
     * This is an EXPERIMENTAL feature, and it can have breaking changes.
     */
    public val experimental: ConfigExperimental = ConfigExperimental()
}
