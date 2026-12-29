// Values and helpers shared by many tests: event keys and event and view IDs, request strings, requests too old to
// send, the decoding of a request's parameters, the configs tests initialise the SDK with, and checks of the
// queued requests.
package ly.count.kmp.sdk

import io.ktor.http.parseQueryString
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal object TestUtils {
    const val commonURL = "http://test.count.ly"
    const val commonAppKey = "appkey"
    const val commonDeviceId = "1234"

    val eKeys = arrayOf("eventKey1", "eventKey2", "eventKey3", "eventKey4", "eventKey5", "eventKey6", "eventKey7")
    val eventIDVals = arrayOf("ide1", "ide2", "ide3", "ide4", "ide5", "ide6", "ide7", "ide8", "ide9", "ide10")
    val viewIDVals = arrayOf("idv1", "idv2", "idv3", "idv4", "idv5", "idv6", "idv7", "idv8", "idv9", "idv10")
    val requestEntries = arrayOf("blah", "blah1", "blah2", "123", "456", "678", "890")

    /** Requests whose timestamps lie in September 2022. */
    val tooOldRequestEntries = arrayOf("&timestamp=1664273584000", "&timestamp=1664273554000", "&timestamp=1664272584000")

    /** The parameters of the stored or sent [request], decoded as the server reads them. */
    fun requestParams(request: String): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        parseQueryString(request).forEach { name, values -> params[name] = values.firstOrNull() ?: "" }
        return params
    }

    /** The job the background work of a test's instances runs under, by the test's scheduler. */
    private val backgroundJobs = HashMap<TestCoroutineScheduler, Job>()

    /** Cancels the background work of every instance initialised with a config from [createBaseConfig] on [scheduler]. */
    fun cancelBackgroundWork(scheduler: TestCoroutineScheduler) {
        backgroundJobs.remove(scheduler)?.cancel()
    }

    /**
     * A config for [commonAppKey] and [commonURL] with the device ID [deviceId], whose background work runs on
     * [scheduler], whose requests reach [server], and which keeps its data in memory and reads the test metrics.
     * Its sessions follow the app, the Android SDK's default the common tests are written for, unless
     * [platformSessionDefault] keeps the platform's own default: manual on the JVM.
     */
    fun createBaseConfig(
        scheduler: TestCoroutineScheduler,
        server: TestServer = TestServer(StandardTestDispatcher(scheduler)),
        deviceId: String? = commonDeviceId,
        platformSessionDefault: Boolean = false,
    ): CountlyConfig {
        val config = CountlyConfig(commonAppKey, commonURL)
            .setDeviceId(deviceId)
            .setMetricProvider(TestMetricProvider())
        if (!platformSessionDefault) {
            config.manualSessionControlEnabled = false
        }
        config.platformContext = testPlatformContext()
        config.storageOverride = InMemoryKeyValueStorage()
        config.pushStorageOverride = InMemoryKeyValueStorage()
        config.appStartRecord = AppStartRecord()
        config.httpEngineOverride = server.engine
        config.backgroundDispatcher = StandardTestDispatcher(scheduler)
        config.backgroundParentJob = backgroundJobs.getOrPut(scheduler) { Job() }
        return config
    }

    /**
     * A config from [createBaseConfig] that tracks orientation changes when [orientationTracking], names automatic views
     * by their screens' short names when [useShortNames], tracks views automatically when [automaticViewTracking], takes
     * the view IDs from [safeViewIDGenerator] when given, and adds [globalViewSegms] to every view.
     */
    fun createViewCountlyConfig(
        scheduler: TestCoroutineScheduler,
        orientationTracking: Boolean,
        useShortNames: Boolean,
        automaticViewTracking: Boolean,
        safeViewIDGenerator: SafeIDGenerator?,
        globalViewSegms: Map<String, Any?>?,
    ): CountlyConfig {
        val config = createBaseConfig(scheduler)
        config.setTrackOrientationChanges(orientationTracking)

        if (useShortNames) {
            config.enableAutomaticViewShortNames()
        }

        config.safeViewIDGenerator = safeViewIDGenerator
        config.setGlobalViewSegmentation(globalViewSegms)
        if (automaticViewTracking) {
            config.enableAutomaticViewTracking()
        }
        return config
    }

    /** View IDs counting up from "idv1". */
    fun incrementalViewIdGenerator(): SafeIDGenerator {
        var counter = 0
        return SafeIDGenerator { "idv${++counter}" }
    }

    /** Event IDs counting up from "ide1". */
    fun incrementalEventIdGenerator(): SafeIDGenerator {
        var counter = 0
        return SafeIDGenerator { "ide${++counter}" }
    }

    /** The parameters of each request queued in [countly]'s store, only those containing [filter] when it is given. */
    fun getCurrentRQ(countly: Countly, filter: String? = null): List<Map<String, String>> =
        countly.countlyStore!!.getRequests()
            .filter { filter == null || it.contains(filter) }
            .map { requestParams(it) }

    /** Checks that the request at [idx] in [countly]'s queue carries the parameters every request does, for [deviceId], and [expectedParams]. */
    fun validateRequest(countly: Countly, deviceId: String, expectedParams: Map<String, String>, idx: Int) {
        val request = getCurrentRQ(countly)[idx]
        validateRequiredParams(request, deviceId)
        for ((key, value) in expectedParams) {
            assertEquals(value, request[key], "the request's $key")
        }
    }

    /** Checks the parameters every request carries: time, SDK identity, [deviceId], app key and app version. */
    fun validateRequiredParams(params: Map<String, String>, deviceId: String = commonDeviceId) {
        val hour = params.getValue("hour").toInt()
        val dow = params.getValue("dow").toInt()
        val tz = params.getValue("tz").toInt()

        validateSdkIdentityParams(params)
        assertEquals(deviceId, params["device_id"])
        assertEquals(commonAppKey, params["app_key"])
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, params["av"])
        assertTrue(params.getValue("timestamp").toLong() > 0)
        assertTrue(hour in 0..23)
        assertTrue(dow in 0..6)
        assertTrue(tz in -720..840)
    }

    /** Checks that a request names this SDK and its version. */
    fun validateSdkIdentityParams(params: Map<String, String>) {
        assertEquals(SDK_NAME, params["sdk_name"])
        assertEquals(SDK_VERSION, params["sdk_version"])
    }

    /** A map of the alternating keys and values in [pairs]. */
    fun map(vararg pairs: Any?): Map<String, Any?> {
        val result = LinkedHashMap<String, Any?>()
        for (index in pairs.indices step 2) {
            result[pairs[index] as String] = pairs[index + 1]
        }
        return result
    }

    /** Checks how many requests and events [countly] has queued. */
    fun assertQueueSizes(rq: Int, eq: Int, countly: Countly) {
        val store = countly.countlyStore!!
        assertEquals(rq, store.getRequests().size)
        assertEquals(eq, store.getEventQueueSize())
    }

    /** How many times [countly]'s health check counted the log code [code]. */
    fun logCode(countly: Countly, code: String): Int {
        val counter = countly.config!!.healthTracker as HealthCheckCounter
        return counter.snapshot().getJSONObject(HealthCheckCounter.requestKeyLogCodes).optInt(code)
    }

    /** How many times [countly]'s health check counted the [method] call of [area]. */
    fun usage(countly: Countly, area: String, method: String): Int {
        val counter = countly.config!!.healthTracker as HealthCheckCounter
        return counter.snapshot().getJSONObject(HealthCheckCounter.requestKeyMethodUsage).optJSONObject(area)?.optInt(method) ?: 0
    }

    /** The consent state a consent request carries, by feature name. */
    fun consentOf(request: Map<String, String>): Map<String, Boolean> {
        val consent = JSONObject(request.getValue("consent"))
        return consent.keys().asSequence().associateWith { consent.getBoolean(it) }
    }
}
