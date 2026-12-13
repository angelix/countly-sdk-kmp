// Performance monitoring: the custom traces the app times with their custom metrics, the network requests the app
// times or records, the app start time, and the time the app spends in the foreground and in the background. Each
// trace is checked against the internal limits and sent through the request queue, which checks the APM consent.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.synchronized
import ly.count.kmp.sdk.internal.json.jsonString
import kotlin.math.max

/** The performance monitoring module of an SDK instance; the app reaches it through [Apm]. */
public class ModuleAPM internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    //trace starts are on UtilsTime.monotonicTimeMs(); a trace is sent with its end timestamp minus its duration as start, so all three agree
    /** The custom traces that are running, by key. */
    internal val codeTraces: MutableMap<String, Long> = HashMap()

    /** The network traces that are running, by key and unique ID joined with '|'. */
    internal val networkTraces: MutableMap<String, Long> = HashMap()

    //used to determine app start time
    internal var hasFirstOnResumeHappened: Boolean = false

    internal var lastScreenSwitchTime: Long = -1 // UtilsTime.monotonicTimeMs() of when the app last changed from foreground to background

    /** The app's screens that are started, as this module counted them. */
    internal var activitiesOpen: Int = 0

    internal val useManualAppLoadedTrigger: Boolean = config.apm.appLoadedManualTrigger
    private val trackAppStartTime: Boolean = config.apm.trackAppStartTime

    /** The timestamp in milliseconds the app start is measured from. */
    internal val appStartTimestamp: Long
    internal val trackForegroundBackground: Boolean = config.apm.trackForegroundBackground

    internal var appStartRecorded: Boolean = false

    private val appStartRecord: AppStartRecord = config.appStartRecord

    /** Whether the process's app start was recorded before this instance was initialised. */
    private val appStartRecordedBeforeInit: Boolean = appStartRecord.isRecorded()

    /** Whether the app's launch is measured from its process start; a test gives its own answer. */
    internal var launchMeasured: () -> Boolean = ::appLaunchMeasuredFromProcessStart

    /** Whether the app gave the start of its app start, so that it is not measured from the process start. */
    private val appStartGiven: Boolean = config.apm.appStartTimestampOverride != null

    //interface for SDK users
    internal val apmInterface: Apm

    init {
        L.v("[ModuleAPM] Initialising")

        val appStartTimestampOverride = config.apm.appStartTimestampOverride
        if (appStartTimestampOverride != null) {
            //if there is a app start time override, use it
            appStartTimestamp = appStartTimestampOverride

            L.d("[ModuleAPM] Using app start timestamp override")
        } else {
            //otherwise use the time the app's process started
            appStartTimestamp = processStartTimestampMs() ?: Countly.applicationStart
        }

        if (useManualAppLoadedTrigger) {
            L.d("[ModuleAPM] Using manual app finished loading trigger for app start")
        }

        if (trackForegroundBackground) {
            L.d("[ModuleAPM] tracking foreground/background is enabled")
        }

        apmInterface = Apm()
    }

    internal fun startTraceInternal(traceKey: String?) {
        L.d("[ModuleAPM] Calling 'startTraceInternal' with key:[$traceKey]")

        if (traceKey.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid trace key")
            healthTracker.recordLogCode("w700")
            return
        }

        codeTraces[traceKey] = UtilsTime.monotonicTimeMs()
    }

    /** Ends the custom trace [traceKey] and sends it with [customMetrics], which this may change. */
    internal fun endTraceInternal(traceKey: String, customMetrics: MutableMap<String, Int?>) {
        //end time counting as fast as possible
        val endMonotonicMs = UtilsTime.monotonicTimeMs()
        val currentTimestamp = UtilsTime.currentTimestampMs()

        L.d("[ModuleAPM] Calling 'endTraceInternal' with key:[$traceKey]")

        val startMonotonicMs = codeTraces.remove(traceKey)
        if (startMonotonicMs == null) {
            L.w("[ModuleAPM] endTraceInternal, trying to end trace which was not started")
            healthTracker.recordLogCode("w700")
            return
        }

        val durationMs = endMonotonicMs - startMonotonicMs

        if (customMetrics.isNotEmpty()) {
            //custom metrics provided
            //remove reserved keys
            removeReservedInvalidKeys(customMetrics)
            UtilsInternalLimits.truncateSegmentationKeys(customMetrics, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleAPM] endTraceInternal")
            UtilsInternalLimits.truncateSegmentationValues(customMetrics, _cly.sdkInternalLimits.maxSegmentationValues!!, "[ModuleAPM] endTraceInternal", L)
        }

        val metricString = customMetricsToString(customMetrics)
        val truncatedTraceKey = UtilsInternalLimits.truncateKeyLength(traceKey, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleAPM] endTraceInternal")
        val modifiedTraceKey = validateAndModifyTraceKey(truncatedTraceKey)

        requestQueueProvider.sendAPMCustomTrace(modifiedTraceKey, durationMs, currentTimestamp - durationMs, currentTimestamp, metricString)
    }

    internal fun cancelTraceInternal(traceKey: String?) {
        L.d("[ModuleAPM] Calling 'cancelTraceInternal' with key:[$traceKey]")

        if (traceKey.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid trace key")
            healthTracker.recordLogCode("w700")
            return
        }

        if (!codeTraces.containsKey(traceKey)) {
            L.w("[ModuleAPM] no trace with key [$traceKey] found")
            healthTracker.recordLogCode("w700")
            return
        }

        codeTraces.remove(traceKey)
    }

    internal fun cancelAllTracesInternal() {
        L.d("[ModuleAPM] Calling 'cancelAllTracesInternal'")

        codeTraces.clear()
    }

    /**
     * Removes from [customMetrics] the keys the SDK reports itself, and the entries the server would not take: a
     * missing or empty key, a missing value, or a key longer than 32 characters. A key the server changes is kept
     * with a warning.
     */
    internal fun removeReservedInvalidKeys(customMetrics: MutableMap<String, Int?>?) {
        if (customMetrics == null) {
            return
        }

        //remove reserved keys
        for (rKey in reservedKeys) {
            customMetrics.remove(rKey)
        }

        val it = customMetrics.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            // a map from Java code can hold a null key
            val key: String? = entry.key
            val value = entry.value

            //remove invalid values
            if (key.isNullOrEmpty() || value == null) {
                it.remove()
                L.w("[ModuleAPM] custom metrics can't contain null or empty key/value")
                healthTracker.recordLogCode("w700")
                continue
            }

            //remove invalid keys
            //regex for valid keys serverside
            // /^[a-zA-Z][a-zA-Z0-9_]*$/
            if (key.length > 32) {
                //remove key longer than 32 characters
                it.remove()
                L.w("[ModuleAPM] custom metric key can't be longer than 32 characters, skipping entry, [$key]")
                healthTracker.recordLogCode("w700")
                continue
            }

            if (key[0] == '$') {
                L.w("[ModuleAPM] custom metric key can't start with '$', it will be removed server side, [$key]")
            }

            if (key.contains(".")) {
                L.w("[ModuleAPM] custom metric key can't contain '.', those will be removed server side, [$key]")
            }
        }
    }

    internal fun validateAndModifyTraceKey(traceKey: String): String {
        var modifiedKey = traceKey
        if (modifiedKey[0] == '$') {
            L.w("[ModuleAPM] validateAndModifyTraceKey, trace keys can't start with '$', it will be removed server side")
        }

        if (modifiedKey.length > 2048) {
            modifiedKey = modifiedKey.substring(0, 2047)

            L.w("[ModuleAPM] validateAndModifyTraceKey, trace keys can't be longer than 2048 characters, it will be trimmed down")
        }

        return modifiedKey
    }

    /**
     * Begin the tracking of a network request
     *
     * @param networkTraceKey key that identifies the network trace
     * @param uniqueId this is important in cases where multiple requests in parallel are done
     * for the same trace. This helps to distinguish them
     */
    internal fun startNetworkRequestInternal(networkTraceKey: String?, uniqueId: String?) {
        L.d("[ModuleAPM] Calling 'startNetworkRequestInternal' with key:[$networkTraceKey]")

        if (networkTraceKey.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid trace key")
            healthTracker.recordLogCode("w700")
            return
        }

        if (uniqueId.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid uniqueId")
            healthTracker.recordLogCode("w700")
            return
        }

        val internalTraceKey = "$networkTraceKey|$uniqueId"
        networkTraces[internalTraceKey] = UtilsTime.monotonicTimeMs()
    }

    /**
     * Mark that a network request has ended
     *
     * @param networkTraceKey key that identifies the network trace
     * @param uniqueId this is important in cases where multiple requests in parallel are done
     * for the same trace. This helps to distinguish them.
     * @param responseCode returned response code
     * @param requestPayloadSize sent request payload size in bytes
     * @param responsePayloadSize received response payload size in bytes
     */
    internal fun endNetworkRequestInternal(networkTraceKey: String?, uniqueId: String?, responseCode: Int, requestPayloadSize: Int, responsePayloadSize: Int) {
        //end time counting as fast as possible
        val endMonotonicMs = UtilsTime.monotonicTimeMs()
        val currentTimestamp = UtilsTime.currentTimestampMs()

        L.d("[ModuleAPM] Calling 'endNetworkRequestInternal' with key:[$networkTraceKey]")

        if (networkTraceKey.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid trace key")
            healthTracker.recordLogCode("w700")
            return
        }

        if (uniqueId.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid uniqueId")
            healthTracker.recordLogCode("w700")
            return
        }

        val internalTraceKey = "$networkTraceKey|$uniqueId"

        val startMonotonicMs = networkTraces.remove(internalTraceKey)
        if (startMonotonicMs == null) {
            L.w("[ModuleAPM] endNetworkRequestInternal, trying to end trace which was not started")
            healthTracker.recordLogCode("w700")
            return
        }

        val durationMs = endMonotonicMs - startMonotonicMs
        recordNetworkRequestInternal(networkTraceKey, responseCode, requestPayloadSize, responsePayloadSize, currentTimestamp - durationMs, currentTimestamp)
    }

    /**
     * Record network trace
     *
     * @param networkTraceKey key that identifies the network trace
     * @param responseCode returned response code
     * @param requestPayloadSize sent request payload size in bytes
     * @param responsePayloadSize received response payload size in bytes
     * @param startTimestamp timestamp in milliseconds of when the request was started
     * @param endTimestamp timestamp in milliseconds of when the request was ended
     */
    internal fun recordNetworkRequestInternal(
        networkTraceKey: String?,
        responseCode: Int,
        requestPayloadSize: Int,
        responsePayloadSize: Int,
        startTimestamp: Long,
        endTimestamp: Long,
    ) {
        L.v("[ModuleAPM] Calling 'recordNetworkRequestInternal' with key:[$networkTraceKey]")

        if (networkTraceKey.isNullOrEmpty()) {
            L.w("[ModuleAPM] Provided a invalid trace key, aborting request")
            healthTracker.recordLogCode("w700")
            return
        }

        var validResponseCode = responseCode
        if (!(responseCode >= 100 && responseCode < 600)) {
            L.w("[ModuleAPM] Invalid response code was provided, setting to '0'")
            healthTracker.recordLogCode("w700")
            validResponseCode = 0
        }

        var validRequestPayloadSize = requestPayloadSize
        if (requestPayloadSize < 0) {
            L.w("[ModuleAPM] Invalid request payload size was provided, setting to '0'")
            healthTracker.recordLogCode("w700")
            validRequestPayloadSize = 0
        }

        var validResponsePayloadSize = responsePayloadSize
        if (responsePayloadSize < 0) {
            L.w("[ModuleAPM] Invalid response payload size was provided, setting to '0'")
            healthTracker.recordLogCode("w700")
            validResponsePayloadSize = 0
        }

        var start = startTimestamp
        var end = endTimestamp
        if (start > end) {
            L.w("[ModuleAPM] End timestamp is smaller than start timestamp, switching values")
            healthTracker.recordLogCode("w700")

            start = endTimestamp
            end = startTimestamp
        }

        //validate trace key
        val truncatedTraceKey = UtilsInternalLimits.truncateKeyLength(networkTraceKey, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleAPM] recordNetworkRequestInternal")
        val modifiedTraceKey = validateAndModifyTraceKey(truncatedTraceKey)

        val responseTimeMs = end - start
        requestQueueProvider.sendAPMNetworkTrace(modifiedTraceKey, responseTimeMs, validResponseCode, validRequestPayloadSize, validResponsePayloadSize, start, end)
    }

    internal fun clearNetworkTraces() {
        L.v("[ModuleAPM] Calling 'clearNetworkTraces'")

        networkTraces.clear()
    }

    /**
     * Sends the app start, from [appStartTimestamp] to [appLoadedTimestamp], once, when app start tracking is enabled,
     * unless the process's app start was recorded before this instance was initialised: it would end at this
     * instance's first screen, or where its app says the app is loaded, instead of where the app's start ended.
     */
    internal fun recordAppStart(appLoadedTimestamp: Long) {
        if (!trackAppStartTime) {
            L.d("[ModuleAPM] Calling 'recordAppStart', call will be ignored due to app start tracking not being enabled")
            return
        }

        if (appStartRecordedBeforeInit) {
            L.d("[ModuleAPM] recordAppStart, the app start of the process was recorded before this instance was initialised, it is not recorded again")
            return
        }

        if (appStartRecorded) {
            L.w("[ModuleAPM] Calling 'recordAppStart', call will be ignored due to it already being registered before")
            return
        }

        //a line can be gathered for the server, so it names the times as the instance reports them
        L.d("[ModuleAPM] Calling 'recordAppStart' [${_cly.reportedTime.shifted(appLoadedTimestamp)}] [${_cly.reportedTime.shifted(appStartTimestamp)}]")

        val durationMs = appLoadedTimestamp - appStartTimestamp

        if (durationMs <= 0) {
            L.e("[ModuleAPM] Encountered negative app start duration:[$durationMs] dropping app start duration request")
            return
        }

        requestQueueProvider.sendAPMAppStart(durationMs, appStartTimestamp, appLoadedTimestamp)
        appStartRecorded = true
        appStartRecord.markRecorded()
    }

    /**
     * Records the app start that ends at [appLoadedTimestamp], the first screen's start, unless the process's app start
     * was recorded before this instance was initialised: measured from the process start, it would end at this
     * instance's first screen instead of the app's. Nor is it recorded from the process start of a launch that did not
     * begin with its process, or when the first screen came more than [longestLaunchFromProcessStartMs] after the
     * process started, as when the system started the process in the background and the user opened the app later.
     */
    private fun recordAutomaticAppStart(appLoadedTimestamp: Long) {
        if (!appStartGiven && !launchMeasured()) {
            L.d("[ModuleAPM] recordAutomaticAppStart, the app's launch did not begin with its process, as when the system prewarmed it, the app start is not recorded")
            return
        }

        if (!appStartGiven && appLoadedTimestamp - appStartTimestamp > longestLaunchFromProcessStartMs) {
            L.d("[ModuleAPM] recordAutomaticAppStart, the first screen started [${appLoadedTimestamp - appStartTimestamp}] ms after the process, as after a start in the background, the app start is not recorded")
            return
        }

        recordAppStart(appLoadedTimestamp)
    }

    internal fun calculateAppRunningTimes(previousCount: Int, newCount: Int) {
        val goingToBackground = previousCount == 1 && newCount == 0
        val goingToForeground = previousCount == 0 && newCount == 1

        L.v("[ModuleAPM] calculateAppRunningTimes, going toBG[$goingToBackground] going toFG[$goingToForeground] | [$previousCount][$newCount]")

        doForegroundBackgroundCalculations(goingToBackground, goingToForeground)
    }

    internal fun doForegroundBackgroundCalculations(goingToBackground: Boolean, goingToForeground: Boolean) {
        L.d("[ModuleAPM] Calling 'doForegroundBackgroundCalculations', [$goingToBackground] [$goingToForeground]")
        if (goingToBackground || goingToForeground) {
            val currentMonotonicMs = UtilsTime.monotonicTimeMs()

            if (lastScreenSwitchTime != -1L) {
                // if it was '-1' then it just started, todo might be a issue with halt where it is only reset on first screen change
                val durationMs = currentMonotonicMs - lastScreenSwitchTime
                val currentTimeMs = UtilsTime.currentTimestampMs()

                if (goingToForeground) {
                    // coming from a background mode to the foreground
                    requestQueueProvider.sendAPMScreenTime(false, durationMs, currentTimeMs - durationMs, currentTimeMs)
                } else if (goingToBackground) {
                    // going form the foreground to the background
                    requestQueueProvider.sendAPMScreenTime(true, durationMs, currentTimeMs - durationMs, currentTimeMs)
                }
            } else {
                L.d("[ModuleAPM] 'doForegroundBackgroundCalculations' last screen switch time was '-1', doing nothing")
            }

            lastScreenSwitchTime = currentMonotonicMs
        } else {
            L.d("[ModuleAPM] Calling 'doForegroundBackgroundCalculations', just changing screens, ignoring request")
            // changing screens normally
        }
    }

    override fun halt() {
        codeTraces.clear()
        networkTraces.clear()
    }

    /** Used for background / foreground time recording. */
    override fun callbackOnActivityResumed(screen: AppScreen) {
        L.d("[Apm] Calling 'callbackOnActivityResumed'")
    }

    override fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) {
        L.d("[Apm] Calling 'onActivityStarted', [$activitiesOpen] -> [${activitiesOpen + 1}]")

        val currentTimestamp = UtilsTime.clock.now().toEpochMilliseconds()

        if (trackForegroundBackground) {
            calculateAppRunningTimes(activitiesOpen, activitiesOpen + 1)
        }
        activitiesOpen++

        if (!hasFirstOnResumeHappened) {
            hasFirstOnResumeHappened = true
            if (!useManualAppLoadedTrigger) {
                recordAutomaticAppStart(currentTimestamp)
            }
        }
    }

    /**
     * Used for background / foreground time recording. Every stop of a screen the instance counted reaches it, on
     * the platforms that name their screens and on those that do not.
     */
    override fun onActivityStopped(updatedActivityCount: Int) {
        L.d("[Apm] Calling 'onActivityStopped', [$activitiesOpen] -> [${activitiesOpen - 1}]")

        if (trackForegroundBackground) {
            calculateAppRunningTimes(activitiesOpen, activitiesOpen - 1)
        }
        activitiesOpen--
    }

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) {
        if (consentChangeDelta.contains(Countly.CountlyFeatureNames.apm)) {
            if (!newConsent) {
                //in case APM consent is removed, clear custom and network traces
                clearNetworkTraces()
                cancelAllTracesInternal()
            }
        }
    }

    override fun initFinished(config: CountlyConfig) {
        if (_cly.lifecycleAtLeastStarted()) {
            L.d("[ModuleAPM] SDK detects that the app is in the foreground. Setting the activity counter to the started activities.")

            //the instance counted every started screen when the platform's lifecycle told it how many there are, so
            //the last of their stops is the one that takes the app to the background
            activitiesOpen = max(_cly.getActivityCount(), 1)
        }

        if (trackForegroundBackground && _cly.lifecycleAtLeastStarted()) {
            L.d("[ModuleAPM] SDK detects that the app is in the foreground. Starting to track foreground time")

            doForegroundBackgroundCalculations(goingToBackground = false, goingToForeground = true)
        }

        if (trackAppStartTime && !useManualAppLoadedTrigger && _cly.lifecycleAtLeastStarted()) {
            L.d("[ModuleAPM] SDK detects that the app is in the foreground. Recording automatic app start duration")
            val currentTimestamp = UtilsTime.clock.now().toEpochMilliseconds()
            //the app's first screen started before the init, so no later screen start ends the app start
            hasFirstOnResumeHappened = true
            recordAutomaticAppStart(currentTimestamp)
        }
    }

    /** Performance monitoring: custom traces, network request traces, and the moment the app finished loading. */
    public inner class Apm internal constructor() {
        /**
         * Start a trace of a action you want to track
         *
         * @param traceKey key by which this action is identified
         */
        public fun startTrace(traceKey: String?) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'startTrace' with key:[$traceKey]")
                if (!isLiveHandle("[Apm] startTrace")) {
                    return
                }

                startTraceInternal(traceKey)
            }
        }

        /**
         * End a trace of a action you want to track
         *
         * @param traceKey key by which this action is identified
         * @param customMetrics the metrics to send with the trace; the map is left as it is
         */
        public fun endTrace(traceKey: String?, customMetrics: Map<String, Int?>?) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'endTrace' with key:[$traceKey]")
                if (!isLiveHandle("[Apm] endTrace")) {
                    return
                }

                if (traceKey.isNullOrEmpty()) {
                    L.w("[Apm] Calling 'endTrace' with invalid traceKey")
                    healthTracker.recordLogCode("w700")
                    return
                }

                //the checks change the map, so they work on a copy of the app's
                val customMetricsInternal = LinkedHashMap<String, Int?>()
                if (customMetrics != null) {
                    customMetricsInternal.putAll(customMetrics)
                }

                endTraceInternal(traceKey, customMetricsInternal)
            }
        }

        /**
         * Cancel a trace of a action you started, without sending it
         *
         * @param traceKey key by which this action is identified
         */
        public fun cancelTrace(traceKey: String?) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'cancelTrace' with key:[$traceKey]")
                if (!isLiveHandle("[Apm] cancelTrace")) {
                    return
                }

                cancelTraceInternal(traceKey)
            }
        }

        /** Cancel every custom trace and network trace that is running, without sending them */
        public fun cancelAllTraces() {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'cancelAllTraces'")
                if (!isLiveHandle("[Apm] cancelAllTraces")) {
                    return
                }

                cancelAllTracesInternal()
                clearNetworkTraces()
            }
        }

        /**
         * Begin the tracking of a network request
         *
         * @param networkTraceKey key that identifies the network trace
         * @param uniqueId this is important in cases where multiple requests in parallel are done
         * for the same trace. This helps to distinguish them.
         */
        public fun startNetworkRequest(networkTraceKey: String?, uniqueId: String?) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'startNetworkRequest' with key:[$networkTraceKey], uniqueID:[$uniqueId]")
                if (!isLiveHandle("[Apm] startNetworkRequest")) {
                    return
                }

                startNetworkRequestInternal(networkTraceKey, uniqueId)
            }
        }

        /**
         * Mark that a network request has ended
         *
         * @param networkTraceKey key that identifies the network trace
         * @param uniqueId this is important in cases where multiple requests in parallel are done
         * for the same trace. This helps to distinguish them.
         * @param responseCode returned response code
         * @param requestPayloadSize sent request payload size in bytes
         * @param responsePayloadSize received response payload size in bytes
         */
        public fun endNetworkRequest(networkTraceKey: String?, uniqueId: String?, responseCode: Int, requestPayloadSize: Int, responsePayloadSize: Int) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'endNetworkRequest' with key:[$networkTraceKey], uniqueID:[$uniqueId]")
                if (!isLiveHandle("[Apm] endNetworkRequest")) {
                    return
                }

                endNetworkRequestInternal(networkTraceKey, uniqueId, responseCode, requestPayloadSize, responsePayloadSize)
            }
        }

        /**
         * Record a network request that has ended. The two timestamps are times of the device's clock: with a
         * timestamp offset set, they are sent moved back by the offset, as the SDK's own times are.
         *
         * @param networkTraceKey key that identifies the network trace
         * @param responseCode returned response code
         * @param requestPayloadSize sent request payload size in bytes
         * @param responsePayloadSize received response payload size in bytes
         * @param requestStartTimestampMs network request start timestamp in milliseconds
         * @param requestEndTimestampMs network request end timestamp in milliseconds
         */
        public fun recordNetworkTrace(
            networkTraceKey: String?,
            responseCode: Int,
            requestPayloadSize: Int,
            responsePayloadSize: Int,
            requestStartTimestampMs: Long,
            requestEndTimestampMs: Long,
        ) {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'recordNetworkTrace' with key:[$networkTraceKey]")
                if (!isLiveHandle("[Apm] recordNetworkTrace")) {
                    return
                }

                recordNetworkRequestInternal(networkTraceKey, responseCode, requestPayloadSize, responsePayloadSize, requestStartTimestampMs, requestEndTimestampMs)
            }
        }

        /**
         * Manually set that the app is loaded so that the app load duration can be recorded.
         * Should only be used if manual app loading trigger is enabled
         */
        public fun setAppIsLoaded() {
            synchronized(_cly.lock) {
                L.i("[Apm] Calling 'setAppIsLoaded'")
                if (!isLiveHandle("[Apm] setAppIsLoaded")) {
                    return
                }

                val timestamp = UtilsTime.clock.now().toEpochMilliseconds()

                if (!useManualAppLoadedTrigger) {
                    L.w("[Apm] trying to record that app has finished loading without enabling manual trigger")
                    return
                }

                recordAppStart(timestamp)
            }
        }
    }

    internal companion object {
        /**
         * The longest time from the process start to the first screen that counts as the app's launch. A longer one is
         * a process the system started in the background, for a push or a job, that the user opened later.
         */
        internal const val longestLaunchFromProcessStartMs = 60_000L

        /** The metric keys the SDK reports itself, which a custom metric cannot use. */
        internal val reservedKeys: Array<String> = arrayOf("response_time", "response_payload_size", "response_code", "request_payload_size", "duration", "slow_rendering_frames", "frozen_frames")

        /** [customMetrics] as the members the custom trace's "apm_metrics" object carries after its duration. */
        internal fun customMetricsToString(customMetrics: Map<String, Int?>): String {
            val ret = StringBuilder()

            for ((key, value) in customMetrics) {
                ret.append(",")
                ret.append(jsonString(key))
                ret.append(":")
                ret.append(value)
            }

            return ret.toString()
        }
    }
}

/**
 * Whether an app start was recorded in the app's process, by any instance. The automatic app start is measured from the
 * process start, so an instance initialised after one was recorded, as after a halt, records none.
 */
internal class AppStartRecord {
    private val recorded = atomic(false)

    fun isRecorded(): Boolean = recorded.value

    fun markRecorded() {
        recorded.value = true
    }

    companion object {
        /** The record of this process. */
        val process: AppStartRecord = AppStartRecord()
    }
}
