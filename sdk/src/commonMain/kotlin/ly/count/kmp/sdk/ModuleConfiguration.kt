// The SDK behavior settings an instance runs with. Each value comes from the developer's config unless the settings
// carry it: the settings the server answers the settings request with, the ones it sent before, which are stored, or
// else the ones given at init through setSDKBehaviorSettings. The settings are fetched at init, every update interval,
// and on the first screen start once the interval has passed. They are validated, their supported part is stored,
// each value is resolved onto this instance (never onto the shared config), and the instance hears when a value
// changes. The settings answer also says whether the server reads compressed request bodies.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.math.max

internal class ModuleConfiguration(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config), ConfigurationProvider {
    /** The config the instance was initialised with; read for the values no setting overrides. */
    private val clyConfig: CountlyConfig = config

    /** The settings in use as a whole: the version, the timestamp, the inner settings and the other supported top level keys. */
    var latestRetrievedConfigurationFull: JSONObject? = null

    /** The inner settings object of [latestRetrievedConfigurationFull]. */
    var latestRetrievedConfiguration: JSONObject? = null

    // FLAGS
    var currentVTracking = true
    var currentVNetworking = true
    var currentVSessionTracking = true
    var currentVViewTracking = true
    var currentVCustomEventTracking = true
    var currentVCrashReporting = true

    // the automatic tracking flags start from the developer's config and the settings override them; they decide
    // whether automatic session, view and crash tracking runs
    var currentVAutomaticSessionTracking = true
    var currentVAutomaticViewTracking = false
    var currentVAutomaticCrashReporting = false
    var currentVLocationTracking = true
    var currentVBackoffMechanism = true

    // PROPERTIES
    var currentVBOMAcceptedTimeoutSeconds = bomAcceptedTimeoutSecondsDefault
    var currentVBOMRQPercentage = bomRQPercentageDefault
    var currentVBOMRequestAge = bomRequestAgeDefault // in hours
    var currentVBOMDuration = bomDurationDefault // in seconds
    var currentVUserPropertyCacheLimit = userPropertyCacheLimitDefault

    // FILTERS
    val currentVEventFilterList = ConfigurationProvider.FilterList<Set<String>>(emptySet(), false)
    val currentVUserPropertyFilterList = ConfigurationProvider.FilterList<Set<String>>(emptySet(), false)
    val currentVSegmentationFilterList = ConfigurationProvider.FilterList<Set<String>>(emptySet(), false)
    val currentVEventSegmentationFilterList = ConfigurationProvider.FilterList<Map<String, Set<String>>>(emptyMap(), false)

    // Settings resolved per instance, so that a config shared by several instances does not carry one instance's
    // settings into another. The instance and the modules read these, not the config.
    var currentVMaxRequestQueueSize: Int = config.maxRequestQueueSize
    var currentVEventQueueSizeThreshold: Int? = config.eventQueueSizeThreshold
    var currentVLoggingEnabled: Boolean = config.loggingEnabled
    var currentVSessionUpdateTimerDelay: Int? = config.sessionUpdateTimerDelay
    var currentVDropAgeHours: Int = config.dropAgeHours
    var currentVRequiresConsent: Boolean = config.shouldRequireConsent

    // SERVER CONFIGURATION PARAMS
    var serverConfigUpdateInterval: Int = serverConfigUpdateIntervalDefault // in hours

    /** The interval the refresh timer runs with, in hours. */
    var currentServerConfigUpdateInterval: Int = serverConfigUpdateIntervalDefault
    var lastServerConfigFetchTimestamp: Long = -1
    private val serverConfigRequestsDisabled: Boolean = config.sdkBehaviorSettingsRequestsDisabled
    private val immediateRequestGenerator: ImmediateRequestGenerator = config.immediateRequestGenerator!!

    /** Fetches the settings again every [currentServerConfigUpdateInterval] hours. */
    val serverConfigUpdateTimer: CountlyTimer = CountlyTimer(cly.scope)

    // REQUEST COMPRESSION
    private val requestCompressionEnabled: Boolean = config.requestCompressionEnabled

    /** The server URL whose latest settings answer said that it reads compressed bodies, null when none did. */
    @Volatile
    var gzipAcceptingServerUrl: String? = null
        private set

    /** True from a refused compressed request until the next settings answer that says the server reads them. */
    private val compressionBlocked = atomic(false)

    val requestCompressionBlocked: Boolean
        get() = compressionBlocked.value

    init {
        L.v("[ModuleConfiguration] Initialising")
        //published before anything is resolved: a change found below reaches Countly.onSdkConfigurationChanged,
        //which reads this instance's resolved settings through the instance
        cly.moduleConfiguration = this
        config.configProvider = this
        configProvider = this

        config.countlyStore?.setConfigurationProvider(this)

        currentVBackoffMechanism = config.backOffMechanismEnabled
        currentVAutomaticSessionTracking = !config.manualSessionControlEnabled
        currentVAutomaticViewTracking = DEVELOPER_AUTOMATIC_VIEW_TRACKING
        currentVAutomaticCrashReporting = DEVELOPER_AUTOMATIC_CRASH_REPORTING

        //load the previously saved configuration
        loadConfigFromStorage(config.sdkBehaviorSettings)

        //update the config variables according to the new state
        updateConfigVariables(config)
    }

    override fun initFinished(config: CountlyConfig) {
        //once the SDK has loaded, init fetching the server config
        L.d("[ModuleConfiguration] initFinished")
        if (!serverConfigRequestsDisabled) {
            fetchConfigFromServer(config)
            //the stored settings were resolved before this module could hear of a changed interval
            currentServerConfigUpdateInterval = serverConfigUpdateInterval
            startServerConfigUpdateTimer()
        }
    }

    override fun halt() {
        serverConfigUpdateTimer.stopTimer(L)
    }

    override fun onSdkConfigurationChanged(config: CountlyConfig) {
        if (currentServerConfigUpdateInterval != serverConfigUpdateInterval) {
            currentServerConfigUpdateInterval = serverConfigUpdateInterval
            startServerConfigUpdateTimer()
        }
    }

    private fun startServerConfigUpdateTimer() {
        //the period is in seconds and the initial delay in milliseconds
        val intervalSeconds = currentServerConfigUpdateInterval.toLong() * 60 * 60
        serverConfigUpdateTimer.startTimer(intervalSeconds, intervalSeconds * 1000, L) {
            fetchConfigFromServer(clyConfig)
        }
    }

    /**
     * Reads the stored settings, or the settings given at init when none are stored, and stores their supported part.
     * Settings that can not be read are dropped with an e503.
     */
    fun loadConfigFromStorage(sdkBehaviorSettings: String?) {
        var sConfig = storageProvider.getServerConfig()

        if (sConfig.isNullOrEmpty() && !sdkBehaviorSettings.isNullOrEmpty()) {
            sConfig = sdkBehaviorSettings
        }

        L.v("[ModuleConfiguration] loadConfigFromStorage, [$sConfig]")

        if (sConfig.isNullOrEmpty()) {
            L.d("[ModuleConfiguration] loadStoredConfig, no configs persistently stored")
            return
        }

        try {
            val full = JSONObject(sConfig)
            latestRetrievedConfigurationFull = full
            latestRetrievedConfiguration = full.getJSONObject(keyRConfig)
            L.d("[ModuleConfiguration] loadStoredConfig, stored config loaded [$sConfig]")
            saveAndStoreDownloadedConfig(full)
        } catch (e: JSONException) {
            L.e("[ModuleConfiguration] loadStoredConfig, the stored behavior settings can not be read and are dropped, $e")
            healthTracker.recordLogCode("e503")

            latestRetrievedConfigurationFull = null
            latestRetrievedConfiguration = null
        }
    }

    /**
     * Resolves one setting: the settings' value when they carry a usable one, otherwise [fallbackValue], the
     * developer's value or the SDK default. So a setting the server stops sending, or sends unusable, does not keep
     * its last server value. A changed value is added to [sb].
     *
     * @param read gives the settings' raw value as the setting's type, null when it is of another type
     * @param validator decides whether the settings' value is usable, null accepts any value of the type
     */
    private fun <T : Any> extractValue(
        key: String,
        sb: StringBuilder,
        currentValue: T?,
        fallbackValue: T,
        read: (Any) -> T?,
        validator: ConfigurationValueValidator<T>?,
    ): T {
        var resolvedValue = fallbackValue
        var fromConfiguration = false

        val configuration = latestRetrievedConfiguration
        if (configuration != null && configuration.has(key)) {
            val rawValue = configuration.get(key)
            val extractedValue = read(rawValue)
            if (extractedValue == null) {
                L.w("[ModuleConfiguration] updateConfigs, failed to load '$key', the value [$rawValue] is of another type")
                healthTracker.recordLogCode("w121")
            } else if (validator != null && !validator.validate(extractedValue)) {
                L.w("[ModuleConfiguration] updateConfigs, value for '$key' is not valid according to the validator, value: [$extractedValue]")
                healthTracker.recordLogCode("w121")
            } else {
                resolvedValue = extractedValue
                fromConfiguration = true
            }
        }

        //an unset value that resolves to the developer's value or the default is what the SDK already uses, not a change
        if (currentValue == null && !fromConfiguration) {
            return resolvedValue
        }

        if (resolvedValue != currentValue) {
            sb.append(key).append(":[").append(resolvedValue).append("], ")
        }

        return resolvedValue
    }

    private fun extractBoolean(key: String, sb: StringBuilder, currentValue: Boolean, fallbackValue: Boolean): Boolean =
        extractValue(key, sb, currentValue, fallbackValue, { it as? Boolean }, null)

    private fun extractInt(key: String, sb: StringBuilder, currentValue: Int?, fallbackValue: Int, validator: ConfigurationValueValidator<Int>): Int =
        extractValue(key, sb, currentValue, fallbackValue, { it as? Int }, validator)

    /** Resolves every setting from the settings in use and tells the instance when any of them changed. */
    private fun updateConfigVariables(clyConfig: CountlyConfig) {
        L.v("[ModuleConfiguration] updateConfigVariables")

        val configuration = latestRetrievedConfiguration ?: return

        val sb = StringBuilder()

        //A setting the settings do not carry goes back to the developer's value in clyConfig, which the SDK never
        //writes resolved values onto, or to the SDK default when no CountlyConfig option sets it
        currentVNetworking = extractBoolean(keyRNetworking, sb, currentVNetworking, true)
        currentVTracking = extractBoolean(keyRTracking, sb, currentVTracking, true)
        currentVSessionTracking = extractBoolean(keyRSessionTracking, sb, currentVSessionTracking, true)
        currentVCrashReporting = extractBoolean(keyRCrashReporting, sb, currentVCrashReporting, true)
        currentVAutomaticSessionTracking = extractBoolean(keyRAutomaticSessionTracking, sb, currentVAutomaticSessionTracking, !clyConfig.manualSessionControlEnabled)
        currentVAutomaticViewTracking = extractBoolean(keyRAutomaticViewTracking, sb, currentVAutomaticViewTracking, DEVELOPER_AUTOMATIC_VIEW_TRACKING)
        currentVAutomaticCrashReporting = extractBoolean(keyRAutomaticCrashReporting, sb, currentVAutomaticCrashReporting, DEVELOPER_AUTOMATIC_CRASH_REPORTING)
        currentVViewTracking = extractBoolean(keyRViewTracking, sb, currentVViewTracking, true)
        currentVCustomEventTracking = extractBoolean(keyRCustomEventTracking, sb, currentVCustomEventTracking, true)
        currentVLocationTracking = extractBoolean(keyRLocationTracking, sb, currentVLocationTracking, true)
        serverConfigUpdateInterval = extractInt(keyRServerConfigUpdateInterval, sb, serverConfigUpdateInterval, serverConfigUpdateIntervalDefault) { it > 0 }
        currentVBackoffMechanism = extractBoolean(keyRBackoffMechanism, sb, currentVBackoffMechanism, clyConfig.backOffMechanismEnabled)
        currentVBOMAcceptedTimeoutSeconds = extractInt(keyRBOMAcceptedTimeout, sb, currentVBOMAcceptedTimeoutSeconds, bomAcceptedTimeoutSecondsDefault) { it > 0 }
        currentVBOMRQPercentage = extractValue(keyRBOMRQPercentage, sb, currentVBOMRQPercentage, bomRQPercentageDefault, { it as? Double }) { it > 0.0 && it < 1.0 }
        currentVBOMRequestAge = extractInt(keyRBOMRequestAge, sb, currentVBOMRequestAge, bomRequestAgeDefault) { it > 0 }
        currentVBOMDuration = extractInt(keyRBOMDuration, sb, currentVBOMDuration, bomDurationDefault) { it > 0 }
        currentVUserPropertyCacheLimit = extractInt(keyRUserPropertyCacheLimit, sb, currentVUserPropertyCacheLimit, userPropertyCacheLimitDefault) { it > 0 }

        //The fallbacks carry the minimums Countly.onSdkConfigurationChanged applies, so a developer value below one is
        //not a change on every resolve
        currentVMaxRequestQueueSize = extractInt(keyRReqQueueSize, sb, currentVMaxRequestQueueSize, max(clyConfig.maxRequestQueueSize, 1)) { it > 0 }
        currentVEventQueueSizeThreshold = extractInt(
            keyREventQueueSize,
            sb,
            currentVEventQueueSizeThreshold,
            developerValueOr(clyConfig.eventQueueSizeThreshold, 1, Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT),
        ) { it > 0 }
        currentVLoggingEnabled = extractBoolean(keyRLogging, sb, currentVLoggingEnabled, clyConfig.loggingEnabled)
        currentVSessionUpdateTimerDelay = extractInt(
            keyRSessionUpdateInterval,
            sb,
            currentVSessionUpdateTimerDelay,
            clyConfig.sessionUpdateTimerDelay ?: Countly.TIMER_DELAY_IN_SECONDS.toInt(),
        ) { it > 0 }

        //The internal limits are resolved onto this instance's limits, not onto the shared config: they are read on
        //every event, view, crash and user property, and a config may be shared by another instance. A limit the
        //settings do not carry goes back to the developer's limit, which init has raised to the minimum or filled
        //with the default.
        val limits = _cly.sdkInternalLimits
        val developerLimits = clyConfig.sdkInternalLimits
        limits.maxKeyLength = extractInt(keyRLimitKeyLength, sb, limits.maxKeyLength, developerValueOr(developerLimits.maxKeyLength, 1, Countly.maxKeyLengthDefault)) { it > 0 }
        limits.maxValueSize = extractInt(keyRLimitValueSize, sb, limits.maxValueSize, developerValueOr(developerLimits.maxValueSize, 1, Countly.maxValueSizeDefault)) { it > 0 }
        limits.maxSegmentationValues = extractInt(
            keyRLimitSegValues,
            sb,
            limits.maxSegmentationValues,
            developerValueOr(developerLimits.maxSegmentationValues, 1, Countly.maxSegmentationValuesDefault),
        ) { it > 0 }
        limits.maxBreadcrumbCount = extractInt(
            keyRLimitBreadcrumb,
            sb,
            limits.maxBreadcrumbCount,
            developerValueOr(developerLimits.maxBreadcrumbCount, 1, Countly.maxBreadcrumbCountDefault),
        ) { it > 0 }
        limits.maxStackTraceLinesPerThread = extractInt(
            keyRLimitTraceLine,
            sb,
            limits.maxStackTraceLinesPerThread,
            developerValueOr(developerLimits.maxStackTraceLinesPerThread, 1, Countly.maxStackTraceLinesPerThreadDefault),
        ) { it > 0 }
        limits.maxStackTraceLineLength = extractInt(
            keyRLimitTraceLength,
            sb,
            limits.maxStackTraceLineLength,
            developerValueOr(developerLimits.maxStackTraceLineLength, 1, Countly.maxStackTraceLineLengthDefault),
        ) { it > 0 }
        currentVRequiresConsent = extractBoolean(keyRConsentRequired, sb, currentVRequiresConsent, clyConfig.shouldRequireConsent)
        currentVDropAgeHours = extractInt(keyRDropOldRequestTime, sb, currentVDropAgeHours, max(clyConfig.dropAgeHours, 0)) { it >= 0 }

        updateListingFilters(configuration)

        notifyIfConfigurationChanged(sb, clyConfig)
    }

    /** Tells the instance, and through it every module, that settings changed, if anything changed at all. */
    private fun notifyIfConfigurationChanged(changedValues: StringBuilder, clyConfig: CountlyConfig) {
        val updatedValues = changedValues.toString()
        if (updatedValues.isNotEmpty()) {
            L.i("[ModuleConfiguration] updateConfigVariables, SDK configuration has changed, notifying the SDK, new values: [$updatedValues]")
            _cly.onSdkConfigurationChanged(clyConfig)
        }
    }

    /** Reads each listing filter from [configuration]: its blacklist when it has one, else its whitelist, else no filter. */
    private fun updateListingFilters(configuration: JSONObject) {
        L.d("[ModuleConfiguration] updateListingFilters, current listing filters before updating: \n" + describeListingFilters())

        updateFilter(currentVEventFilterList, configuration.optJSONArray(keyREventBlacklist), configuration.optJSONArray(keyREventWhitelist))
        updateFilter(currentVUserPropertyFilterList, configuration.optJSONArray(keyRUserPropertyBlacklist), configuration.optJSONArray(keyRUserPropertyWhitelist))
        updateFilter(currentVSegmentationFilterList, configuration.optJSONArray(keyRSegmentationBlacklist), configuration.optJSONArray(keyRSegmentationWhitelist))

        val eventSegmentationBlacklist = configuration.optJSONObject(keyREventSegmentationBlacklist)
        val eventSegmentationWhitelist = configuration.optJSONObject(keyREventSegmentationWhitelist)
        if (eventSegmentationBlacklist != null) {
            currentVEventSegmentationFilterList.filterList = extractFilterMap(eventSegmentationBlacklist)
            currentVEventSegmentationFilterList.isWhitelist = false
        } else if (eventSegmentationWhitelist != null) {
            currentVEventSegmentationFilterList.filterList = extractFilterMap(eventSegmentationWhitelist)
            currentVEventSegmentationFilterList.isWhitelist = true
        } else {
            currentVEventSegmentationFilterList.filterList = emptyMap()
            currentVEventSegmentationFilterList.isWhitelist = false
        }

        L.d("[ModuleConfiguration] updateListingFilters, current listing filters after updating: \n" + describeListingFilters())
    }

    private fun describeListingFilters(): String =
        "Event Filter List: " + currentVEventFilterList.filterList + ", isWhitelist: " + currentVEventFilterList.isWhitelist + "\n" +
            "User Property Filter List: " + currentVUserPropertyFilterList.filterList + ", isWhitelist: " + currentVUserPropertyFilterList.isWhitelist + "\n" +
            "Segmentation Filter List: " + currentVSegmentationFilterList.filterList + ", isWhitelist: " + currentVSegmentationFilterList.isWhitelist + "\n" +
            "Event Segmentation Filter List: " + currentVEventSegmentationFilterList.filterList + ", isWhitelist: " + currentVEventSegmentationFilterList.isWhitelist

    /** Sets [filter] to [blacklist] when there is one, else to [whitelist], else turns it off: an empty blacklist lets everything through. */
    private fun updateFilter(filter: ConfigurationProvider.FilterList<Set<String>>, blacklist: JSONArray?, whitelist: JSONArray?) {
        if (blacklist != null) {
            filter.filterList = extractFilterSet(blacklist)
            filter.isWhitelist = false
        } else if (whitelist != null) {
            filter.filterList = extractFilterSet(whitelist)
            filter.isWhitelist = true
        } else {
            filter.filterList = emptySet()
            filter.isWhitelist = false
        }
    }

    /** The names in [jsonArray]; a null entry names nothing and is skipped. */
    private fun extractFilterSet(jsonArray: JSONArray): Set<String> {
        val names = LinkedHashSet<String>()
        for (i in 0 until jsonArray.length()) {
            if (!jsonArray.isNull(i)) {
                names.add(jsonArray.optString(i))
            }
        }
        return names
    }

    /** The names in each array of [jsonObject], by the event key; a key whose value is not an array is skipped. */
    private fun extractFilterMap(jsonObject: JSONObject): Map<String, Set<String>> {
        val filters = LinkedHashMap<String, Set<String>>()
        for (key in jsonObject.keys()) {
            jsonObject.optJSONArray(key)?.let { filters[key] = extractFilterSet(it) }
        }
        return filters
    }

    /**
     * Requires 'v', 't' and an object 'c', and removes the inner keys the SDK does not support or whose values it can
     * not use. The top level keys are not checked here: the unsupported ones are left out when the settings are stored.
     */
    fun validateServerConfig(config: JSONObject): Boolean {
        val newInner = config.optJSONObject(keyRConfig)

        L.v("[ModuleConfiguration] validateServerConfig")
        if (!config.has(keyRVersion)) {
            L.w("[ModuleConfiguration] validateServerConfig, Retrieved configuration does not has a 'version' field. Config will be ignored.")
            return false
        } else if (!config.has(keyRTimestamp)) {
            L.w("[ModuleConfiguration] validateServerConfig, Retrieved configuration does not has a 'timestamp' field. Config will be ignored.")
            return false
        } else if (!config.has(keyRConfig)) {
            L.w("[ModuleConfiguration] validateServerConfig, Retrieved configuration does not has a 'configuration' field. Config will be ignored.")
            return false
        } else if (newInner == null) {
            L.d("[ModuleConfiguration] validateServerConfig, Config rejected: inner 'c' is not an object.")
            return false
        }

        removeUnsupportedKeys(newInner)
        return true
    }

    /** Removes unknown keys quietly, and keys whose value is of the wrong type or out of range with a w121 each. */
    private fun removeUnsupportedKeys(newInner: JSONObject) {
        for (key in newInner.keys().asSequence().toList()) {
            val value = newInner.opt(key)

            val isValid = when (key) {
                keyRNetworking, keyRTracking, keyRSessionTracking, keyRCrashReporting, keyRAutomaticSessionTracking,
                keyRAutomaticViewTracking, keyRAutomaticCrashReporting, keyRViewTracking, keyRCustomEventTracking,
                keyRLocationTracking, keyREnterContentZone, keyRRefreshContentZone, keyRBackoffMechanism, keyRLogging,
                keyRConsentRequired,
                -> value is Boolean

                keyRServerConfigUpdateInterval, keyRBOMAcceptedTimeout, keyRBOMRequestAge, keyRBOMDuration,
                keyRReqQueueSize, keyREventQueueSize, keyRSessionUpdateInterval, keyRLimitKeyLength, keyRLimitValueSize,
                keyRLimitSegValues, keyRLimitBreadcrumb, keyRLimitTraceLine, keyRLimitTraceLength,
                keyRUserPropertyCacheLimit,
                -> value is Int && value > 0

                keyRDropOldRequestTime -> value is Int && value >= 0

                keyRContentZoneInterval -> value is Int && value >= 16

                keyRBOMRQPercentage -> value is Double && value > 0.0 && value < 1.0

                keyREventBlacklist, keyRSegmentationBlacklist, keyRUserPropertyBlacklist, keyREventWhitelist,
                keyRSegmentationWhitelist, keyRUserPropertyWhitelist, keyRJourneyTriggerEvents, keyRJourneyTriggerViews,
                -> value is JSONArray

                keyREventSegmentationBlacklist, keyREventSegmentationWhitelist -> value is JSONObject

                else -> {
                    L.d("[ModuleConfiguration] removeUnsupportedKeys, Unknown key: [$key], removing it. value: [$value]")
                    newInner.remove(key)
                    continue
                }
            }

            if (!isValid) {
                L.w("[ModuleConfiguration] removeUnsupportedKeys, Invalid value for key: [$key], removing it. value: [$value]")
                healthTracker.recordLogCode("w121")
                newInner.remove(key)
            }
        }
    }

    /**
     * Takes [config] as the settings in use when it is valid, and stores it: its inner settings without null values,
     * and of the top level keys only the supported ones. Invalid settings are dropped with a w121.
     */
    fun saveAndStoreDownloadedConfig(config: JSONObject) {
        L.v("[ModuleConfiguration] saveAndStoreDownloadedConfig")
        val validConfig = validateServerConfig(config)
        val newInner = config.optJSONObject(keyRConfig)
        if (!validConfig || newInner == null) {
            L.w("[ModuleConfiguration] saveAndStoreDownloadedConfig, Retrieved configuration is not valid, ignoring it.")
            healthTracker.recordLogCode("w121")
            latestRetrievedConfigurationFull = null
            latestRetrievedConfiguration = null
            return
        }

        //Each valid configuration replaces the stored one as a whole, so a setting the server no longer sends is gone
        //from it and goes back to its developer value when the settings are resolved
        val replacementInner = JSONObject()
        for (key in newInner.keys()) {
            val value = newInner.opt(key)
            if (value != null && value != JSONObject.NULL) {
                replacementInner.put(key, value)
            }
        }

        //Only the supported top level keys are kept, and a key the new settings do not carry is not kept from the
        //previous ones
        val replacementFull = JSONObject()
        for (key in supportedTopLevelKeys) {
            if (key != keyRConfig && config.has(key)) {
                replacementFull.put(key, config.get(key))
            }
        }
        replacementFull.put(keyRConfig, replacementInner)

        //unsupported top level keys are dropped quietly, never stored
        val unsupportedTopLevelKeys = config.keys().asSequence().filter { it !in supportedTopLevelKeys }.toList()
        if (unsupportedTopLevelKeys.isNotEmpty()) {
            L.d("[ModuleConfiguration] saveAndStoreDownloadedConfig, ignoring unsupported top level keys: $unsupportedTopLevelKeys")
        }

        latestRetrievedConfigurationFull = replacementFull
        latestRetrievedConfiguration = replacementInner

        // Save updated config
        storageProvider.setServerConfig(replacementFull.toString())
    }

    /**
     * Asks the server for the settings, unless the settings requests are disabled or the device ID is temporary. The
     * request goes out even with networking off, so that the server can turn networking on again. The answer is
     * applied and stored when it is valid and the app key and server URL are still the ones it was asked with.
     *
     * The answer looks like:
     * {
     * "v":1,
     * "t":1681808287464,
     * "c":{
     * "tracking":false,
     * "networking":false,
     * "rqs":1001
     * },
     * "gzip":true
     * }
     */
    fun fetchConfigFromServer(config: CountlyConfig) {
        L.v("[ModuleConfiguration] fetchConfigFromServer")
        if (serverConfigRequestsDisabled) {
            L.v("[ModuleConfiguration] fetchConfigFromServer, fetch config from the server is aborted, server config requests are disabled")
            return
        }

        if (deviceIdProvider.isTemporaryIdEnabled()) {
            //temporary id mode enabled, abort
            L.d("[ModuleConfiguration] fetchConfigFromServer, fetch config from the server is aborted, temporary device ID mode is set")
            return
        }

        lastServerConfigFetchTimestamp = UtilsTime.currentTimestampMs()
        val requestData = requestQueueProvider.prepareServerConfigRequest() + (if (requestCompressionEnabled) requestKeyGzip else "")
        val cp = requestQueueProvider.createConnectionProcessor()
        val requestedForAppKey = baseInfoProvider.getAppKey()
        val requestedFromServerUrl = baseInfoProvider.getServerURL()

        immediateRequestGenerator.CreateImmediateRequestMaker().doWork(requestData, "/o/sdk", cp, false, true, { checkResponse ->
            onServerConfigAnswer(checkResponse, config, requestedForAppKey, requestedFromServerUrl)
        }, L)
    }

    /** Applies and stores the settings [checkResponse] answers a request asked with [requestedForAppKey] and [requestedFromServerUrl]. */
    private fun onServerConfigAnswer(checkResponse: JSONObject?, config: CountlyConfig, requestedForAppKey: String, requestedFromServerUrl: String) {
        if (checkResponse == null) {
            L.d("[ModuleConfiguration] Not possible to retrieve configuration data. Probably due to lack of connection to the server")
            return
        }

        if (requestedForAppKey != baseInfoProvider.getAppKey() || requestedFromServerUrl != baseInfoProvider.getServerURL()) {
            L.d("[ModuleConfiguration] fetchConfigFromServer, the app key or the server URL changed since the request, its answer is ignored")
            return
        }

        L.d("[ModuleConfiguration] Retrieved configuration response: [$checkResponse]")

        //read only here, from a live response, and stripped before the config is cached
        val gzipAccepted = extractGzipFlag(checkResponse)
        if (requestCompressionEnabled) {
            gzipAcceptingServerUrl = if (gzipAccepted) requestedFromServerUrl else null
            if (gzipAccepted && compressionBlocked.compareAndSet(expect = true, update = false)) {
                L.i("[ModuleConfiguration] fetchConfigFromServer, a behavior settings answer says that the server reads compressed bodies, requests are compressed again")
            }
            L.d("[ModuleConfiguration] fetchConfigFromServer, the server " + (if (gzipAccepted) "reads" else "does not say it reads") + " compressed request bodies")
        }

        saveAndStoreDownloadedConfig(checkResponse)
        updateConfigVariables(config)
    }

    /** Fetches the settings when the update interval has passed since the last fetch; nothing before the first fetch. */
    fun fetchIfTimeIsUpForFetchingServerConfig() {
        if (serverConfigRequestsDisabled) {
            return
        }

        if (lastServerConfigFetchTimestamp > 0) {
            val currentTime = UtilsTime.currentTimestampMs()
            val timePassed = currentTime - lastServerConfigFetchTimestamp

            if (timePassed > currentServerConfigUpdateInterval.toLong() * 60 * 60 * 1000) {
                fetchConfigFromServer(clyConfig)
            }
        }
    }

    // configuration getters

    override fun getNetworkingEnabled(): Boolean = currentVNetworking

    override fun getTrackingEnabled(): Boolean = currentVTracking

    override fun getSessionTrackingEnabled(): Boolean = currentVSessionTracking

    override fun getViewTrackingEnabled(): Boolean = currentVViewTracking

    override fun getCustomEventTrackingEnabled(): Boolean = currentVCustomEventTracking

    override fun getCrashReportingEnabled(): Boolean = currentVCrashReporting

    override fun getAutomaticSessionTrackingEnabled(): Boolean = currentVAutomaticSessionTracking

    override fun getAutomaticViewTrackingEnabled(): Boolean = currentVAutomaticViewTracking

    override fun getAutomaticCrashReportingEnabled(): Boolean = currentVAutomaticCrashReporting

    override fun getLocationTrackingEnabled(): Boolean = currentVLocationTracking

    override fun getBOMEnabled(): Boolean = currentVBackoffMechanism

    override fun getRequestCompressionEnabled(): Boolean {
        val acceptingUrl = gzipAcceptingServerUrl
        return requestCompressionEnabled && !compressionBlocked.value && acceptingUrl != null && acceptingUrl == baseInfoProvider.getServerURL()
    }

    override fun blockRequestCompression() {
        if (compressionBlocked.compareAndSet(expect = false, update = true)) {
            L.i(
                "[ModuleConfiguration] blockRequestCompression, a compressed request was refused, requests are sent uncompressed until a behavior " +
                    "settings answer says that the server reads compressed bodies, or the SDK starts again",
            )
        }
    }

    override fun getBOMAcceptedTimeoutSeconds(): Int = currentVBOMAcceptedTimeoutSeconds

    override fun getBOMRQPercentage(): Double = currentVBOMRQPercentage

    override fun getBOMRequestAge(): Int = currentVBOMRequestAge

    override fun getBOMDuration(): Int = currentVBOMDuration

    override fun getRequestTimeoutDurationMillis(): Int = clyConfig.requestTimeoutDuration * 1000

    override fun getUserPropertyCacheLimit(): Int = currentVUserPropertyCacheLimit

    override fun getEventFilterList(): ConfigurationProvider.FilterList<Set<String>> = currentVEventFilterList

    override fun getUserPropertyFilterList(): ConfigurationProvider.FilterList<Set<String>> = currentVUserPropertyFilterList

    override fun getSegmentationFilterList(): ConfigurationProvider.FilterList<Set<String>> = currentVSegmentationFilterList

    override fun getEventSegmentationFilterList(): ConfigurationProvider.FilterList<Map<String, Set<String>>> = currentVEventSegmentationFilterList

    companion object {
        //config keys
        const val keyRTracking = "tracking"
        const val keyRNetworking = "networking"

        //request keys
        const val keyRTimestamp = "t"
        const val keyRVersion = "v"
        const val keyRConfig = "c"
        const val keyRReqQueueSize = "rqs"
        const val keyREventQueueSize = "eqs"
        const val keyRLogging = "log"
        const val keyRSessionUpdateInterval = "sui"
        const val keyRSessionTracking = "st"
        const val keyRViewTracking = "vt"
        const val keyRLocationTracking = "lt"
        const val keyRRefreshContentZone = "rcz"
        const val keyRLimitKeyLength = "lkl"
        const val keyRLimitValueSize = "lvs"
        const val keyRLimitSegValues = "lsv"
        const val keyRLimitBreadcrumb = "lbc"
        const val keyRLimitTraceLine = "ltlpt"
        const val keyRLimitTraceLength = "ltl"
        const val keyRCustomEventTracking = "cet"
        const val keyREnterContentZone = "ecz"
        const val keyRContentZoneInterval = "czi"
        const val keyRConsentRequired = "cr"
        const val keyRDropOldRequestTime = "dort"
        const val keyRCrashReporting = "crt"
        const val keyRAutomaticSessionTracking = "ast"
        const val keyRAutomaticViewTracking = "avt"
        const val keyRAutomaticCrashReporting = "acr"
        const val keyRServerConfigUpdateInterval = "scui"
        const val keyRBackoffMechanism = "bom"
        const val keyRBOMAcceptedTimeout = "bom_at"
        const val keyRBOMRQPercentage = "bom_rqp"
        const val keyRBOMRequestAge = "bom_ra"
        const val keyRBOMDuration = "bom_d"
        const val keyRUserPropertyCacheLimit = "upcl"
        const val keyREventBlacklist = "eb"
        const val keyRUserPropertyBlacklist = "upb"
        const val keyRSegmentationBlacklist = "sb"
        const val keyREventSegmentationBlacklist = "esb" // json
        const val keyREventWhitelist = "ew"
        const val keyRUserPropertyWhitelist = "upw"
        const val keyRSegmentationWhitelist = "sw"
        const val keyREventSegmentationWhitelist = "esw" // json
        const val keyRJourneyTriggerEvents = "jte"
        const val keyRJourneyTriggerViews = "jtv"
        const val keyRLogGathering = "lg" //top level key, a sibling of 'c', not a member of it
        const val keyRGzip = "gzip" //top level key, a sibling of 'c', read from a live response and never stored
        const val requestKeyGzip = "&gzip=1"
        const val keyRContentTriggers = "jt" //top level key, a sibling of 'c', the same for every user of the app, so stored with it

        /** The top level keys of the settings that this SDK supports. Anything else next to them is ignored. */
        val supportedTopLevelKeys: Set<String> = setOf(keyRVersion, keyRTimestamp, keyRConfig, keyRLogGathering, keyRContentTriggers)

        //defaults of the settings that no CountlyConfig option sets, a setting the server does not send goes back to these
        const val bomAcceptedTimeoutSecondsDefault = 10
        const val bomRQPercentageDefault = 0.5
        const val bomRequestAgeDefault = 24 // in hours
        const val bomDurationDefault = 60 // in seconds
        const val userPropertyCacheLimitDefault = 100
        const val serverConfigUpdateIntervalDefault = 4 // in hours

        //no CountlyConfig option turns automatic view tracking or automatic crash reporting on, so the developer's
        //value for both is off
        private const val DEVELOPER_AUTOMATIC_VIEW_TRACKING = false
        private const val DEVELOPER_AUTOMATIC_CRASH_REPORTING = false

        /**
         * Reads and removes the 'gzip' flag from a live answer, so it is never stored: only an answer that carries
         * true says the server reads compressed request bodies.
         *
         * @return true only when the answer had "gzip": true
         */
        fun extractGzipFlag(serverConfigResponse: JSONObject?): Boolean {
            if (serverConfigResponse == null || !serverConfigResponse.has(keyRGzip)) {
                return false
            }

            return serverConfigResponse.remove(keyRGzip) == true
        }

        /**
         * The value a setting goes back to when the settings do not carry it: the developer's value raised to
         * [minimum], or [defaultValue] when the developer set none.
         */
        private fun developerValueOr(developerValue: Int?, minimum: Int, defaultValue: Int): Int =
            if (developerValue == null) defaultValue else max(developerValue, minimum)
    }
}
