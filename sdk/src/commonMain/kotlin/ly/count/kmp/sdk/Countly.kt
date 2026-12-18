// The SDK instance the app works with: the registry of named instances, init with its validation and the wiring
// of the store, the request queue and the modules, the global timer, halt and stop, and the accessors through
// which the app reaches each feature. Init state and log lines are also offered as flows.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.time.Clock

/**
 * An instance of the Countly SDK. Get the shared instance with [sharedInstance], or a named one with [instance],
 * initialise it with [init], and reach each feature through its accessor, such as [consent] or [deviceId].
 */
public class Countly internal constructor() {
    /** The time this instance reports: the clock, moved back by the instance's timestamp offset. */
    internal val reportedTime = ReportedTime()

    /** The instance's logger. */
    public val L: ModuleLog = ModuleLog().also { it.reportedTime = reportedTime }

    /** Guards the instance's state: init, teardown and every call the app makes through a feature's accessor. */
    internal val lock = SynchronizedObject()

    /** The name of the SDK sent with every request. */
    public var COUNTLY_SDK_NAME: String = SDK_NAME

    /** The version of the SDK sent with every request. */
    public var COUNTLY_SDK_VERSION_STRING: String = SDK_VERSION

    internal var config: CountlyConfig? = null
    internal var connectionQueue: ConnectionQueue? = null

    /** The certificate pins the requests of this instance's init are checked against, if it has any. */
    private var certificatePins: CertificatePins? = null

    /** The request queue of this instance's init, which its timer ticks; a config shared with a later init names that init's. */
    private var requestQueueProvider: RequestQueueProvider? = null

    /** The health check counters of this instance's init, which its timer stores. */
    private var healthTracker: HealthTracker? = null

    @Volatile
    internal var countlyStore: CountlyStore? = null

    /** The device information this instance's init built; it notes whether the app is in the foreground. */
    private var deviceInfo: DeviceInfo? = null

    /** Releases what the request queue sends through, once its processor has ended. */
    private var connectionQueueRelease: (() -> Unit)? = null

    /** The modules in the order they hear the SDK's hooks; replaced as a whole, never changed in place. */
    @Volatile
    internal var modules: List<ModuleBase> = emptyList()

    @Volatile
    internal var moduleConfiguration: ModuleConfiguration? = null

    @Volatile
    internal var moduleRequestQueue: ModuleRequestQueue? = null

    @Volatile
    internal var moduleConsent: ModuleConsent? = null

    @Volatile
    internal var moduleDeviceId: ModuleDeviceId? = null

    @Volatile
    internal var moduleCrash: ModuleCrash? = null

    @Volatile
    internal var moduleEvents: ModuleEvents? = null

    @Volatile
    internal var moduleUserProfile: ModuleUserProfile? = null

    @Volatile
    internal var moduleViews: ModuleViews? = null

    @Volatile
    internal var moduleRatings: ModuleRatings? = null

    @Volatile
    internal var moduleSessions: ModuleSessions? = null

    @Volatile
    internal var moduleRemoteConfig: ModuleRemoteConfig? = null

    @Volatile
    internal var moduleAPM: ModuleAPM? = null

    @Volatile
    internal var moduleLocation: ModuleLocation? = null

    @Volatile
    internal var moduleFeedback: ModuleFeedback? = null

    @Volatile
    internal var moduleAttribution: ModuleAttribution? = null

    @Volatile
    internal var moduleHealthCheck: ModuleHealthCheck? = null

    @Volatile
    internal var moduleConnectionTest: ModuleConnectionTest? = null

    /** The global timer: it sends the queued events and requests every [timerPeriodMs]. */
    internal var timerJob: Job? = null
    internal var timerPeriodMs: Long = 0

    /** This instance's internal limits, resolved from the developer's config and the behavior settings. */
    internal val sdkInternalLimits: ConfigSdkInternalLimits = ConfigSdkInternalLimits()

    /** The suffix of this instance's storage; empty for the shared instance. */
    internal var storageNamespace: String = ""

    internal var requestHeaderCustomValues: MutableMap<String, String>? = null

    @Volatile
    internal var EVENT_QUEUE_SIZE_THRESHOLD: Int = EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT

    @Volatile
    internal var isHttpPostForced: Boolean = false

    @Volatile
    internal var isBeginSessionSent: Boolean = false

    /** The context the instance was initialised with. */
    internal var context: PlatformContext? = null

    /** The name this instance is registered under; decides its storage namespace. */
    internal var instanceName: String = DEFAULT_NAME

    /** Set once the registry handed this object out under [instanceName]. */
    private var wasRegistered = false

    @Volatile
    private var sdkIsInitialised = false

    private var enableLogging = false
    private var loggingForcedOffForProduction = false
    private var calledAtLeastOnceOnStart = false

    /** How many of the app's screens are started, as this instance counted them. */
    private val activityCount = atomic(0)

    /** Whether the platform reports the app's lifecycle to this instance by itself; the app's own calls are then ignored. */
    @Volatile
    private var lifecycleObservedAutomatically = false

    /** Whether this run counts the started screens exactly, from the dispatcher's count when it joined the lifecycle. */
    @Volatile
    private var startedScreenCountExact = false

    /** The dispatcher the instance's background work runs on, unless the config sets one. */
    private val ownBackgroundDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    /** The dispatcher the instance's background work runs on. */
    internal var backgroundDispatcher: CoroutineDispatcher = ownBackgroundDispatcher

    /** The scope of the instance's background work; cancelled at teardown and created again by init. */
    internal var scope: CoroutineScope = CoroutineScope(SupervisorJob() + backgroundDispatcher)

    private val initializedState = MutableStateFlow(false)

    /** Whether the instance is initialised: true from the end of [init] until [halt] or [stop]. */
    public val initialized: StateFlow<Boolean> = initializedState.asStateFlow()

    /**
     * Every line the instance logs, while it is collected; nothing is replayed to a late collector. A collector that
     * falls behind, as one on a busy main thread can, gets the newest 64 lines it has not taken, and the older ones are
     * dropped for it.
     */
    public val logMessages: SharedFlow<LogMessage> = L.messages

    /** The names of the features consent is given to. */
    public object CountlyFeatureNames {
        /** Sessions: their begin, update and end requests. */
        public const val sessions: String = "sessions"
        /** The events the app records, timed ones included. */
        public const val events: String = "events"
        /** Views, recorded by the app or tracked automatically. */
        public const val views: String = "views"
        /** Scrolls; with [clicks], the action events reported for heatmaps. */
        public const val scrolls: String = "scrolls"
        /** Clicks; with [scrolls], the action events reported for heatmaps. */
        public const val clicks: String = "clicks"
        /**
         * The user's location. Without this consent the SDK sends no location and asks the server to erase the one it
         * has.
         */
        public const val location: String = "location"
        /** Crash reports, of handled and unhandled exceptions. */
        public const val crashes: String = "crashes"
        /** Campaign attribution, direct and indirect. */
        public const val attribution: String = "attribution"
        /** The user's profile, and the orientation the app is in. */
        public const val users: String = "users"
        /** Push notifications: the push token, the server's messages the SDK shows, and the actions on them. */
        public const val push: String = "push"
        /** Ratings: the results of rating widgets and the rating events. */
        public const val starRating: String = "star-rating"
        /** Performance monitoring: custom traces, network traces and the app start time. */
        public const val apm: String = "apm"
        /** Feedback widgets: surveys, NPS and rating widgets. */
        public const val feedback: String = "feedback"
        /** Remote config and A/B testing. */
        public const val remoteConfig: String = "remote-config"
        /** Content and journeys, which the SDK does not support yet. */
        public const val content: String = "content"
        /** The device metrics sent on their own, through `requestQueue().recordMetrics`, and with the health check. */
        public const val metrics: String = "metrics"
    }

    /** The push providers of an Android app. A push token is sent to the server with the provider that gave it. */
    public enum class CountlyMessagingProvider {
        /** Firebase Cloud Messaging. */
        FCM,

        /** Huawei's push kit. */
        HMS,
    }

    /**
     * Initialises the instance with [config]; must be called before the instance is used. A second call while the
     * instance runs changes nothing.
     *
     * @throws IllegalArgumentException when the config has no context, no valid server URL or no app key
     */
    public fun init(config: CountlyConfig): Countly = synchronized(lock) { initInternal(config) }

    private fun initInternal(config: CountlyConfig): Countly {
        //determine whether console logging must stay off for production builds before any logging call
        loggingForcedOffForProduction = shouldForceLoggingOffForProduction(config)
        if (loggingForcedOffForProduction && enableLogging) {
            //console logging the app turned on before init goes off too
            setLoggingEnabled(false)
        }

        //enable logging
        if (config.loggingEnabled) {
            //enable logging before any potential logging calls
            setLoggingEnabled(true)
        }

        L.SetListener(config.providedLogCallback)

        if (COUNTLY_SDK_NAME == SDK_NAME && COUNTLY_SDK_VERSION_STRING == SDK_VERSION) {
            L.d("[Init] Initializing Countly [$COUNTLY_SDK_NAME] SDK version [$COUNTLY_SDK_VERSION_STRING]")
        } else {
            L.d("[Init] Initializing Countly [$COUNTLY_SDK_NAME] SDK version [$COUNTLY_SDK_VERSION_STRING] default name[$SDK_NAME] default version[$SDK_VERSION]")
        }

        val providedContext = config.platformContext
            ?: throw IllegalArgumentException("valid context is required in Countly init, but was provided 'null'")
        logProvidedContext(providedContext, L)

        val serverURL = config.serverURL
        if (serverURL == null || !UtilsNetworking.isValidURL(serverURL)) {
            throw IllegalArgumentException("valid serverURL is required")
        }

        if (serverURL.endsWith('/')) {
            L.v("[Init] Removing trailing '/' from provided server url")
            config.serverURL = serverURL.dropLast(1) //removing trailing '/' from server url
        }

        config.serverURLOnion = checkedServerURLOnion(config)

        if (config.appKey.isNullOrEmpty()) {
            throw IllegalArgumentException("valid appKey is required, but was provided either 'null' or empty String")
        }

        //the name this instance is registered under decides its storage namespace; the shared instance keeps the
        //files without a suffix
        storageNamespace = if (instanceName == DEFAULT_NAME) "" else CountlyStore.sanitizeNamespace(instanceName)

        if (config.initialisedForNamespace != null && storageNamespace != config.initialisedForNamespace) {
            L.w("[Init] This CountlyConfig was already used to initialise another instance. Each instance keeps its own storage, device id and internal limits, but the values you set on this object apply to every instance built from it. Prefer a fresh CountlyConfig per instance.")
        }

        //A handle whose name removeInstance deregistered would build a second store and queue over the namespace
        //the instance registered under that name now uses, so it is refused: the caller takes a fresh handle
        if (wasRegistered && registeredInstance(instanceName) !== this) {
            L.e("[Init] This handle for instance [$instanceName] was removed from the registry and can not be initialised again; another object is registered under that name. Obtain a fresh handle with Countly.instance(name).")
            return this
        }

        if (config.deviceID == "") {
            //device ID is provided but it's a empty string
            L.w("[Countly] init, Provided device ID is an empty string. It will be ignored. And a new one will be generated by the SDK.")
            L.trackLogCode("w601")
            // setting device id as null to trigger SDK device id generation
            config.setDeviceId(null)
        }

        L.d("[Init] SDK initialised with the URL:[${config.serverURL}] and the appKey:[${config.appKey}]")

        //set internal context, it's allowed to be changed on the second init call
        context = instanceContext(providedContext, L)

        if (sdkIsInitialised) {
            //if this is not the first time we are calling init
            L.w("[Init] init was called again after the SDK was started, only the application context is updated")
            L.trackLogCode("w110")
            return this
        }

        L.d("[Init] About to init internal systems")

        //read before anything is set up, so that a pinned certificate that can not be read stops init with nothing changed
        val pins = try {
            CertificatePins.parse(config.publicKeyPinningCertificates, config.certificatePinningCertificates)
        } catch (ex: IllegalArgumentException) {
            throw IllegalStateException(ex)
        }

        this.config = config

        //before anything of this init reads the time it reports
        reportedTime.offsetMs = 0L
        reportedTime.takeOffset(config.timestampOffsetMs, L, "[Init]")

        resolveInternalLimits(config.sdkInternalLimits)

        //Take this instance's own copy of the resolved limits. From here on the SDK reads and writes
        //sdkInternalLimits, never config.sdkInternalLimits, so a second instance built from the same config gets
        //its own limits. ModuleConfiguration layers the behavior settings on top of this copy.
        sdkInternalLimits.copyFrom(config.sdkInternalLimits)

        backgroundDispatcher = config.backgroundDispatcher ?: ownBackgroundDispatcher
        scope = CoroutineScope(SupervisorJob(config.backgroundParentJob) + backgroundDispatcher)

        var timerDelay = TIMER_DELAY_IN_SECONDS
        config.sessionUpdateTimerDelay?.let {
            //if we need to change the timer delay, do that first
            L.d("[Init] Setting custom session update timer delay, [$it]")
            timerDelay = it.toLong()
        }
        startTimer(timerDelay)

        if (config.explicitStorageModeEnabled) {
            L.i("[Init] Explicit storage mode is being enabled")
        }

        //Init writes the store, the queue and the providers onto the config. A later init must start from what the
        //developer configured, not from what this one wrote, so the snapshot taken at the first init resets them.
        synchronized(config.derivedFieldsLock) {
            initWithDerivedFields(config, pins)
        }

        return this
    }

    /** The part of init that writes derived fields onto [config], under its lock; the request queue sends checking [pins]. */
    private fun initWithDerivedFields(config: CountlyConfig, pins: CertificatePins?) {
        val snapshot = config.derivedFieldSnapshot
        if (snapshot == null) {
            config.derivedFieldSnapshot = DerivedFieldSnapshot(config)
        } else {
            snapshot.restoreOnto(config)
        }
        config.initialisedForNamespace = storageNamespace

        //what tells this instance's storage from every other: its location, or, for a storage a test gave, its
        //namespace and that storage
        val storageIdentity = (if (config.storageOverride == null) storageLocation(context!!, storageNamespace, config.appKey!!) else storageNamespace) to config.storageOverride

        //set or create the CountlyStore
        val store = config.countlyStore ?: CountlyStore(
            config.storageOverride ?: createKeyValueStorage(context!!, storageNamespace, config.appKey!!, L),
            L,
            config.explicitStorageModeEnabled,
            sharedStoreState(storageIdentity),
            //push belongs to the default instance, so only its store reads and writes the push storage
            if (storageNamespace.isEmpty()) config.pushStorageOverride ?: createPushStorage(context!!) else null,
        ).also { config.countlyStore = it }
        store.reportedTime = reportedTime
        countlyStore = store

        if (config.pcc != null) {
            L.i("[Init] Attaching a performance counter collector")
            store.pcc = config.pcc
        }

        if (config.maxRequestQueueSize < 1) {
            L.w("[Init] provided request queue size is less than 1. Replacing it with 1.")
            L.trackLogCode("w121")
            config.maxRequestQueueSize = 1
        }
        L.d("[Init] request queue size set to [${config.maxRequestQueueSize}]")
        store.setLimits(config.maxRequestQueueSize)

        if (config.disableGradualRequestCleaner) {
            L.d("[Init] Disabling gradual request queue cleaning. Overflow will be removed in one pass.")
            store.setDisableGradualRequestCleaner(true)
        }

        if (config.storageProvider == null) {
            // outside of tests this should be null
            config.storageProvider = store
        } else {
            L.d("[Init] Custom event storage provider was provided")
        }

        if (config.eventQueueProvider == null) {
            config.eventQueueProvider = store
        } else {
            L.d("[Init] Custom event queue provider was provided")
        }

        val queue = createConnectionQueue(config, pins)
        if (config.requestQueueProvider == null) {
            config.requestQueueProvider = queue
        } else {
            L.d("[Init] Custom request queue provider was provided")
        }

        if (config.safeEventIDGenerator == null) {
            //if we didn't override this for a test
            config.safeEventIDGenerator = SafeIDGenerator { Utils.safeRandomVal(reportedTime.clockMs()) }
        }

        if (config.safeViewIDGenerator == null) {
            //if we didn't override this for a test
            config.safeViewIDGenerator = SafeIDGenerator { Utils.safeRandomVal(reportedTime.clockMs()) }
        }

        if (config.immediateRequestGenerator == null) {
            config.immediateRequestGenerator = immediateRequestGenerator(config.useSerialExecutor)
        }

        if (config.metricProviderOverride != null) {
            L.d("[Init] Custom metric provider was provided")
        }
        val deviceInfo = DeviceInfo(config.metricProviderOverride, createPlatformMetricProvider(context!!, L))
        config.deviceInfo = deviceInfo
        this.deviceInfo = deviceInfo

        if (config.tamperingProtectionSalt != null) {
            L.d("[Init] Parameter tampering protection salt set")
        }

        if (config.dropAgeHours < 0) {
            config.dropAgeHours = 0
            L.d("[Init] Drop older requests threshold can not be negative. No threshold will be set.")
        }

        if (config.dropAgeHours > 0) {
            L.d("[Init] Drop older requests threshold set to:[${config.dropAgeHours}] hours")
        }

        //no data means a new install, which starts at the latest data schema version
        val storageProvider = config.storageProvider!!
        if (storageProvider.getDataSchemaVersion() < 0 && !storageProvider.anythingSetInStorage()) {
            storageProvider.setDataSchemaVersion(DATA_SCHEMA_VERSIONS)
        }

        //before the modules read the device ID and the queues. The official SDK stored for the default instance
        if (config.migrationFromOfficialSdkEnabled && storageNamespace.isEmpty()) {
            (config.officialSdkStorageOverride ?: createOfficialSdkStorage(context!!, L))?.let { official ->
                store.migrateFromOfficialSdk(official, config.deviceID != null, L)
            }
        }

        //initialise modules
        val healthCheckModule = ModuleHealthCheck(this, config)
        val healthTracker = config.healthTracker!!
        this.healthTracker = healthTracker
        this.requestQueueProvider = config.requestQueueProvider
        val configurationModule = ModuleConfiguration(this, config)
        val requestQueueModule = ModuleRequestQueue(this, config)
        val consentModule = ModuleConsent(this, config)
        val deviceIdModule = ModuleDeviceId(this, config)
        val crashModule = ModuleCrash(this, config)
        val eventsModule = ModuleEvents(this, config)
        val userProfileModule = ModuleUserProfile(this, config)
        val viewsModule = ModuleViews(this, config)
        val ratingsModule = ModuleRatings(this, config)
        val sessionsModule = ModuleSessions(this, config)
        val remoteConfigModule = ModuleRemoteConfig(this, config)
        val apmModule = ModuleAPM(this, config)
        val locationModule = ModuleLocation(this, config)
        val feedbackModule = ModuleFeedback(this, config)
        val attributionModule = ModuleAttribution(this, config)
        val connectionTestModule = ModuleConnectionTest(this, config)
        moduleHealthCheck = healthCheckModule
        moduleRequestQueue = requestQueueModule
        moduleConsent = consentModule
        moduleDeviceId = deviceIdModule
        moduleCrash = crashModule
        moduleEvents = eventsModule
        moduleUserProfile = userProfileModule
        moduleViews = viewsModule
        moduleRatings = ratingsModule
        moduleSessions = sessionsModule
        moduleRemoteConfig = remoteConfigModule
        moduleAPM = apmModule
        moduleLocation = locationModule
        moduleFeedback = feedbackModule
        moduleAttribution = attributionModule
        moduleConnectionTest = connectionTestModule

        //the health check is set at the end to detect any health issues with other modules before sending the report
        modules = listOfNotNull(
            configurationModule,
            requestQueueModule,
            consentModule,
            deviceIdModule,
            crashModule,
            eventsModule,
            userProfileModule,
            viewsModule,
            ratingsModule,
            sessionsModule,
            remoteConfigModule,
            apmModule,
            locationModule,
            feedbackModule,
            attributionModule,
            connectionTestModule,
            healthCheckModule,
            config.testModuleListener,
        )

        //add missing providers
        val consentProvider = config.consentProvider!!
        val deviceIdProvider = config.deviceIdProvider!!
        configurationModule.consentProvider = consentProvider
        requestQueueModule.consentProvider = consentProvider
        healthCheckModule.setConsentProvider(consentProvider)
        requestQueueModule.deviceIdProvider = deviceIdProvider
        //these two are constructed before ModuleDeviceId exists, so their own field is still unset; fill it in here
        configurationModule.deviceIdProvider = deviceIdProvider
        healthCheckModule.deviceIdProvider = deviceIdProvider
        //the configuration module is built before the request queue module makes the base info provider, so its own
        //field is still unset; fill it in here
        configurationModule.baseInfoProvider = config.baseInfoProvider!!
        consentModule.deviceIdProvider = deviceIdProvider
        //the views module is built after the events module, and gives the view IDs events carry
        eventsModule.viewIdProvider = config.viewIdProvider!!

        L.setHealthChecker(healthTracker)
        //the logger has been capturing the SDK's own log lines since the first one, hand it what it needs to act on
        //the log gathering directive that the configuration module has read by now
        L.setLogGatheringProviders(config.configProvider!!, consentProvider, config.requestQueueProvider!!, deviceIdProvider, scope)

        L.i("[Init] Finished initialising modules")

        //set from the config on every init: what an earlier run added or forced, such as a user's token, ends with it
        requestHeaderCustomValues = null
        config.customNetworkRequestHeaders?.let {
            L.i("[Countly] Calling addCustomNetworkRequestHeaders")
            //a copy, so that two instances configured from one map do not share the headers one of them adds
            requestHeaderCustomValues = HashMap(it)
            L.i("[Countly] init, custom network request headers are copied at init: later changes to the map you passed to CountlyConfig will NOT be picked up. Use Countly.requestQueue().addCustomNetworkRequestHeaders(...) to change them while the SDK is running")
        }

        isHttpPostForced = config.httpPostForced
        if (config.httpPostForced) {
            L.d("[Init] Setting HTTP POST to be forced")
        }

        if (config.tamperingProtectionSalt != null) {
            L.d("[Init] Enabling tamper protection")
        }

        //resolved value, not the config's: ModuleConfiguration has layered the stored behavior settings on top of
        //what the developer configured
        if (configurationModule.currentVDropAgeHours > 0) {
            L.d("[Init] Enabling drop older request threshold")
            store.setRequestAgeLimit(configurationModule.currentVDropAgeHours)
        }

        configurationModule.currentVEventQueueSizeThreshold?.let { threshold ->
            L.d("[Init] Setting event queue size: [$threshold]")
            if (threshold < 1) {
                L.d("[Init] queue size can't be less than zero")
                configurationModule.currentVEventQueueSizeThreshold = 1
            }
            EVENT_QUEUE_SIZE_THRESHOLD = configurationModule.currentVEventQueueSizeThreshold!!
        }

        if (config.publicKeyPinningCertificates != null) {
            L.i("[Init] Enabling public key pinning")
            queue.publicKeyPinCertificates = config.publicKeyPinningCertificates
        }

        if (config.certificatePinningCertificates != null) {
            L.i("[Init] Enabling certificate pinning")
            queue.certificatePinCertificates = config.certificatePinningCertificates
        }

        //initialize networking queues
        queue.L = L
        queue.reportedTime = reportedTime
        queue.healthTracker = healthTracker
        queue.configProvider = config.configProvider!!
        queue.consentProvider = consentProvider
        queue.deviceInfo = deviceInfo
        queue.pcc = config.pcc
        queue.storageProvider = storageProvider
        queue.baseInfoProvider = config.baseInfoProvider!!
        queue.setDeviceId(deviceIdProvider)
        queue.setRequestHeaderCustomValues(requestHeaderCustomValues)
        queue.setMetricOverride(config.metricOverride)
        queue.claimStorage(storageIdentity)
        queue.requestInfoProvider = requestInfoProvider(config.tamperingProtectionSalt)
        queue.instanceStateProvider = instanceStateProvider

        sdkIsInitialised = true
        //AFTER THIS POINT THE SDK IS COUNTED AS INITIALISED
        initializedState.value = true

        joinLifecycle(context!!, deviceInfo)

        //the screen already in front when the SDK starts, for the modules that work with it
        takeInitialScreen(config)?.let { screen ->
            L.d("[Countly] Seeding modules with initial activity: [${screen.shortName}]")
            for (module in modules) {
                module.onInitialActivitySeeded(screen)
            }
        }

        //the push provider hands the token over only at app start, so an instance started again sends the one it had.
        //Before the modules' initFinished: there the consent module tells the push code, which hands over the token it
        //holds, and that one is debounced when it is the same
        resendLastPushToken("init, sending the push token this instance had before it was stopped")

        L.i("[Init] About to call module 'initFinished'")

        for (module in modules) {
            module.initFinished(config)
        }

        //Record what the SDK ended up writing onto the config: a later init resets a value only if it still holds
        //this, so the SDK's own write-backs are undone while anything the developer changed in between is honoured
        config.derivedFieldSnapshot!!.captureApplied(config)
        L.onSdkInitFinished()

        L.i("[Init] Finished initialising SDK")
    }

    /** Raises each limit below 1 to 1 with a w121, and fills each unset limit with the SDK default. */
    private fun resolveInternalLimits(limits: ConfigSdkInternalLimits) {
        limits.maxKeyLength = resolveLimit("maxKeyLength", limits.maxKeyLength, maxKeyLengthDefault)
        limits.maxValueSize = resolveLimit("maxValueSize", limits.maxValueSize, maxValueSizeDefault)

        if (limits.maxValueSizePicture < 1) {
            limits.maxValueSizePicture = 1
            L.w("[Init] provided 'maxValueSizePicture' is less than '1'. Setting it to '1'.")
            L.trackLogCode("w121")
        }

        limits.maxSegmentationValues = resolveLimit("maxSegmentationValues", limits.maxSegmentationValues, maxSegmentationValuesDefault)
        limits.maxBreadcrumbCount = resolveLimit("maxBreadcrumbCount", limits.maxBreadcrumbCount, maxBreadcrumbCountDefault)
        limits.maxStackTraceLinesPerThread = resolveLimit("maxStackTraceLinesPerThread", limits.maxStackTraceLinesPerThread, maxStackTraceLinesPerThreadDefault)
        limits.maxStackTraceLineLength = resolveLimit("maxStackTraceLineLength", limits.maxStackTraceLineLength, maxStackTraceLineLengthDefault)
    }

    /**
     * The onion URL of [config] as the instance uses it: null when none is set, and without a trailing '/'. Throws
     * for one that is not an http or https URL, and for one that is not https while certificates or public keys are
     * pinned: the pinned client sends over https only, so nothing could be sent to it.
     */
    private fun checkedServerURLOnion(config: CountlyConfig): String? {
        val serverURLOnion = config.serverURLOnion
        if (serverURLOnion.isNullOrBlank()) {
            return null
        }
        if (!UtilsNetworking.isValidURL(serverURLOnion)) {
            throw IllegalArgumentException("valid serverURLOnion is required when one is set")
        }
        val pinned = config.publicKeyPinningCertificates != null || config.certificatePinningCertificates != null
        if (pinned && !serverURLOnion.trimStart().startsWith("https:", ignoreCase = true)) {
            throw IllegalArgumentException("serverURLOnion must start with https once certificates or public keys are pinned")
        }
        if (serverURLOnion.endsWith('/')) {
            L.v("[Init] Removing trailing '/' from provided onion server url")
            return serverURLOnion.dropLast(1)
        }
        return serverURLOnion
    }

    /** The limit named [name]: [provided] raised to 1 with a w121 when it is below, or [defaultValue] when unset. */
    private fun resolveLimit(name: String, provided: Int?, defaultValue: Int): Int {
        if (provided == null) {
            return defaultValue
        }

        var resolved = provided
        if (resolved < 1) {
            resolved = 1
            L.w("[Init] provided '$name' is less than '1'. Setting it to '1'.")
            L.trackLogCode("w121")
        }
        L.i("[Init] provided '$name' override:[$resolved]")
        return resolved
    }

    /**
     * The request queue of this init, sending on its own routes on its own scope. Both outlive the instance's
     * teardown until the queue's running processor ends, so that it can send what the teardown queued.
     */
    private fun createConnectionQueue(config: CountlyConfig, pins: CertificatePins?): ConnectionQueue {
        val queueScope = CoroutineScope(SupervisorJob(config.backgroundParentJob) + backgroundDispatcher)
        val settings = HttpClientSettings(config.requestTimeoutMillis(), pins)
        val engineOverride = config.httpEngineOverride
        //an engine the config gave serves every route and belongs to the config
        val routes = if (engineOverride != null) {
            Routes(settings, { engineOverride }, closesEngines = false, config.proxy, config.useOnionUrl, L)
        } else {
            Routes(settings, ::createPlatformHttpEngine, closesEngines = true, config.proxy, config.useOnionUrl, L)
        }

        val queue = ConnectionQueue(queueScope, routes)
        connectionQueue = queue
        certificatePins = pins
        connectionQueueRelease = {
            routes.close()
            queueScope.cancel()
        }
        return queue
    }

    /** Creates the makers of the requests sent outside the queue; with [serial], they send one at a time. */
    private fun immediateRequestGenerator(serial: Boolean): ImmediateRequestGenerator {
        val serialRequests = if (serial) Mutex() else null
        return object : ImmediateRequestGenerator {
            override fun CreateImmediateRequestMaker(): ImmediateRequestI = ImmediateRequestMaker(scope, serialRequests)

            override fun CreatePreflightRequestMaker(): ImmediateRequestI = PreflightRequestMaker(scope, serialRequests)
        }
    }

    /**
     * What the request queue reads of this instance for each request. The processor can still be sending after a
     * teardown cleared the modules, so each read falls back to the configured value.
     */
    private fun requestInfoProvider(requestSalt: String?): RequestInfoProvider {
        val configuredDropAgeHours = config!!.dropAgeHours
        return object : RequestInfoProvider {
            override fun isHttpPostForced(): Boolean = moduleRequestQueue?.isHttpPostForcedInternal() ?: isHttpPostForced

            //false when the module is gone: never drop a queued request on the way out
            override fun isDeviceAppCrawler(): Boolean = moduleRequestQueue?.isDeviceAppCrawlerInternal() ?: false

            override fun ifShouldIgnoreCrawlers(): Boolean = moduleRequestQueue?.ifShouldIgnoreCrawlersInternal() ?: true

            override fun getRequestDropAgeHours(): Int = moduleConfiguration?.currentVDropAgeHours ?: configuredDropAgeHours

            //frozen at init: only the developer sets the salt, and the config may be shared with another instance
            override fun getRequestSalt(): String? = requestSalt
        }
    }

    /** What the request queue reads of this instance's state. */
    private val instanceStateProvider = object : InstanceStateProvider {
        override fun getSdkName(): String = COUNTLY_SDK_NAME

        override fun getSdkVersion(): String = COUNTLY_SDK_VERSION_STRING

        override fun isInitialized(): Boolean = this@Countly.isInitialized()

        override fun setBeginSessionSent() {
            isBeginSessionSent = true
        }
    }

    /** Whether [init] has been called and the instance was not halted or stopped since. */
    public fun isInitialized(): Boolean = sdkIsInitialised

    /** Whether the app's first activity start reached the instance. */
    public fun hasBeenCalledOnStart(): Boolean = calledAtLeastOnceOnStart

    /**
     * Joins the platform's lifecycle and starts the screen count: from the dispatcher's count when it is exact, else
     * from whether the platform knows the app to be in the foreground.
     */
    private fun joinLifecycle(context: PlatformContext, deviceInfo: DeviceInfo) {
        lifecycleObservedAutomatically = startPlatformLifecycle(context, L)
        //taken in the same step as joining: this instance hears exactly the reports after the count
        val exactStartedScreenCount = if (lifecycleObservedAutomatically) CountlyLifecycleDispatcher.register(this) else -1
        startedScreenCountExact = exactStartedScreenCount >= 0

        if (exactStartedScreenCount >= 0) {
            L.d("[Countly] Seeding the activity counter from the lifecycle dispatcher: [$exactStartedScreenCount] activities are started.")
            //the dispatcher added the count to the counter while this instance joined
            if (activityCount.value > 0) {
                deviceInfo.inForeground()
            }
        } else if (appAtLeastStarted()) {
            L.d("[Countly] SDK detects that the app is in the foreground. Increasing the activity counter and setting the foreground state.")
            activityCount.incrementAndGet()
            deviceInfo.inForeground()
        }
    }

    /**
     * Whether the app is in the foreground: a screen this instance counted is started, or, when the count is not
     * exact, the platform's lifecycle reports the app started, which covers screens the instance does not see. An
     * exact count decides alone: Android's process lifecycle reports the app stopped only 700 ms after the last
     * activity paused.
     */
    internal fun lifecycleAtLeastStarted(): Boolean =
        activityCount.value > 0 || (!startedScreenCountExact && appAtLeastStarted())

    /** How many of the app's screens are started, as this instance counted them. */
    internal fun getActivityCount(): Int = activityCount.value

    /**
     * The token of this instance's current joining of the lifecycle dispatcher, null while it has not joined. A start or
     * stop counted for an earlier joining carries another, and an exact count this joining started from holds it
     * already. A count that is not exact started from the app being in the foreground, which holds no stop under way.
     */
    @Volatile
    internal var lifecycleRegistration: Any? = null

    /** Adds the screens already started when this instance joined the lifecycle dispatcher. */
    internal fun seedActivityCount(startedScreens: Int) {
        activityCount.addAndGet(startedScreens)
    }

    /*
     * The lifecycle reports the dispatcher passes on. Each one runs under the instance's lock and only while the
     * instance is initialised, so a report never reaches an instance in the middle of its teardown or after it.
     */

    /** Hears that [screen] started; [registration] is the joining the dispatcher counted the start for. */
    internal fun dispatchScreenStarted(screen: AppScreen?, registration: Any? = lifecycleRegistration) = synchronized(lock) {
        if (!sdkIsInitialised || registration !== lifecycleRegistration) {
            return@synchronized
        }
        if (L.logEnabled()) {
            L.d("[Countly] onActivityStarted, ${screen?.shortName}")
        }
        onStartInternal(screen)
    }

    internal fun dispatchScreenResumed(screen: AppScreen) = synchronized(lock) {
        if (!sdkIsInitialised) {
            return@synchronized
        }
        if (L.logEnabled()) {
            L.d("[Countly] onActivityResumed, ${screen.shortName}")
        }
        for (module in modules) {
            module.callbackOnActivityResumed(screen)
        }
    }

    /**
     * Hears that [screen] stopped; [registration] is the joining the dispatcher counted the stop for. A stop counted for
     * an earlier joining is left out only of an exact count, which started from the dispatcher's and holds it already.
     * A count that is not exact can not tell whose stop that is, and takes it as the last screen's: left out, the
     * foreground would never end. When it is the stop of a screen that another one replaced already, the foreground
     * ends with that screen up, until the next screen starts.
     */
    internal fun dispatchScreenStopped(screen: AppScreen?, registration: Any? = lifecycleRegistration) = synchronized(lock) {
        if (!sdkIsInitialised || (startedScreenCountExact && registration !== lifecycleRegistration)) {
            return@synchronized
        }
        if (L.logEnabled()) {
            L.d("[Countly] onActivityStopped, ${screen?.shortName}")
        }
        onStopInternal()
        //a platform that names no screens reports only the count
        if (screen != null) {
            for (module in modules) {
                module.callbackOnActivityStopped(screen)
            }
        }
    }

    internal fun dispatchScreenDestroyed(screen: AppScreen) = synchronized(lock) {
        if (!sdkIsInitialised) {
            return@synchronized
        }
        if (L.logEnabled()) {
            L.d("[Countly] onActivityDestroyed, ${screen.shortName}")
        }
        for (module in modules) {
            module.onActivityDestroyed(screen)
        }
    }

    internal fun dispatchOrientationChanged(orientation: Int) = synchronized(lock) {
        if (!sdkIsInitialised) {
            return@synchronized
        }
        L.d("[Countly] ComponentCallbacks, onConfigurationChanged")
        onConfigurationChangedInternal(orientation)
    }

    /** The app's own report that [screen] started, taken while the platform does not report the lifecycle. */
    internal fun onStartFromApp(screen: AppScreen?) = synchronized(lock) {
        if (acceptsLifecycleCallFromApp("onStart")) {
            onStartInternal(screen)
        }
    }

    /** The app's own report that a screen stopped, taken while the platform does not report the lifecycle. */
    internal fun onStopFromApp() = synchronized(lock) {
        if (acceptsLifecycleCallFromApp("onStop")) {
            onStopInternal()
        }
    }

    /** The app's own report that the orientation changed, taken while the platform does not report the lifecycle. */
    internal fun onConfigurationChangedFromApp(orientation: Int) = synchronized(lock) {
        if (acceptsLifecycleCallFromApp("onConfigurationChanged")) {
            onConfigurationChangedInternal(orientation)
        }
    }

    /** Whether the app's own lifecycle call [caller] is taken: after init, and only when the platform reports none. */
    private fun acceptsLifecycleCallFromApp(caller: String): Boolean {
        if (!isInitialized()) {
            L.w("init must be called before $caller")
            L.trackLogCode("w101")
            return false
        }

        if (lifecycleObservedAutomatically) {
            L.w("Manual calls to '$caller' will be ignored since the application class ir provided. SDK will handle these callbacks automatically")
            L.trackLogCode("w740")
            return false
        }
        return true
    }

    /** Counts the start of [screen] and tells every module, with the count after it. Called under [lock]. */
    private fun onStartInternal(screen: AppScreen?) {
        if (L.logEnabled()) {
            val screenName = screen?.shortName ?: "NULL ACTIVITY PROVIDED"
            L.d("Countly onStartInternal called, name:[$screenName], [${activityCount.value}] -> [${activityCount.value + 1}] activities now open")
        }

        val startedCount = activityCount.incrementAndGet()
        if (startedCount == 1) {
            //the first screen to start fetches the behavior settings when they are due
            moduleConfiguration?.fetchIfTimeIsUpForFetchingServerConfig()

            //read once into a local: a teardown on another thread nulls the module fields
            val sessionsModule = moduleSessions
            //the app comes to the foreground, so with automatic session tracking a session begins
            if (sessionsModule != null && sessionsModule.automaticSessionTrackingEnabled()) {
                sessionsModule.beginSessionInternal()
            }
        }

        deviceInfo?.inForeground()

        for (module in modules) {
            module.onActivityStarted(screen, startedCount)
        }

        calledAtLeastOnceOnStart = true
    }

    /** Counts a stop and tells every module, with the count after it; a stop with nothing started is ignored. Called under [lock]. */
    private fun onStopInternal() {
        L.d("Countly onStopInternal called, [${activityCount.value}] -> [${activityCount.value - 1}] activities now open")

        val startedCount = activityCount.decrementAndGet()
        if (startedCount < 0) {
            activityCount.incrementAndGet()
            L.e("must call onStart before onStop")
            return
        }

        //read once into a local: a teardown on another thread nulls the module fields
        val sessionsModule = moduleSessions
        if (startedCount == 0 && sessionsModule != null && sessionsModule.sessionEndsWithTheForeground()) {
            //the last screen stopped, so with automatic session tracking the session ends, sending the queued events
            sessionsModule.endSessionInternal()
        }

        //a screen stops only after the one replacing it started, so the app leaves the foreground with the last one
        if (startedCount == 0) {
            deviceInfo?.inBackground()
        }

        for (module in modules) {
            module.onActivityStopped(startedCount)
        }

        if (startedCount == 0) {
            //the app itself is in the background now, not just moving between screens
            L.onAppEnteredBackground()
        }
    }

    /** Tells every module that the orientation changed to [orientation]. Called under [lock]. */
    private fun onConfigurationChangedInternal(orientation: Int) {
        L.i("Calling [onConfigurationChangedInternal]")

        for (module in modules) {
            module.onConfigurationChanged(orientation)
        }
    }

    /**
     * Writes what this instance holds only in memory to its storage, as the process ends. Sends nothing, and takes no
     * lock of the instance: the thread ending the process may hold it.
     */
    internal fun saveForExit() {
        val store = countlyStore
        if (store == null || !isInitialized()) {
            return
        }

        try {
            store.flush()
        } catch (t: Throwable) {
            L.w("[Countly] saveForExit, failed to write the state to storage, [$t]")
        }
    }

    /** Applies settings that changed in the behavior settings to the instance and tells every module. */
    internal fun onSdkConfigurationChanged(config: CountlyConfig) = synchronized(lock) {
        L.i("[Countly] onSdkConfigurationChanged")

        if (this.config == null) {
            L.e("[Countly] onSdkConfigurationChanged, config is null")
            return@synchronized
        }

        //halt clears the configuration module, and a server response can arrive after it
        val configurationModule = moduleConfiguration
        if (configurationModule == null) {
            L.d("[Countly] onSdkConfigurationChanged, this instance was torn down before the response arrived, ignoring it")
            return@synchronized
        }

        //Read the settings this instance resolved, not the config: the config may be shared with another instance
        setLoggingEnabled(configurationModule.currentVLoggingEnabled)

        startTimer(configurationModule.currentVSessionUpdateTimerDelay?.toLong() ?: TIMER_DELAY_IN_SECONDS)

        configurationModule.currentVMaxRequestQueueSize = max(configurationModule.currentVMaxRequestQueueSize, 1)
        countlyStore?.setLimits(configurationModule.currentVMaxRequestQueueSize)

        configurationModule.currentVDropAgeHours = max(configurationModule.currentVDropAgeHours, 0)
        //also 0, which turns the store's age limit off when the settings stop carrying one or carry 0
        countlyStore?.setRequestAgeLimit(configurationModule.currentVDropAgeHours)

        configurationModule.currentVEventQueueSizeThreshold?.let {
            val threshold = max(it, 1)
            configurationModule.currentVEventQueueSizeThreshold = threshold
            EVENT_QUEUE_SIZE_THRESHOLD = threshold
        }

        //this instance's own limits, which ModuleConfiguration has just resolved
        sdkInternalLimits.clampToMinimums()

        for (module in modules) {
            module.onSdkConfigurationChanged(config)
        }

        //after the modules, so the consent module has applied a changed consent requirement
        L.releaseConsentedLogLines()
    }

    /**
     * Stops the instance and erases what it stored, its device ID included, so that the next init starts as a new
     * user. A request already on its way is still sent.
     */
    public fun halt() {
        if (isDetachedHandle("halt")) {
            return
        }
        tearDown(clearStoredData = true)
    }

    /**
     * Stops the instance and keeps what it stored: the next init sends the requests that are still queued. A
     * request already on its way is still sent, with the requests queued behind it; in explicit storage mode those
     * wait for the next init.
     */
    public fun stop() {
        if (isDetachedHandle("stop")) {
            return
        }
        tearDown(clearStoredData = false)
    }

    /** Whether this is a handle that [removeInstance] took out of the registry; logs an error when it is. */
    private fun isDetachedHandle(caller: String): Boolean {
        if (wasRegistered && registeredInstance(instanceName) !== this) {
            L.e("[Countly] $caller, this handle for instance [$instanceName] was removed from the registry and is ignored. Obtain a fresh handle with Countly.instance(name).")
            return true
        }
        return false
    }

    /**
     * Stops the open views, ends the running session, saves the user profile, then writes the explicit storage mode
     * caches, before a teardown that keeps the stored data.
     */
    private fun flushInFlightStateBeforeTeardown() {
        //Views FIRST. Stopping a view records its duration into the EVENT queue, and ending the session is
        //what drains that queue into the request queue (ModuleSessions.endSessionInternal calls
        //sendEventsIfNeeded). Ending the session first would leave every view-end event stranded in the event
        //queue with nothing left to flush it.
        try {
            val viewsModule = moduleViews
            if (viewsModule != null) {
                L.d("[Countly] tearDown, stopping open views so their durations are recorded")
                viewsModule.stopAllViewsInternal(null)
            }
        } catch (t: Throwable) {
            L.w("[Countly] tearDown, failed to stop the open views, [$t]")
        }

        try {
            val sessionsModule = moduleSessions
            if (sessionsModule != null && sessionsModule.sessionIsRunning()) {
                L.d("[Countly] tearDown, ending the open session so it is not left open")
                //the consent-checking variant, so a teardown never sends what the app did not agree to
                sessionsModule.endSessionInternal()
            }
        } catch (t: Throwable) {
            L.w("[Countly] tearDown, failed to end the open session, [$t]")
        }

        try {
            //endSessionInternal already saves the profile when a session was running; this covers the case where none
            //was. saveInternal is a no-op when there is nothing pending.
            val userProfileModule = moduleUserProfile
            if (userProfileModule != null) {
                L.d("[Countly] tearDown, saving pending user profile changes")
                userProfileModule.saveInternal()
            }
        } catch (t: Throwable) {
            L.w("[Countly] tearDown, failed to save the pending user profile changes, [$t]")
        }

        try {
            //nothing can ask for the caches to be written after this teardown, as the accessors need init; this runs
            //last so the caches hold everything queued above
            val store = countlyStore
            if (store != null && config?.explicitStorageModeEnabled == true) {
                L.d("[Countly] tearDown, writing the explicit-storage-mode caches to persistence")
                store.esWriteCacheToStorage(null)
            }
        } catch (t: Throwable) {
            L.w("[Countly] tearDown, failed to persist the explicit storage mode caches, [$t]")
        }
    }

    /**
     * In explicit storage mode, writes the caches of [store] once its torn down instance's processor has ended, unless
     * another instance uses the storage: the request sent after the teardown wrote the caches is gone from storage too.
     */
    private fun writeCachesAfterTheLastRequest(store: CountlyStore?) {
        try {
            store?.esWriteCacheToStorageWhenUnused()
        } catch (t: Throwable) {
            L.w("[Countly] tearDown, failed to persist the explicit storage mode caches after the last request, [$t]")
        }
    }

    private fun tearDown(clearStoredData: Boolean) = synchronized(lock) {
        //lifecycle reports from now on no longer reach this instance, and the dispatcher no longer holds it
        CountlyLifecycleDispatcher.deregister(this)

        L.i("Halting Countly!" + if (clearStoredData) " Stored data will be cleared." else " Stored data is kept.")

        if (clearStoredData) {
            //nothing of the previous run is kept, the token included; the push provider hands it over again
            lastRegistrationCallToken = null
            lastRegistrationCallDeviceId = null
            lastRegistrationCallTimeMs = null
        }

        if (!clearStoredData) {
            flushInFlightStateBeforeTeardown()
        }

        sdkIsInitialised = false
        initializedState.value = false

        timerJob?.let {
            L.i("[Countly] tearDown, stopping the global timer")
            it.cancel()
        }
        timerJob = null

        //cleared after the module halts, so a late response can not refill it
        val store = countlyStore
        val clearStore = clearStoredData && store != null

        store?.endUse()
        connectionQueue?.let { queue ->
            //in explicit storage mode a late processor's removals reach storage only when it has ended, so it stops after
            //the request on its way, and the next init sends the rest
            if (config?.explicitStorageModeEnabled == true) {
                queue.stopProcessor()
            }
            queue.tearDown()
            val release = connectionQueueRelease
            queue.releaseWhenProcessorEnds {
                if (!clearStoredData) {
                    writeCachesAfterTheLastRequest(store)
                }
                release?.invoke()
            }
        }
        connectionQueue = null
        connectionQueueRelease = null
        requestQueueProvider = null
        healthTracker = null

        activityCount.value = 0
        calledAtLeastOnceOnStart = false

        for (module in modules) {
            //one module failing must not leave the instance half torn down, unable to start again
            try {
                module.halt()
            } catch (t: Throwable) {
                L.e("[Countly] tearDown, halting [${module::class.simpleName}] failed, continuing the teardown, [$t]")
            }
        }
        modules = emptyList()

        if (clearStore) {
            store.erase()
        }

        L.haltLogGathering()
        //the log keeps what is counted from now on for the health check of the next init
        L.setHealthChecker(null)

        moduleConsent = null
        moduleDeviceId = null
        moduleCrash = null
        moduleEvents = null
        moduleUserProfile = null
        moduleViews = null
        moduleRatings = null
        moduleSessions = null
        moduleRemoteConfig = null
        moduleAPM = null
        moduleLocation = null
        moduleFeedback = null
        moduleAttribution = null
        moduleRequestQueue = null
        moduleConfiguration = null
        moduleHealthCheck = null
        moduleConnectionTest = null

        scope.cancel()

        //detached last, so that the app's listener hears how the teardown went
        L.SetListener(null)

        // Reset configuration values that may have been changed during runtime
        loggingForcedOffForProduction = false
        EVENT_QUEUE_SIZE_THRESHOLD = EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT
        COUNTLY_SDK_VERSION_STRING = SDK_VERSION
        COUNTLY_SDK_NAME = SDK_NAME
    }

    /** Tells every module that the device ID changed, [withoutMerge] or with a merge. */
    internal fun notifyDeviceIdChange(withoutMerge: Boolean) = synchronized(lock) {
        L.d("Notifying modules that device ID changed")

        for (module in modules) {
            module.deviceIdChanged(withoutMerge)
        }

        //a merge moves the token on the server; without one the new user has none until it is sent again
        if (withoutMerge) {
            resendLastPushToken("the device ID changed without merge")
        }
    }

    /**
     * The URL of the server this instance sends to, with the certificate pins its requests are checked against, if
     * it has any: what the platform's code reads from that server is checked against the same pins.
     *
     * @return null when the SDK is not initialized
     */
    internal fun serverUrlAndPins(): Pair<String, CertificatePins?>? = synchronized(lock) {
        connectionQueue?.let { queue -> queue.baseInfoProvider.getServerURL() to certificatePins }
    }

    /**
     * Records the action taken on the push message [messageId]: [buttonIndex] is 0 for the notification itself and
     * counts its buttons from 1, and [platform] names where it was shown. The event needs push consent.
     *
     * @return false when the SDK is not initialized, so that the caller can keep the action for the next init
     */
    internal fun recordPushAction(messageId: String, buttonIndex: Any, platform: String): Boolean = synchronized(lock) {
        if (!isInitialized()) {
            return@synchronized false
        }
        moduleEvents!!.recordPushAction(messageId, buttonIndex, platform)
        true
    }

    /** The push token this instance registered last, with the server or on its way there; null when it has none. */
    internal var lastRegistrationCallToken: PushToken? = null
        private set

    /** The device ID [lastRegistrationCallToken] was registered for: the same token for another user is a registration of its own. */
    private var lastRegistrationCallDeviceId: String? = null

    /**
     * When [lastRegistrationCallToken] was registered, as [UtilsTime.monotonicTimeMs] read then; null when the next
     * registration of the same token goes through whenever it comes.
     */
    private var lastRegistrationCallTimeMs: Long? = null

    /**
     * Registers the push [token] with the server for the current user. The platform's push code calls it when the push
     * provider hands a token over, which can be before init or after a halt: the token is ignored then, and without
     * push consent. The same token for the same user is registered once in [PUSH_TOKEN_DEBOUNCE_MS].
     */
    internal fun onRegistrationId(token: PushToken): Unit = synchronized(lock) {
        val consent = moduleConsent
        val queue = connectionQueue
        if (!isInitialized() || consent == null || queue == null) {
            L.w("[onRegistrationId] Calling this before the SDK is initialized.")
            L.trackLogCode("w101")
            return@synchronized
        }

        if (!consent.getConsent(CountlyFeatureNames.push)) {
            return@synchronized
        }

        //debouncing the call, per device ID: the same token sent for a new user is a new registration
        val deviceId = moduleDeviceId?.getDeviceId()
        val currentTimeMs = UtilsTime.monotonicTimeMs()
        val timeDelta = lastRegistrationCallTimeMs?.let { currentTimeMs - it }

        if (token == lastRegistrationCallToken && deviceId == lastRegistrationCallDeviceId && timeDelta != null && timeDelta < PUSH_TOKEN_DEBOUNCE_MS) {
            // if the values match and we are trying to resend them withing the debounce duration, ignore them
            L.w("[onRegistrationId] Calling this with the same values within the debounce interval. elapsedT:[$timeDelta] ms")
            return@synchronized
        }

        lastRegistrationCallTimeMs = currentTimeMs
        lastRegistrationCallToken = token
        lastRegistrationCallDeviceId = deviceId

        queue.tokenSession(token)
    }

    /**
     * Lets the next registration of the token through the debounce. Removing the push consent makes the server drop
     * the token, so giving it again has to send the token even when that happens within the debounce interval.
     */
    internal fun resetPushTokenDebounce() = synchronized(lock) {
        lastRegistrationCallTimeMs = null
    }

    /**
     * Sends the push token this instance last sent once more, under the device ID it has now. The server keeps a
     * token on the user that sent it last, so this moves the token to a new user after a device ID change without
     * merge, and replaces a token request that a teardown dropped before it reached the queue.
     *
     * @param reason why the token is sent again, for the log
     */
    internal fun resendLastPushToken(reason: String): Unit = synchronized(lock) {
        val token = lastRegistrationCallToken ?: return@synchronized

        L.d("[Countly] resendLastPushToken, $reason")
        lastRegistrationCallTimeMs = null
        onRegistrationId(token)
    }

    /** Starts the global timer again with a period of [timerDelaySeconds], at least one second. */
    private fun startTimer(timerDelaySeconds: Long) {
        timerJob?.cancel()

        //minimum delay of 1 second
        timerPeriodMs = max(timerDelaySeconds, 1) * 1000
        timerJob = scope.launchFixedDelay(timerPeriodMs, timerPeriodMs, L, "[Countly] onTimer, a tick failed, the timer goes on") { onTimer() }
    }

    /** The global timer's tick: sends the queued events, the gathered log lines while in the foreground, and the stored requests. */
    internal fun onTimer() = synchronized(lock) {
        L.v("[onTimer] Calling heartbeat")

        if (isInitialized()) {
            val sessionsModule = moduleSessions
            if (sessionsModule != null) {
                if (activityCount.value > 0 && sessionsModule.automaticSessionTrackingEnabled()) {
                    //if we have automatic session control and we are in the foreground, record an update
                    sessionsModule.updateSessionInternal()
                } else if (!sessionsModule.automaticSessionTrackingEnabled() && sessionsModule.manualSessionControlHybridModeEnabled && sessionsModule.sessionIsRunning()) {
                    //with manual session control in hybrid mode the SDK sends the updates of the session the app runs
                    sessionsModule.updateSessionInternal()
                }
            }

            //on every timer tick we collect all events and attempt to send requests
            moduleRequestQueue?.sendEventsIfNeeded(true)

            //on every timer tick we save the user profile if it was changed
            moduleUserProfile?.saveInternal()

            healthTracker?.saveState()

            //partial batches go out on foreground ticks, and on every tick where nothing restricts the app's work while
            //it is not in front; the platform's lifecycle covers screens the SDK does not see
            if (lifecycleAtLeastStarted() || !backgroundWorkIsRestricted) {
                L.flushGatheredLogs()
            }

            requestQueueProvider?.tick()
        }
    }

    /** Turns console logging on or off; it stays off in production builds when the config asks for that. */
    public fun setLoggingEnabled(enableLogging: Boolean) {
        if (enableLogging && loggingForcedOffForProduction) {
            //logging is suppressed for production builds, keep console output off
            this.enableLogging = false
            L.setLoggingEnabled(false)
            return
        }

        this.enableLogging = enableLogging
        L.setLoggingEnabled(enableLogging)
        L.d("Enabling logging")
    }

    private fun shouldForceLoggingOffForProduction(config: CountlyConfig): Boolean {
        if (!config.disableSDKLoggingInProduction) {
            return false
        }

        //without a context we can not tell the build type, so do not force anything off
        val context = config.platformContext ?: return false
        val productionBuild = isProductionBuild(context)
        if (productionBuild == null) {
            L.w("[Init] disableSDKLoggingInProduction is ignored, the build type of this app can not be told")
            return false
        }
        return productionBuild
    }

    /** Whether console logging is on. */
    public fun isLoggingEnabled(): Boolean = enableLogging

    /** Adds [customHeaderValues] to the header fields of every request sent from now on, see [ModuleRequestQueue.RequestQueue.addCustomNetworkRequestHeaders]. */
    internal fun addCustomNetworkRequestHeaders(customHeaderValues: Map<String, String>?) = synchronized(lock) {
        if (!isInitialized()) {
            L.w("[addCustomNetworkRequestHeaders] SDK must be initialised before calling this method")
            L.trackLogCode("w101")
            return@synchronized
        }

        if (customHeaderValues.isNullOrEmpty()) {
            L.d("[addCustomNetworkRequestHeaders] Provided map was null or empty, ignoring")
            return@synchronized
        }

        val headers = requestHeaderCustomValues ?: HashMap<String, String>().also { requestHeaderCustomValues = it }

        var added = 0
        var overridden = 0

        for ((key, value) in customHeaderValues) {
            if (key.isEmpty()) {
                continue // skip invalid entries
            }

            if (headers.containsKey(key)) {
                overridden++
            } else {
                added++
            }

            headers[key] = value
        }

        connectionQueue?.setRequestHeaderCustomValues(HashMap(headers))
        L.i("[addCustomNetworkRequestHeaders] Added:$added Overridden:$overridden TotalNow:${headers.size}")
    }

    /**
     * The consent the app's user gave, by feature.
     *
     * @throws IllegalStateException before [init]
     */
    public fun consent(): ModuleConsent.Consent {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing consent")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing consent")
        }

        return moduleConsent!!.consentInterface!!
    }

    /**
     * The sessions, for manual session control: beginning, updating and ending them, and whether one is running.
     *
     * @throws IllegalStateException before [init]
     */
    public fun sessions(): ModuleSessions.Sessions {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing sessions")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing sessions")
        }

        return moduleSessions!!.sessionInterface
    }

    /**
     * The remote config: downloading, reading and clearing its values, the A/B tests of their keys, and the calls
     * meant for testing A/B test experiments.
     *
     * @throws IllegalStateException before [init]
     */
    public fun remoteConfig(): ModuleRemoteConfig.RemoteConfig {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing remote config")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing remote config")
        }

        return moduleRemoteConfig!!.remoteConfigInterface!!
    }

    /**
     * Performance monitoring: custom traces, network request traces, and the moment the app finished loading for the
     * app start time.
     *
     * @throws IllegalStateException before [init]
     */
    public fun apm(): ModuleAPM.Apm {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing apm")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing apm")
        }

        return moduleAPM!!.apmInterface
    }

    /**
     * The user's location: setting it, sent with the first session or on its own, and disabling it.
     *
     * @throws IllegalStateException before [init]
     */
    public fun location(): ModuleLocation.Location {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing location")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing location")
        }

        return moduleLocation!!.locationInterface
    }

    /**
     * The user's attribution: the campaign that brought them, and their advertising IDs.
     *
     * @throws IllegalStateException before [init]
     */
    public fun attribution(): ModuleAttribution.Attribution {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing attribution")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing attribution")
        }

        return moduleAttribution!!.attributionInterface
    }

    /**
     * The feedback widgets the app shows with its own interface: their list, their data and their results.
     *
     * @throws IllegalStateException before [init]
     */
    public fun feedback(): ModuleFeedback.Feedback {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing feedback")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing feedback")
        }

        return moduleFeedback!!.feedbackInterface!!
    }

    /**
     * The rating widgets the app shows with its own interface: recording their results.
     *
     * @throws IllegalStateException before [init]
     */
    public fun ratings(): ModuleRatings.Ratings {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing ratings")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing ratings")
        }

        return moduleRatings!!.ratingsInterface
    }

    /**
     * The events: custom events, past events and timed events.
     *
     * @throws IllegalStateException before [init]
     */
    public fun events(): ModuleEvents.Events {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing events")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing events")
        }

        return moduleEvents!!.eventsInterface
    }

    /**
     * The crashes: handled and unhandled exceptions, and the breadcrumbs a crash report carries.
     *
     * @throws IllegalStateException before [init]
     */
    public fun crashes(): ModuleCrash.Crashes {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing crashes")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing crashes")
        }

        return moduleCrash!!.crashesInterface
    }

    /**
     * The user profile: the user's predefined and custom properties and the changes to custom properties, sent with
     * the next save.
     *
     * @throws IllegalStateException before [init]
     */
    public fun userProfile(): ModuleUserProfile.UserProfile {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing user profile")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing user profile")
        }

        return moduleUserProfile!!.userProfileInterface!!
    }

    /**
     * The views: views started and stopped by name or ID, paused and resumed, and their segmentation.
     *
     * @throws IllegalStateException before [init]
     */
    public fun views(): ModuleViews.Views {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing views")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing views")
        }

        return moduleViews!!.viewsInterface
    }

    /**
     * The request queue: what is sent, where to, and how the stored requests are kept.
     *
     * @throws IllegalStateException before [init]
     */
    public fun requestQueue(): ModuleRequestQueue.RequestQueue {
        if (!isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before accessing request queue")
            L.trackLogCode("w101")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing request queue")
        }

        return moduleRequestQueue!!.requestQueueInterface!!
    }

    /**
     * The device ID and its type.
     *
     * @throws IllegalStateException before [init]
     */
    public fun deviceId(): ModuleDeviceId.DeviceId {
        if (!isInitialized()) {
            L.e("Countly.sharedInstance().init must be called before accessing deviceId")
            throw IllegalStateException("Countly.sharedInstance().init must be called before accessing deviceId")
        }

        return moduleDeviceId!!.deviceIdInterface!!
    }

    /** The shared instance, the instances registered by name, and their shared constants. */
    public companion object {
        internal const val TAG = "Countly"

        /** The name the shared instance is registered under. */
        public const val DEFAULT_NAME: String = "[CLY]_default_instance"

        internal const val EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT = 100
        internal const val TIMER_DELAY_IN_SECONDS = 60L

        /** How long the same push token for the same user is not registered again. */
        internal const val PUSH_TOKEN_DEBOUNCE_MS = 60_000L

        /**
         * Hears the push consent of the default instance, at its init and at each change. The platform's push code
         * sets it, to hand over the token it holds once there is consent.
         */
        @Volatile
        internal var pushConsentListener: ((consent: Boolean) -> Unit)? = null

        // see https://support.count.ly/hc/en-us/articles/360037753291-SDK-development-guide#01H821RTQ7AZ6J858BHP4883ZC
        internal const val maxKeyLengthDefault = 128
        internal const val maxValueSizeDefault = 256
        internal const val maxSegmentationValuesDefault = 100
        internal const val maxBreadcrumbCountDefault = 100
        internal const val maxStackTraceLinesPerThreadDefault = 30

        /**
         * When this class was loaded, as a unix timestamp in milliseconds: the time the app start is measured from
         * where the platform cannot tell when the app's process started. Read from the system clock, which the
         * SDK's own time source does not replace.
         */
        internal val applicationStart: Long = Clock.System.now().toEpochMilliseconds()

        private val registryLock = SynchronizedObject()

        /** The registered instances by name. */
        private val instances = HashMap<String, Countly>()

        /**
         * What the stores over each storage share, by the storage's location, or, for a storage a test gave, by storage
         * namespace and that storage: kept for every instance that ever used it.
         */
        private val sharedStoreStates = HashMap<Pair<String, KeyValueStorage?>, SharedStoreState>()

        private fun registryKey(name: String?): String = if (name.isNullOrEmpty()) DEFAULT_NAME else name

        private fun registeredInstance(key: String): Countly? = synchronized(registryLock) { instances[key] }

        private fun sharedStoreState(storageIdentity: Pair<String, KeyValueStorage?>): SharedStoreState =
            synchronized(registryLock) { sharedStoreStates.getOrPut(storageIdentity) { SharedStoreState() } }

        /** The shared instance, registered under [DEFAULT_NAME]. */
        public fun sharedInstance(): Countly = instance(DEFAULT_NAME)

        /**
         * The instance registered under [name], created on first use; the shared instance for a null or empty
         * name. Each named instance keeps its own storage, device ID and request queue. The dumps of native crashes
         * are the process's and not an instance's, so the shared instance reports them and a named one leaves them.
         */
        public fun instance(name: String?): Countly {
            val key = registryKey(name)
            return synchronized(registryLock) {
                instances.getOrPut(key) {
                    Countly().apply {
                        instanceName = key
                        //named instances log under their own tag, so their console output can be told apart
                        if (key != DEFAULT_NAME) {
                            L.tag = "$TAG-$key"
                        }
                        wasRegistered = true
                    }
                }
            }
        }

        /** The instance registered under [name], or null when there is none; the shared instance for a null or empty name. */
        public fun getInstance(name: String?): Countly? = registeredInstance(registryKey(name))

        /** The names of the registered instances. */
        public fun listInstances(): List<String> = synchronized(registryLock) { instances.keys.toList() }

        /** Writes what every initialised instance holds only in memory to its storage, as the process ends. */
        internal fun saveAllForExit() {
            val all = synchronized(registryLock) { instances.values.toList() }
            for (instance in all) {
                instance.saveForExit()
            }
        }

        /** Halts every registered instance, erasing what each stored. */
        public fun haltAllInstances() {
            val all = synchronized(registryLock) { instances.values.toList() }
            for (instance in all) {
                //a process-wide reset halts as many instances as it can
                try {
                    instance.tearDown(clearStoredData = true)
                } catch (t: Throwable) {
                    instance.L.e("[Countly] haltAllInstances, failed to halt an instance, continuing with the rest, [$t]")
                }
            }
        }

        /**
         * Stops the instance registered under [name] and takes it out of the registry; what it stored is kept. The
         * shared instance can not be removed.
         */
        public fun removeInstance(name: String?) {
            val key = registryKey(name)
            if (key == DEFAULT_NAME) {
                logThroughAnyInstance("[Countly] removeInstance, the default (shared) instance can not be removed; use halt() to reset it. Ignoring.", warning = true)
                return
            }

            //removed before it stops, so that instance(name) hands out a fresh object rather than this one
            val removed = synchronized(registryLock) { instances.remove(key) }
            if (removed == null) {
                logThroughAnyInstance("[Countly] removeInstance, no instance registered under [$key], nothing to remove", warning = false)
                return
            }

            //stopped, not halted: deregistering an instance keeps what it recorded but has not sent yet
            removed.L.i("[Countly] removeInstance, stopping and deregistering instance [$key], stored data is kept")
            removed.tearDown(clearStoredData = false)
        }

        /**
         * Logs a registry message through the shared instance when it logs, else through the first registered instance
         * that does, without creating the shared instance.
         */
        private fun logThroughAnyInstance(message: String, warning: Boolean) {
            val registered = synchronized(registryLock) { listOfNotNull(instances[DEFAULT_NAME]) + instances.values }
            val logger = registered.firstOrNull { it.L.logEnabled() }?.L ?: return
            if (warning) {
                logger.w(message)
            } else {
                logger.d(message)
            }
        }
    }
}
