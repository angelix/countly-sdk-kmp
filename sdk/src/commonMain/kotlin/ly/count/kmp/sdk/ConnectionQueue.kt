// Queues the SDK's requests in the store, each with the parameters every request carries, and starts the
// processor that sends them to the Countly server one at a time, backing off when the server is slow.
// Also builds the requests the SDK sends outside the queue, keeps the callbacks waiting for queued
// requests, and runs the actions that wait for the queue to be sent.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ly.count.kmp.sdk.internal.json.jsonString
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

/**
 * The request queue of one SDK instance. Its processors run on [scope] and send on the route in force in [routes].
 * The instance sets every provider before it queues a request.
 */
internal class ConnectionQueue(private val scope: CoroutineScope, internal val routes: Routes) : RequestQueueProvider {
    internal var L: ModuleLog = ModuleLog()

    /** The time of the instance the queue belongs to, which stamps every request; the clock's until the instance sets its own. */
    internal var reportedTime: ReportedTime = ReportedTime()
    internal lateinit var storageProvider: StorageProvider
    internal lateinit var baseInfoProvider: BaseInfoProvider
    internal lateinit var configProvider: ConfigurationProvider
    internal lateinit var requestInfoProvider: RequestInfoProvider
    internal lateinit var consentProvider: ConsentProvider
    internal lateinit var deviceInfo: DeviceInfo
    internal lateinit var instanceStateProvider: InstanceStateProvider
    internal lateinit var healthTracker: HealthTracker
    private lateinit var deviceIdProvider: DeviceIdProvider

    @Volatile
    internal var pcc: PerformanceCounterCollector? = null

    /** The certificates whose public keys the instance pins its server to; its server URL must then start with "https". */
    internal var publicKeyPinCertificates: Array<String>? = null

    /** The certificates the instance pins its server to. */
    internal var certificatePinCertificates: Array<String>? = null

    @Volatile
    private var requestHeaderCustomValues: Map<String, String>? = null

    @Volatile
    private var metricOverride: Map<String, String?>? = null

    private val internalRequestCallbacks = RequestCallbacks()
    private val globalActionsLock = SynchronizedObject()
    private val internalGlobalRequestCallbackActions = mutableListOf<() -> Unit>()

    /** Guards [processorJob], so that two ticks never start two processors. */
    private val tickLock = SynchronizedObject()
    private var processorJob: Job? = null

    @Volatile
    private var backoffJob: Job? = null

    @Volatile
    private var backoff = false

    /** Guards [waitingTokenRequests], and decides between a token request that starts its wait and [tearDown]. */
    private val waitingTokenRequestsLock = SynchronizedObject()

    /** The push token requests that are waiting to be queued, see [tokenSession]. */
    private val waitingTokenRequests = mutableSetOf<Job>()

    /** Set once the owning instance tore this queue down; no processor starts on it after that. */
    @Volatile
    private var tornDown = false

    /** Whether this queue's processor has to stop before its next request, and which one runs, see [claimStorage]. */
    private val processorStop = ProcessorStopFlag()

    /** The processor of the queue this one took the storage over from, which this queue's first processor waits for. */
    @Volatile
    private var previousProcessor: Job? = null

    /** Whether this queue's processor has to stop before its next request. */
    internal val processorStopRequested: Boolean
        get() = processorStop.isSet

    init {
        // the global callback runs the registered actions when the request queue is found empty
        internalRequestCallbacks[InternalRequestCallback.GLOBAL_RC_CALLBACK] = object : InternalRequestCallback {
            override fun onRQFinished() {
                runInternalGlobalRequestCallbackActions()
            }
        }
    }

    internal fun setDeviceId(deviceIdProvider: DeviceIdProvider) {
        this.deviceIdProvider = deviceIdProvider
    }

    internal fun setRequestHeaderCustomValues(headerCustomValues: Map<String, String>?) {
        requestHeaderCustomValues = headerCustomValues
    }

    internal fun setMetricOverride(metricOverride: Map<String, String?>?) {
        if (L.logEnabled()) {
            if (metricOverride != null) {
                L.d("[Connection Queue] The following metric overrides are set:")

                for ((key, value) in metricOverride) {
                    L.d("[Connection Queue] key[$key] val[$value]")
                }
            } else {
                L.d("[Connection Queue] No metric override is provided")
            }
        }
        this.metricOverride = metricOverride
    }

    /** Whether the queue can take requests: it is not torn down and has an app key, a store and a valid server URL. Logs what is missing. */
    internal fun checkInternalState(): Boolean {
        if (tornDown) {
            L.e("[Connection Queue] this queue was torn down")
            return false
        }
        if (!::baseInfoProvider.isInitialized || baseInfoProvider.getAppKey().isEmpty()) {
            L.e("[Connection Queue] app key has not been set")
            return false
        }
        if (!::storageProvider.isInitialized) {
            L.e("[Connection Queue] countly storage provider has not been set")
            return false
        }
        if (!UtilsNetworking.isValidURL(baseInfoProvider.getServerURL())) {
            L.e("[Connection Queue] server URL is not valid")
            return false
        }
        if (publicKeyPinCertificates != null && !baseInfoProvider.getServerURL().startsWith("https")) {
            L.e("[Connection Queue] server must start with https once you specified public keys")
            return false
        }
        if (certificatePinCertificates != null && !baseInfoProvider.getServerURL().startsWith("https")) {
            L.e("[Connection Queue] server must start with https once you specified certificates")
            return false
        }
        return true
    }

    /** Records a session start for the app and sends it to the server. */
    override fun beginSession(
        locationDisabled: Boolean,
        locationCountryCode: String?,
        locationCity: String?,
        locationGpsCoordinates: String?,
        locationIpAddress: String?,
        preparedMetrics: String,
    ) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] beginSession")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.sessions)) {
            L.d("[Connection Queue] request ignored, 'sessions' consent not given")
            return
        }

        var data = prepareCommonRequestData()

        //add session data if consent given
        data += "&begin_session=1" +
            "&metrics=" + preparedMetrics //can be only sent with begin session

        if (configProvider.getLocationTrackingEnabled()) {
            val locationData = prepareLocationData(locationDisabled, locationCountryCode, locationCity, locationGpsCoordinates, locationIpAddress)
            if (locationData.isNotEmpty()) {
                data += locationData
            }
        }

        instanceStateProvider.setBeginSessionSent()

        addRequestToQueue(data, false, null)
        tick()
    }

    /** Enrolls the user to the A/B tests of the given keys. */
    override fun enrollToKeys(keys: Array<String>) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] enrollToKeys")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
            L.d("[Connection Queue] request ignored, 'remote-config' consent not given")
            return
        }

        val data = prepareCommonRequestDataShort() +
            "&method=ab" +
            "&keys=" + UtilsNetworking.urlEncodeString(UtilsNetworking.encodedArrayBuilder(keys)) +
            "&new_end_point=/o/sdk"

        addRequestToQueue(data, false, null)
        tick()
    }

    /** Removes the user from the A/B tests of the given keys, or from all of them when there are none. */
    override fun exitForKeys(keys: Array<String>) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] exitForKeys")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
            L.d("[Connection Queue] request ignored, 'remote-config' consent not given")
            return
        }

        var data = prepareCommonRequestDataShort() +
            "&method=ab_opt_out"

        if (keys.isNotEmpty()) { // exits all otherwise
            data += "&keys=" + UtilsNetworking.urlEncodeString(UtilsNetworking.encodedArrayBuilder(keys))
        }

        addRequestToQueue(data, false, null)
        tick()
    }

    /**
     * Records a session duration for the app and sends it to the server. Does nothing for a duration of
     * zero or less.
     *
     * @param duration duration in seconds to extend the current app session, should be more than zero
     */
    override fun updateSession(duration: Int) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] updateSession")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.sessions)) {
            L.d("[Connection Queue] request ignored, 'sessions' consent not given")
            return
        }

        if (duration > 0) {
            val data = prepareCommonRequestData() + "&session_duration=" + duration

            addRequestToQueue(data, false, null)
            tick()
        }
    }

    override fun changeDeviceId(deviceId: String, oldDeviceId: String) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] changeDeviceId")

        val data = prepareCommonRequestData(deviceId) + "&old_device_id=" + UtilsNetworking.urlEncodeString(oldDeviceId)

        addRequestToQueue(data, false, null)
        tick()
    }

    /**
     * Records a session end for the app and sends it to the server. The duration is only sent when it is
     * more than zero.
     *
     * @param duration duration in seconds to extend the current app session
     */
    override fun endSession(duration: Int) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] endSession")

        var data = prepareCommonRequestData()

        data += "&end_session=1"
        if (duration > 0) {
            data += "&session_duration=$duration"
        }

        addRequestToQueue(data, false, null)
        tick()
    }

    /** Sends the user's location. */
    override fun sendLocation(
        locationDisabled: Boolean,
        locationCountryCode: String?,
        locationCity: String?,
        locationGpsCoordinates: String?,
        locationIpAddress: String?,
    ) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendLocation")

        val data = prepareCommonRequestData() + prepareLocationData(locationDisabled, locationCountryCode, locationCity, locationGpsCoordinates, locationIpAddress)

        addRequestToQueue(data, false, null)
        tick()
    }

    /** Sends user data to the server. */
    override fun sendUserData(userdata: String) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendUserData")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.users)) {
            L.d("[Connection Queue] request ignored, 'users' consent not given")
            return
        }

        val data = prepareCommonRequestData() + userdata
        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendIndirectAttribution(attributionObj: String) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendIndirectAttribution")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.attribution)) {
            L.d("[Connection Queue] request ignored, 'attribution' consent not given")
            return
        }

        if (attributionObj.isEmpty()) {
            L.e("[Connection Queue] provided attribution ID is not valid, aborting")
            return
        }

        val data = prepareCommonRequestData() + "&aid=" + UtilsNetworking.urlEncodeString(attributionObj)
        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendDirectAttributionTest(attributionData: String) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendDirectAttributionTest")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.attribution)) {
            L.d("[Connection Queue] request ignored, 'attribution' consent not given")
            return
        }

        if (attributionData.isEmpty()) {
            L.w("[Connection Queue] sendDirectAttributionTest, attribution not sent, data is empty")
            return
        }

        val data = prepareCommonRequestData() + "&attribution_data=" + UtilsNetworking.urlEncodeString(attributionData)
        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendDirectAttributionCampaign(campaignID: String, userID: String?) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendDirectAttributionCampaign")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.attribution)) {
            L.d("[Connection Queue] request ignored, 'attribution' consent not given")
            return
        }

        var res = ""

        if (campaignID.isNotEmpty()) {
            res += "&campaign_id=" + UtilsNetworking.urlEncodeString(campaignID)
        }
        if (!userID.isNullOrEmpty()) {
            res += "&campaign_user=" + UtilsNetworking.urlEncodeString(userID)
        }

        if (res.isEmpty()) {
            L.w("[Connection Queue] sendDirectAttributionCampaign, attribution not sent, both campaign ID and user ID are either null or empty")
            return
        }

        val data = prepareCommonRequestData() + res
        addRequestToQueue(data, false, null)
        tick()
    }

    /** Reports a crash with device data to the server; a fatal one is written to storage at once. */
    override fun sendCrashReport(crashData: String, nonFatalCrash: Boolean) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendCrashReport")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.crashes)) {
            L.d("[Connection Queue] request ignored, 'crashes' consent not given")
            return
        }

        val data = prepareCommonRequestData() + "&crash=" + UtilsNetworking.urlEncodeString(crashData)

        //in case of a fatal crash, write it in sync to storage
        addRequestToQueue(data, !nonFatalCrash, null)
        tick()
    }

    /**
     * Sends a request with the given parameters, each URL-encoded. The caller checks the consent the
     * request needs; this only checks that some consent is given.
     */
    override fun sendDirectRequest(requestData: Map<String, String>) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendDirectRequest")

        if (!consentProvider.anyConsentGiven()) {
            L.d("[Connection Queue] request ignored, no consent given")
            return
        }

        val data = StringBuilder(prepareCommonRequestData())

        data.append("&dr=1")

        for ((key, value) in requestData) {
            data.append("&").append(UtilsNetworking.urlEncodeString(key)).append("=").append(UtilsNetworking.urlEncodeString(value))
        }

        addRequestToQueue(data.toString(), false, null)
        tick()
    }

    override fun sendMetricsRequest(preparedMetrics: String) {
        if (!checkInternalState()) {
            return
        }

        L.d("[ConnectionQueue] sendMetricsRequest")
        addRequestToQueue(prepareCommonRequestData() + "&metrics=" + preparedMetrics, false, null)
        tick()
    }

    /**
     * Records the given events and sends them to the server. The consent for events is checked when they
     * are recorded.
     *
     * @param events URL-encoded JSON of the events
     * @param callback hears the result once the request is sent
     */
    override fun recordEvents(events: String, callback: InternalRequestCallback?) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] recordEvents")

        val data = prepareCommonRequestData() + "&events=" + events

        addRequestToQueue(data, false, callback)
        tick()
    }

    override fun sendConsentChanges(formattedConsentChanges: String) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] sendConsentChanges")

        val data = prepareCommonRequestData() + "&consent=" + UtilsNetworking.urlEncodeString(formattedConsentChanges)

        addRequestToQueue(data, false, null)
        tick()
    }

    override fun tokenSession(token: PushToken) {
        if (!checkInternalState()) {
            return
        }
        L.d("[Connection Queue] tokenSession")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.push)) {
            L.d("[Connection Queue] request ignored, 'push' consent not given")
            return
        }

        L.d("[Connection Queue] Waiting for [$TOKEN_REQUEST_DELAY_MS] ms before adding token request to queue")

        // To ensure begin_session will be fully processed by the server before token_session.
        // The wait is this queue's own, and tearDown cancels it: a teardown inside the wait would otherwise let it write
        // a token request carrying the device ID of before the teardown into a store the next instance reads.
        synchronized(waitingTokenRequestsLock) {
            if (tornDown) {
                L.d("[Connection Queue] tokenSession, queue is already torn down, dropping the token request")
                return
            }
            lateinit var request: Job
            request = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    delay(TOKEN_REQUEST_DELAY_MS)
                    //consent may be removed during the wait
                    if (!consentProvider.getConsent(Countly.CountlyFeatureNames.push)) {
                        L.d("[Connection Queue] tokenSession, 'push' consent was removed during the wait, dropping the token request")
                        return@launch
                    }
                    val data = prepareCommonRequestData() + "&token_session=1" + token.requestData(deviceInfo)

                    L.d("[Connection Queue] Finished waiting, adding token request")
                    addRequestToQueue(data, false, null)
                    tick()
                } finally {
                    synchronized(waitingTokenRequestsLock) { waitingTokenRequests -= request }
                }
            }
            waitingTokenRequests += request
            request.start()
        }
    }

    /** The start and end of a trace, readings of the clock, as the fields the instance reports them in. */
    private fun traceTimes(startMs: Long, endMs: Long): String =
        "\"stz\": " + reportedTime.shifted(startMs) + ", \"etz\": " + reportedTime.shifted(endMs)

    override fun sendAPMCustomTrace(key: String, durationMs: Long, startMs: Long, endMs: Long, customMetrics: String) {
        if (!checkInternalState()) {
            return
        }

        L.d("[Connection Queue] sendAPMCustomTrace")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.apm)) {
            L.d("[Connection Queue] request ignored, 'apm' consent not given")
            return
        }

        // https://abc.count.ly/i?app_key=xyz&device_id=pts911
        // &apm={"type":"device","name":"forLoopProfiling_1","apm_metrics":{"duration": 10, "memory": 200}, "stz": 1584698900, "etz": 1584699900}
        // &timestamp=1584698900&count=1

        val apmData = "{\"type\":\"device\",\"name\":" + jsonString(key) + ", \"apm_metrics\":{\"duration\": " + durationMs + customMetrics + "}, " + traceTimes(startMs, endMs) + "}"

        val data = prepareCommonRequestData() +
            "&count=1" +
            "&apm=" + UtilsNetworking.urlEncodeString(apmData)

        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendAPMNetworkTrace(
        networkTraceKey: String,
        responseTimeMs: Long,
        responseCode: Int,
        requestPayloadSize: Int,
        responsePayloadSize: Int,
        startMs: Long,
        endMs: Long,
    ) {
        if (!checkInternalState()) {
            return
        }

        L.d("[Connection Queue] sendAPMNetworkTrace")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.apm)) {
            L.d("[Connection Queue] request ignored, 'apm' consent not given")
            return
        }

        // https://abc.count.ly/i?app_key=xyz&device_id=pts911
        // &apm={"type":"network","name":"/count.ly/about","apm_metrics":{"response_time":1330,"response_payload_size":120, "response_code": 300, "request_payload_size": 70}, "stz": 1584698900, "etz": 1584699900}
        // &timestamp=1584698900&count=1

        val apmMetrics = "{\"response_time\": " + responseTimeMs + ", \"response_payload_size\":" + responsePayloadSize + ", \"response_code\":" + responseCode + ", \"request_payload_size\":" + requestPayloadSize + "}"
        val apmData = "{\"type\":\"network\",\"name\":" + jsonString(networkTraceKey) + ", \"apm_metrics\":" + apmMetrics + ", " + traceTimes(startMs, endMs) + "}"

        val data = prepareCommonRequestData() +
            "&count=1" +
            "&apm=" + UtilsNetworking.urlEncodeString(apmData)

        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendAPMAppStart(durationMs: Long, startMs: Long, endMs: Long) {
        if (!checkInternalState()) {
            return
        }

        L.d("[Connection Queue] sendAPMAppStart")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.apm)) {
            L.d("[Connection Queue] request ignored, 'apm' consent not given")
            return
        }
        //https://abc.count.ly/i?app_key=xyz&device_id=pts911&apm={"type":"device","name":"app_start","apm_metrics":{"duration": 15000}, "stz": 1584698900, "etz": 1584699900}
        // &timestamp=1584698900&count=1

        val apmData = "{\"type\":\"device\",\"name\":\"app_start\", \"apm_metrics\":{\"duration\": " + durationMs + "}, " + traceTimes(startMs, endMs) + "}"

        val data = prepareCommonRequestData() +
            "&count=1" +
            "&apm=" + UtilsNetworking.urlEncodeString(apmData)

        addRequestToQueue(data, false, null)
        tick()
    }

    override fun sendAPMScreenTime(recordForegroundTime: Boolean, durationMs: Long, startMs: Long, endMs: Long) {
        if (!checkInternalState()) {
            return
        }

        L.d("[Connection Queue] sendAPMScreenTime, recording foreground time: [$recordForegroundTime]")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.apm)) {
            L.d("[Connection Queue] request ignored, 'apm' consent not given")
            return
        }

        val eventName = if (recordForegroundTime) "app_in_foreground" else "app_in_background"

        val apmData = "{\"type\":\"device\",\"name\":\"" + eventName + "\", \"apm_metrics\":{\"duration\": " + durationMs + "}, " + traceTimes(startMs, endMs) + "}"

        val data = prepareCommonRequestData() +
            "&count=1" +
            "&apm=" + UtilsNetworking.urlEncodeString(apmData)

        addRequestToQueue(data, false, null)
        tick()
    }

    /** The parameters every request carries, for the current device ID. */
    internal fun prepareCommonRequestData(): String = prepareCommonRequestData(deviceIdProvider.getDeviceId())

    /** The parameters every request carries, for [deviceId]. */
    internal fun prepareCommonRequestData(deviceId: String): String {
        val instant = reportedTime.getCurrentInstant()

        return prepareCommonRequestDataShort(instant, deviceId) +
            "&hour=" + instant.hour +
            "&dow=" + instant.dow +
            "&tz=" + deviceInfo.mp.getTimezoneOffset()
    }

    /** The parameters every request carries, without the hour, day of week and time zone. */
    internal fun prepareCommonRequestDataShort(): String = prepareCommonRequestDataShort(reportedTime.getCurrentInstant(), deviceIdProvider.getDeviceId())

    private fun prepareCommonRequestDataShort(instant: UtilsTime.Instant, deviceId: String): String =
        "app_key=" + UtilsNetworking.urlEncodeString(baseInfoProvider.getAppKey()) +
            "&device_id=" + UtilsNetworking.urlEncodeString(deviceId) +
            "&timestamp=" + instant.timestampMs +
            "&sdk_version=" + UtilsNetworking.urlEncodeString(instanceStateProvider.getSdkVersion()) +
            "&sdk_name=" + UtilsNetworking.urlEncodeString(instanceStateProvider.getSdkName()) +
            "&av=" + UtilsNetworking.urlEncodeString(deviceInfo.getAppVersionWithOverride(metricOverride))

    private fun prepareLocationData(
        locationDisabled: Boolean,
        locationCountryCode: String?,
        locationCity: String?,
        locationGpsCoordinates: String?,
        locationIpAddress: String?,
    ): String {
        var data = ""

        if (locationDisabled || !consentProvider.getConsent(Countly.CountlyFeatureNames.location)) {
            //if location is disabled or consent not given, send empty location info
            //this way it is cleared server side and geoip is not used
            //do this only if allowed
            data += "&location="
        } else {
            //if we get here, location consent was given
            //location should be sent, add all the fields we have

            if (!locationGpsCoordinates.isNullOrEmpty()) {
                data += "&location=" + UtilsNetworking.urlEncodeString(locationGpsCoordinates)
            }

            if (!locationCity.isNullOrEmpty()) {
                data += "&city=" + UtilsNetworking.urlEncodeString(locationCity)
            }

            if (!locationCountryCode.isNullOrEmpty()) {
                data += "&country_code=" + UtilsNetworking.urlEncodeString(locationCountryCode)
            }

            if (!locationIpAddress.isNullOrEmpty()) {
                data += "&ip=" + UtilsNetworking.urlEncodeString(locationIpAddress)
            }
        }
        return data
    }

    override fun prepareRemoteConfigRequest(keysInclude: String?, keysExclude: String?, preparedMetrics: String, autoEnroll: Boolean): String {
        var data = prepareCommonRequestData() + "&method=rc"
        if (consentProvider.getConsent(Countly.CountlyFeatureNames.sessions) || consentProvider.getConsent(Countly.CountlyFeatureNames.metrics)) {
            //add session data if consent given
            data += "&metrics=$preparedMetrics"
        }

        //add key filters
        if (keysInclude != null) {
            data += "&keys=" + UtilsNetworking.urlEncodeString(keysInclude)
        } else if (keysExclude != null) {
            data += "&omit_keys=" + UtilsNetworking.urlEncodeString(keysExclude)
        }

        // if auto enroll was enabled add oi=1 to the request
        if (autoEnroll) {
            data += "&oi=1"
        }

        return data
    }

    /** For fetching all variants from the server, from "/i/sdk" or "/o/sdk". */
    override fun prepareFetchAllVariants(): String = prepareCommonRequestDataShort() + "&method=ab_fetch_variants"

    /** For fetching all experiments from the server, with experiment and variant details, from "/o/sdk". */
    override fun prepareFetchAllExperiments(): String = prepareCommonRequestDataShort() + "&method=ab_fetch_experiments"

    override fun prepareEnrollVariant(key: String, variant: String): String =
        prepareCommonRequestDataShort() +
            "&method=ab_enroll_variant" +
            "&key=" + UtilsNetworking.urlEncodeString(key) +
            "&variant=" + UtilsNetworking.urlEncodeString(variant)

    override fun prepareRatingWidgetRequest(widgetId: String): String = prepareCommonRequestData() + "&widget_id=" + UtilsNetworking.urlEncodeString(widgetId)

    override fun prepareFeedbackListRequest(): String = prepareCommonRequestData() + "&method=feedback"

    /**
     * The base of the health check request, with the app version metrics when they are given.
     *
     * @param preparedMetrics URL-encoded metrics, or null to send none, as without the metrics consent
     * @return the request data without the "hc" parameter
     */
    override fun prepareHealthCheckRequest(preparedMetrics: String?): String {
        if (preparedMetrics == null) {
            return prepareCommonRequestData()
        }
        return prepareCommonRequestData() + "&metrics=" + preparedMetrics
    }

    override fun prepareServerConfigRequest(): String = prepareCommonRequestDataShort() + "&method=sc"

    /**
     * Tears this queue down when its SDK instance is halted: it takes no more requests, starts no more
     * processors, and cancels a backoff retry that has not run yet and the push token requests that are waiting to be
     * queued, so none of its work waits on the scope.
     * A processor already sending is allowed to finish the queue, unless a later queue claims the storage
     * ([claimStorage]) or [stopProcessor] stops it.
     */
    internal fun tearDown() {
        //only new processors stop: a running one sends what the teardown queued until a queue claims the same storage
        tornDown = true
        backoffJob?.cancel()
        synchronized(waitingTokenRequestsLock) { waitingTokenRequests.toList() }.forEach { it.cancel() }
    }

    /**
     * Makes this queue the sender for a storage. A processor that an earlier queue started on the
     * same storage, such as a stopped instance's that is still sending what its teardown queued, stops before
     * its next request, and this queue's processors start sending once it ended, so the two do not send the same
     * stored requests side by side.
     *
     * @param storage what tells the storage this queue sends from apart from every other
     */
    internal fun claimStorage(storage: Any) {
        val previous = synchronized(claimsLock) { processorStopByStorage.put(storage, processorStop) }
        if (previous != null && previous !== processorStop) {
            previous.isSet = true
            val stillSending = previous.running
            previousProcessor = stillSending
            if (stillSending != null) {
                //until this queue starts a processor, a queue that takes the storage over from it waits for that one too
                processorStop.running = stillSending
                stillSending.invokeOnCompletion { processorStop.ended(stillSending) }
            }
        }
    }

    /**
     * Runs [release] once this torn down queue's processor has ended, at once when none runs: what the processor sends
     * through, such as the HTTP client, stays open until it has sent what it can.
     */
    internal fun releaseWhenProcessorEnds(release: () -> Unit) {
        //read under the tick lock after tearDown: no tick starts a processor any more, so this is the last one
        val running = synchronized(tickLock) { processorJob?.takeIf { it.isActive } }
        if (running == null) {
            release()
        } else {
            running.invokeOnCompletion { release() }
        }
    }

    /** Stops this queue's processor before its next request, for a teardown that can not let it finish the queue. */
    internal fun stopProcessor() {
        processorStop.isSet = true
    }

    /**
     * Starts a processor that sends the stored requests in the background, unless the queue is empty or a
     * processor is already sending. Runs the actions waiting for the queue when it is empty.
     * Should only be called once the SDK is initialized.
     */
    override fun tick() {
        synchronized(tickLock) {
            if (tornDown) {
                L.d("[ConnectionQueue] tick, this queue was torn down, skipping tick")
                return
            }
            if (backoff) {
                L.i("[ConnectionQueue] tick, currently backed off, skipping tick")
                return
            }
            if (!proxyCanBeUsed()) {
                L.i("[ConnectionQueue] tick, the proxy cannot be used, skipping tick")
                return
            }

            val rqEmpty = isRequestQueueEmpty() // this is a heavy operation, do it only once. Why heavy? reading storage
            val ongoingProcessor = processorJob
            val cpDoneIfOngoing = ongoingProcessor != null && ongoingProcessor.isCompleted
            L.v("[ConnectionQueue] tick, IsRQEmpty:[$rqEmpty], HasOngoingProcess:[${ongoingProcessor != null}], OngoingProcess_Done:[$cpDoneIfOngoing]")

            if (!instanceStateProvider.isInitialized()) {
                //attempting to tick when the SDK is not initialized
                L.e("[ConnectionQueue] tick, SDK is not initialized")
                return
            }

            if (!rqEmpty && (ongoingProcessor == null || cpDoneIfOngoing)) {
                L.d("[ConnectionQueue] tick, Starting ConnectionProcessor")
                val processor = createConnectionProcessor()
                val previous = previousProcessor
                val job = scope.launch {
                    if (previous != null) {
                        previous.join()
                        previousProcessor = null
                    }
                    runProcessor(processor)
                }
                processorJob = job
                processorStop.running = job
                job.invokeOnCompletion { processorStop.ended(job) }
            } else if (rqEmpty) {
                // only fire callback when queue is genuinely empty
                internalRequestCallbacks[InternalRequestCallback.GLOBAL_RC_CALLBACK]?.onRQFinished()
            }
        }
    }

    /** Runs [processor]; an error that stops it is logged, and the next tick starts another. */
    private suspend fun runProcessor(processor: ConnectionProcessor) {
        try {
            processor.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            L.e("[ConnectionQueue] The request queue stopped on an error, the next tick tries again", e)
        }
    }

    override fun createConnectionProcessor(): ConnectionProcessor {
        val processor = ConnectionProcessor(
            baseInfoProvider.getServerURL(),
            storageProvider,
            deviceIdProvider,
            configProvider,
            requestInfoProvider,
            routes,
            requestHeaderCustomValues,
            L,
            healthTracker,
            ::startBackoff,
            internalRequestCallbacks,
        )
        processor.pcc = pcc
        processor.stopRequested = { processorStop.isSet }
        processor.baseInfoProvider = baseInfoProvider
        processor.reportedTime = reportedTime
        return processor
    }

    /**
     * Sends every request from now on through the proxy [proxyText] names, or through none when it is null or blank,
     * and to the onion URL when [useOnionUrl] says so, and starts sending what is stored. While the text cannot be
     * read as a proxy, nothing is sent.
     */
    override fun setProxy(proxyText: String?, useOnionUrl: Boolean) {
        if (routes.setProxy(proxyText, useOnionUrl)) {
            tick()
        }
    }

    override fun getProxy(): String? = routes.current.proxyText

    override fun proxyCanBeUsed(): Boolean = routes.current.client != null

    /** Skips ticks for the backoff duration after a slow answer, then ticks again. */
    private fun startBackoff() {
        L.d("[ConnectionQueue] createConnectionProcessor:run, backed off, countdown started for ${configProvider.getBOMDuration()} seconds")
        backoff = true
        backoffJob = scope.launch {
            delay(configProvider.getBOMDuration() * 1000L)
            L.d("[ConnectionQueue] createConnectionProcessor:run, countdown finished, running tick in background thread")
            backoff = false
            tick()
        }
    }

    override fun sendSdkLogs(logBatch: String, deviceId: String?): Boolean = queueSingleParamRequest("sendSdkLogs", ModuleLog.keySdkLogs, logBatch, deviceId)

    override fun sendConnectionTestResults(resultsJson: String, deviceId: String?): Boolean =
        queueSingleParamRequest("sendConnectionTestResults", ModuleConnectionTest.keyResults, resultsJson, deviceId)

    /**
     * Queues a request carrying the single parameter [key] with [rawValue], which is URL-encoded here, under [deviceId],
     * or under the current device ID when it is null. [caller] is for the log line only.
     *
     * @return false when the queue can not take requests or tracking is disabled, so the caller can keep what it was
     * about to send
     */
    private fun queueSingleParamRequest(caller: String, key: String, rawValue: String, deviceId: String?): Boolean {
        if (!checkInternalState()) {
            return false
        }
        if (!configProvider.getTrackingEnabled()) {
            //the store would drop it anyway, tell the caller so it can keep what it was about to send
            L.d("[ConnectionQueue] $caller, tracking is disabled, request not queued")
            return false
        }
        L.d("[ConnectionQueue] $caller")

        val commonData = if (deviceId == null) prepareCommonRequestData() else prepareCommonRequestData(deviceId)
        addRequestToQueue(commonData + "&" + key + "=" + UtilsNetworking.urlEncodeString(rawValue), false, null)
        tick()
        return true
    }

    override fun queueContainsSdkLogs(): Boolean {
        val sdkLogsTag = "&" + ModuleLog.transportMarker
        return storageProvider.getRequests().any { it.contains(sdkLogsTag) }
    }

    override fun queueContainsTemporaryIdItems(): Boolean {
        val temporaryIdTag = "&device_id=" + DeviceId.temporaryCountlyDeviceId
        return storageProvider.getRequests().any { it.contains(temporaryIdTag) }
    }

    /**
     * Adds a request to the queue. With a [callback], the request carries a "callback_id" under which the
     * callback waits; it hears the result once the request is sent, fails or is dropped.
     *
     * @param writeInSync whether the store writes the queue to storage at once, as for a fatal crash
     */
    internal fun addRequestToQueue(requestData: String, writeInSync: Boolean, callback: InternalRequestCallback?) {
        if (callback == null) {
            storageProvider.addRequest(requestData, writeInSync)
        } else {
            val callbackID = Uuid.random().toString()
            internalRequestCallbacks[callbackID] = callback
            val callbackParam = "&callback_id=" + UtilsNetworking.urlEncodeString(callbackID)
            storageProvider.addRequest(requestData + callbackParam, writeInSync)
        }
    }

    override fun registerInternalGlobalRequestCallbackAction(action: () -> Unit) {
        synchronized(globalActionsLock) { internalGlobalRequestCallbackActions += action }
    }

    /** Clears the actions waiting for the queue to be empty. */
    internal fun flushInternalGlobalRequestCallbackActions() {
        synchronized(globalActionsLock) { internalGlobalRequestCallbackActions.clear() }
    }

    /**
     * Runs each waiting action once, in the order they were registered, and removes it. An action that throws
     * does not keep the others from running; one registered while they run waits for the next empty queue.
     */
    private fun runInternalGlobalRequestCallbackActions() {
        val actions = synchronized(globalActionsLock) { internalGlobalRequestCallbackActions.toList() }
        for (action in actions) {
            try {
                action()
            } catch (e: Exception) {
                L.e("[ConnectionQueue] Exception while executing global request callback action: " + e.message)
            }
        }
        synchronized(globalActionsLock) {
            for (action in actions) {
                internalGlobalRequestCallbackActions.remove(action)
            }
        }
    }

    /** True when no requests are stored. */
    internal fun isRequestQueueEmpty(): Boolean = storageProvider.getRequestQueueRaw().isEmpty()

    companion object {
        /** How long a push token request waits before it is queued, so that the server has taken the session's begin by then. */
        const val TOKEN_REQUEST_DELAY_MS: Long = 10_000

        private val claimsLock = SynchronizedObject()

        /** The processor stop flag of the newest queue per storage. */
        private val processorStopByStorage = HashMap<Any, ProcessorStopFlag>()
    }
}

/** Set when the processors of a queue have to stop before their next request. */
internal class ProcessorStopFlag : SynchronizedObject() {
    @Volatile
    var isSet: Boolean = false

    private var runningJob: Job? = null

    /**
     * The processor that the processors of a queue that takes the storage over wait for: the queue's own while it
     * runs, and until the queue starts one, the processor still running that it took the storage over from.
     */
    var running: Job?
        get() = synchronized(this) { runningJob }
        set(value) {
            synchronized(this) { runningJob = value }
        }

    /** Forgets the processor [job] as it ended, unless a later one runs already. */
    fun ended(job: Job) {
        synchronized(this) {
            if (runningJob === job) {
                runningJob = null
            }
        }
    }
}
