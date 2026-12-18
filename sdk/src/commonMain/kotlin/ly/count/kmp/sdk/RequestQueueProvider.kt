// The request queue as the SDK's features use it: a method for each kind of request they queue, the
// builders of the requests they send themselves because they need the answer, and the queue's state.
package ly.count.kmp.sdk

/** Queues the SDK's requests and builds the ones sent outside the queue. */
internal interface RequestQueueProvider {
    fun beginSession(
        locationDisabled: Boolean,
        locationCountryCode: String?,
        locationCity: String?,
        locationGpsCoordinates: String?,
        locationIpAddress: String?,
        preparedMetrics: String,
    )

    fun updateSession(duration: Int)

    fun changeDeviceId(deviceId: String, oldDeviceId: String)

    fun endSession(duration: Int)

    fun sendLocation(
        locationDisabled: Boolean,
        locationCountryCode: String?,
        locationCity: String?,
        locationGpsCoordinates: String?,
        locationIpAddress: String?,
    )

    fun sendUserData(userdata: String)

    fun sendIndirectAttribution(attributionObj: String)

    fun sendDirectAttributionCampaign(campaignID: String, userID: String?)

    fun sendDirectAttributionTest(attributionData: String)

    fun sendCrashReport(crashData: String, nonFatalCrash: Boolean)

    /** Queues [events], URL-encoded JSON; [callback] hears the result once the request is sent. */
    fun recordEvents(events: String, callback: InternalRequestCallback? = null)

    fun sendConsentChanges(formattedConsentChanges: String)

    /**
     * Registers the push [token] with the server, when push consent is given: the request is queued after a wait that
     * lets the server take the session's begin first, and only if the consent is still given then.
     */
    fun tokenSession(token: PushToken)

    fun sendAPMCustomTrace(key: String, durationMs: Long, startMs: Long, endMs: Long, customMetrics: String)

    fun sendAPMNetworkTrace(
        networkTraceKey: String,
        responseTimeMs: Long,
        responseCode: Int,
        requestPayloadSize: Int,
        responsePayloadSize: Int,
        startMs: Long,
        endMs: Long,
    )

    fun sendAPMAppStart(durationMs: Long, startMs: Long, endMs: Long)

    fun sendAPMScreenTime(recordForegroundTime: Boolean, durationMs: Long, startMs: Long, endMs: Long)

    fun sendDirectRequest(requestData: Map<String, String>)

    fun sendMetricsRequest(preparedMetrics: String)

    fun enrollToKeys(keys: Array<String>)

    fun exitForKeys(keys: Array<String>)

    /**
     * Queues one 'sdk_logs' batch of gathered log lines under [deviceId], the device ID the lines were gathered for,
     * or under the current device ID when it is null. Consent is checked by the caller, which holds the lines back
     * until it is given.
     *
     * @return false when the queue did not take it, as while tracking is disabled, so the caller can keep the lines
     */
    fun sendSdkLogs(logBatch: String, deviceId: String?): Boolean

    /**
     * Queues the connection test report [resultsJson] under [deviceId], the device ID the test was armed for, or under
     * the current one when it is null.
     *
     * @return false when the queue did not take it, as while tracking is disabled
     */
    fun sendConnectionTestResults(resultsJson: String, deviceId: String?): Boolean

    /** Whether a batch of gathered log lines still waits in the queue. */
    fun queueContainsSdkLogs(): Boolean

    fun queueContainsTemporaryIdItems(): Boolean

    fun tick()

    /**
     * Sets the proxy the instance sends through, as the text an app gives, and the app's choice [useOnionUrl] of
     * whether requests go to the onion URL; a change starts sending what is stored.
     */
    fun setProxy(proxyText: String?, useOnionUrl: Boolean)

    /** The proxy text in force, as it was set. */
    fun getProxy(): String?

    /** False while the proxy text in force cannot be read as a proxy, so that nothing can be sent. */
    fun proxyCanBeUsed(): Boolean

    fun createConnectionProcessor(): ConnectionProcessor

    fun prepareRemoteConfigRequest(keysInclude: String?, keysExclude: String?, preparedMetrics: String, autoEnroll: Boolean): String

    /** For fetching all A/B test variants. */
    fun prepareFetchAllVariants(): String

    /** For fetching all A/B test information, such as experiment IDs and definitions, including variants. */
    fun prepareFetchAllExperiments(): String

    /** For enrolling to an A/B test variant. */
    fun prepareEnrollVariant(key: String, variant: String): String

    fun prepareRatingWidgetRequest(widgetId: String): String

    fun prepareFeedbackListRequest(): String

    fun prepareServerConfigRequest(): String

    /** The base of the health check request, with [preparedMetrics] when given. */
    fun prepareHealthCheckRequest(preparedMetrics: String?): String

    /** Runs [action] once, the next time the queue is found empty. */
    fun registerInternalGlobalRequestCallbackAction(action: () -> Unit)
}
