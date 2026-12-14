// The health check of an instance: it owns the counters of the SDK's warnings, errors, log codes, failed requests and
// method usage, and once per init sends them to the server as an immediate request. On an accepted answer only the
// reported amounts are taken away from the counters; otherwise they are kept for the next start.
package ly.count.kmp.sdk

import kotlin.concurrent.Volatile

internal class ModuleHealthCheck(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    @Volatile
    var immediateRequestGenerator: ImmediateRequestGenerator? = config.immediateRequestGenerator

    /** The counters of this instance; null once the module halted. */
    @Volatile
    var hCounter: HealthCheckCounter? = HealthCheckCounter(config.storageProvider!!, L)

    var healthCheckEnabled: Boolean = config.healthCheckEnabled

    var healthCheckSent: Boolean = false

    private val clyConfig: CountlyConfig = config

    init {
        L.v("[ModuleHealthCheck] Initialising, enabled: $healthCheckEnabled")
        config.healthTracker = hCounter
    }

    /**
     * Hands the consent module to the module and its counters, so method usage and log codes of a feature are counted
     * only while that feature has consent.
     */
    fun setConsentProvider(consentProvider: ConsentProvider) {
        this.consentProvider = consentProvider
        hCounter?.consentProvider = consentProvider
    }

    override fun initFinished(config: CountlyConfig) {
        if (healthCheckEnabled) {
            sendHealthCheck()
        }
    }

    override fun halt() {
        hCounter = null
        immediateRequestGenerator = null
    }

    override fun onActivityStopped(updatedActivityCount: Int) {
        hCounter?.saveState()
    }

    /**
     * Sends the health check once per initialization as an immediate request. It is skipped while disabled, in
     * temporary device ID mode (then sent when that mode ends) and once sent. On an accepted answer only the reported
     * amounts are taken away from the counters. Logs at debug level only, as every warning and error is counted by the
     * health check.
     */
    fun sendHealthCheck() {
        L.v("[ModuleHealthCheck] sendHealthCheck, attempting to send health information")

        if (!healthCheckEnabled) {
            L.d("[ModuleHealthCheck] sendHealthCheck, sending health info of the SDK to server is aborted, health check is disabled")
            return
        }

        // this module is constructed before ModuleDeviceId, so its own deviceIdProvider is filled in by
        // the provider wiring block in Countly#init rather than by the ModuleBase constructor
        if (deviceIdProvider.isTemporaryIdEnabled()) {
            //temporary id mode enabled, abort
            L.d("[ModuleHealthCheck] sendHealthCheck, sending health info of the SDK to server is aborted, temporary device ID mode is set")
            return
        }

        if (healthCheckSent) {
            L.d("[ModuleHealthCheck] sendHealthCheck, sending health info of the SDK to server is aborted, health check already sent")
            return
        }

        if (!requestQueueProvider.proxyCanBeUsed()) {
            //it is sent when a proxy that can be used, or none, is set
            L.d("[ModuleHealthCheck] sendHealthCheck, sending health info of the SDK to server is aborted, the proxy cannot be used")
            return
        }

        val counter = hCounter
        val requestGenerator = immediateRequestGenerator
        if (counter == null || requestGenerator == null) {
            L.d("[ModuleHealthCheck] sendHealthCheck, the SDK was halted, not sending a health check")
            return
        }

        healthCheckSent = true

        var preparedMetrics: String? = null
        if (consentProvider.getConsent(Countly.CountlyFeatureNames.metrics)) {
            preparedMetrics = deviceInfo.getMetricsHealthCheck(clyConfig.metricOverride)
        }

        val snapshot = counter.snapshot()
        val requestData = StringBuilder(requestQueueProvider.prepareHealthCheckRequest(preparedMetrics))
        val cp = requestQueueProvider.createConnectionProcessor()
        val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()
        requestData.append(counter.createRequestParam(snapshot))

        requestGenerator.CreateImmediateRequestMaker().doWork(requestData.toString(), "/i", cp, false, networkingIsEnabled, { checkResponse ->
            if (checkResponse == null) {
                L.d("[ModuleHealthCheck] No response for sending health check, the counters are kept for the next start")
                return@doWork
            }

            L.d("[ModuleHealthCheck] Retrieved request response: [$checkResponse]")

            if (!checkResponse.has("result")) {
                L.d("[ModuleHealthCheck] Retrieved request response does not match expected pattern")
                return@doWork
            }

            if (hCounter !== counter) {
                L.d("[ModuleHealthCheck] sendHealthCheck, SDK was halted before the response returned, skipping counter reset")
                return@doWork
            }

            L.d("[ModuleHealthCheck] sendHealthCheck, SDK health information sent successfully")
            counter.clearSentValues(snapshot)
        }, L)
    }
}
