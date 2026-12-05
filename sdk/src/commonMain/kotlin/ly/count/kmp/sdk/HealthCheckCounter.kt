// The health check counters: what the SDK counts between health checks, how it is stored between
// runs, the JSON a health check request carries, and what a delivered health check takes away.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.math.min

/**
 * Counts what the next health check reports and keeps it in [storageProvider] between runs. Logs at
 * debug level only, as every warning and error is counted by this class.
 */
internal class HealthCheckCounter(
    private val storageProvider: StorageProvider,
    private val L: ModuleLog,
) : HealthTracker {
    private val lock = SynchronizedObject()

    var countLogWarning: Long = 0
        private set
    var countLogError: Long = 0
        private set
    var countBackoffRequest: Long = 0
        private set
    var statusCode: Int = -1
        private set
    var errorMessage: String = ""
        private set

    /** The longest run of backoffs in a row. */
    var consecutiveBackoffRequest: Int = 0
        private set

    /** The current run of backoffs in a row. Kept in memory only, so a restart ends it. */
    private var consecutiveBackoffRequestCounter = 0

    /** Method usage counts per feature area and method ("fu"), kept until a health check delivers them. */
    private val methodUsage = LinkedHashMap<String, MutableMap<String, Int>>()

    /** Log code counts ("lc"), kept until a health check delivers them. */
    private val logCodes = LinkedHashMap<String, Int>()

    @Volatile
    private var recordingStoppedForCrash = false

    /** Decides which method usage is counted. Until it is set, none is. */
    @Volatile
    var consentProvider: ConsentProvider? = null

    init {
        setupInitialCounters(storageProvider.getHealthCheckCounterState())
        val automaticCrashes = storageProvider.takeAutomaticCrashCount()
        if (automaticCrashes > 0) {
            synchronized(lock) {
                addUsage("crashes", "record:a", automaticCrashes)
            }
            saveState()
        }
    }

    /**
     * Adds the counters a previous run stored to the current ones. A stored state that is not valid
     * JSON is reset and reported as log code e503; stored values of the wrong type are ignored.
     *
     * @param initialState the stored state, empty when nothing was stored
     */
    private fun setupInitialCounters(initialState: String) {
        if (initialState.isEmpty()) {
            return
        }
        val jsonObject = try {
            JSONObject(initialState)
        } catch (e: JSONException) {
            clearAndSave()
            synchronized(lock) {
                addLogCode("e503", 1)
            }
            L.d("[HealthCheckCounter] Stored health check state could not be read and is reset, $e")
            return
        }
        synchronized(lock) {
            countLogWarning += optLong(jsonObject, keyLogWarning)
            countLogError += optLong(jsonObject, keyLogError)
            val storedStatusCode = jsonObject.opt(keyStatusCode)
            if (statusCode == -1 && storedStatusCode is Number) {
                statusCode = storedStatusCode.toInt()
            }
            val storedErrorMessage = jsonObject.opt(keyErrorMessage)
            if (errorMessage.isEmpty() && storedErrorMessage is String) {
                errorMessage = storedErrorMessage
            }
            countBackoffRequest += optLong(jsonObject, keyBackoffRequest)
            consecutiveBackoffRequest = max(consecutiveBackoffRequest.toLong(), optLong(jsonObject, keyConsecutiveBackoffRequest)).toInt()

            val storedUsage = jsonObject.optJSONObject(keyMethodUsage)
            if (storedUsage != null) {
                for (area in storedUsage.keys()) {
                    val methods = storedUsage.optJSONObject(area) ?: continue
                    for (method in methods.keys()) {
                        val count = methods.opt(method)
                        if (count is Number) {
                            addUsage(area, method, count.toInt())
                        }
                    }
                }
            }

            val storedCodes = jsonObject.optJSONObject(keyLogCodes)
            if (storedCodes != null) {
                for (code in storedCodes.keys()) {
                    val count = storedCodes.opt(code)
                    if (count is Number) {
                        addLogCode(code, count.toInt())
                    }
                }
            }
        }
        L.d("[HealthCheckCounter] Loaded initial health check state: [$jsonObject]")
    }

    override fun logWarning() {
        if (recordingStoppedForCrash) {
            return
        }
        synchronized(lock) {
            countLogWarning++
        }
    }

    override fun logError() {
        if (recordingStoppedForCrash) {
            return
        }
        synchronized(lock) {
            countLogError++
        }
    }

    /**
     * Keeps the last failed request: its status code, when it is between 1 and 999, and at most 1000
     * characters of its response.
     */
    override fun logFailedNetworkRequest(statusCode: Int, errorResponse: String?) {
        if (statusCode <= 0 || statusCode >= 1000) {
            return
        }
        val response = errorResponse ?: ""
        synchronized(lock) {
            this.statusCode = statusCode
            errorMessage = if (response.length > 1000) response.substring(0, 1000) else response
        }
    }

    /**
     * Counts a backoff of the request queue and extends the current run of backoffs in a row. The
     * longest run ("cbom") is raised right away, so no save has to end the run to keep it. Records log
     * code w320, and w321 when the backoff continues a run.
     */
    override fun logBackoffRequest() {
        synchronized(lock) {
            val continuesRun = consecutiveBackoffRequestCounter > 0
            countBackoffRequest++
            consecutiveBackoffRequestCounter++
            consecutiveBackoffRequest = max(consecutiveBackoffRequest, consecutiveBackoffRequestCounter)
            if (!recordingStoppedForCrash) {
                addLogCode("w320", 1)
                if (continuesRun) {
                    addLogCode("w321", 1)
                }
            }
        }
    }

    /**
     * Ends the current run of backoffs in a row, when a queued request was answered in time. The
     * longest run is already kept by [logBackoffRequest].
     */
    override fun logConsecutiveBackoffRequest() {
        synchronized(lock) {
            consecutiveBackoffRequestCounter = 0
        }
    }

    override fun recordUsage(area: String, method: String) {
        if (area.isEmpty() || method.isEmpty() || recordingStoppedForCrash) {
            return
        }
        if (!hasConsentForUsageArea(area)) {
            return
        }
        synchronized(lock) {
            addUsage(area, method, 1)
        }
    }

    override fun recordLogCode(code: String) {
        recordLogCode(code, 1)
    }

    override fun recordLogCode(code: String, count: Int) {
        if (code.isEmpty() || count <= 0 || recordingStoppedForCrash) {
            return
        }
        synchronized(lock) {
            addLogCode(code, count)
        }
    }

    override fun recordLogCode(code: String, area: String) {
        if (!hasConsentForUsageArea(area)) {
            return
        }
        recordLogCode(code, 1)
    }

    override fun stopRecordingForCrash() {
        recordingStoppedForCrash = true
    }

    /**
     * Whether the feature behind a method usage area has consent now. Knowing which methods an app
     * calls is itself tracking information, so a call of a feature without consent is not counted. An
     * unknown area is not counted either, and nothing is counted before there is a consent provider.
     * Each usage area is named after its consent feature.
     */
    private fun hasConsentForUsageArea(area: String): Boolean {
        val consent = consentProvider ?: return false
        return area in usageAreas && consent.getConsentSilently(area)
    }

    /** Adds to the count of a method, up to the cap a health check reports. Call while holding [lock]. */
    private fun addUsage(area: String, method: String, count: Int) {
        if (count <= 0) {
            return
        }
        val methods = methodUsage.getOrPut(area) { LinkedHashMap() }
        methods[method] = capped(methods[method], count)
    }

    /** Adds to the count of a log code, up to the cap a health check reports. Call while holding [lock]. */
    private fun addLogCode(code: String, count: Int) {
        if (count <= 0) {
            return
        }
        logCodes[code] = capped(logCodes[code], count)
    }

    override fun clearAndSave() {
        clearValues()
        storageProvider.setHealthCheckCounterState("")
    }

    /**
     * Persists the counters. The current run of backoffs in a row goes on, as "cbom" already holds the
     * longest run. The storage is written outside [lock], since the store records log codes while
     * holding its own lock.
     */
    override fun saveState() {
        val state = try {
            synchronized(lock) {
                JSONObject()
                    .put(keyLogWarning, countLogWarning)
                    .put(keyLogError, countLogError)
                    .put(keyStatusCode, statusCode)
                    .put(keyErrorMessage, errorMessage)
                    .put(keyBackoffRequest, countBackoffRequest)
                    .put(keyConsecutiveBackoffRequest, consecutiveBackoffRequest)
                    .put(keyMethodUsage, usageToJson())
                    .put(keyLogCodes, JSONObject(logCodes))
            }.toString()
        } catch (e: JSONException) {
            L.d("[HealthCheckCounter] Failed to save current state, $e")
            return
        }
        storageProvider.setHealthCheckCounterState(state)
    }

    /** The method usage counts as a JSON object. Call while holding [lock]. */
    private fun usageToJson(): JSONObject {
        val usage = JSONObject()
        for ((area, methods) in methodUsage) {
            usage.put(area, JSONObject(methods))
        }
        return usage
    }

    /** Sets every counter back, without touching storage. */
    internal fun clearValues() {
        synchronized(lock) {
            countLogWarning = 0
            countLogError = 0
            statusCode = -1
            errorMessage = ""
            countBackoffRequest = 0
            consecutiveBackoffRequest = 0
            consecutiveBackoffRequestCounter = 0
            methodUsage.clear()
            logCodes.clear()
        }
    }

    /**
     * The health check parameter as it is sent, taken from the current counters. "fu" and "lc" are
     * always present, empty when nothing was counted, so the server can tell an SDK that reports them
     * from one that does not. Later counting does not change the returned copy.
     */
    internal fun snapshot(): JSONObject {
        val jsonObject = JSONObject()
        try {
            synchronized(lock) {
                jsonObject.put(requestKeyErrorCount, countLogError)
                jsonObject.put(requestKeyWarningCount, countLogWarning)
                jsonObject.put(requestKeyStatusCode, statusCode)
                jsonObject.put(requestKeyRequestError, errorMessage)
                jsonObject.put(requestKeyBackoffRequest, countBackoffRequest)
                jsonObject.put(requestKeyConsecutiveBackoffRequest, consecutiveBackoffRequest)
                jsonObject.put(requestKeyMethodUsage, usageToJson())
                jsonObject.put(requestKeyLogCodes, JSONObject(logCodes))
            }
        } catch (e: JSONException) {
            L.d("[HealthCheckCounter] Failed to create the health check snapshot, $e")
        }
        return jsonObject
    }

    /**
     * Takes away what a health check the server accepted reported, so what was counted while it was
     * on its way is reported next time, and stores the rest. The last failed request and the longest
     * backoff run are cleared only when they did not change since.
     *
     * @param sent the snapshot the delivered health check was built from
     */
    internal fun clearSentValues(sent: JSONObject) {
        synchronized(lock) {
            countLogError = max(0L, countLogError - sent.optLong(requestKeyErrorCount, 0L))
            countLogWarning = max(0L, countLogWarning - sent.optLong(requestKeyWarningCount, 0L))
            countBackoffRequest = max(0L, countBackoffRequest - sent.optLong(requestKeyBackoffRequest, 0L))
            if (consecutiveBackoffRequest == sent.optInt(requestKeyConsecutiveBackoffRequest, -1)) {
                consecutiveBackoffRequest = 0
            }
            if (statusCode == sent.optInt(requestKeyStatusCode, -2) && errorMessage == sent.optString(requestKeyRequestError, "")) {
                statusCode = -1
                errorMessage = ""
            }

            val sentUsage = sent.optJSONObject(requestKeyMethodUsage)
            if (sentUsage != null) {
                for (area in sentUsage.keys()) {
                    val sentMethods = sentUsage.optJSONObject(area) ?: continue
                    val counted = methodUsage[area] ?: continue
                    for (method in sentMethods.keys()) {
                        counted.takeAway(method, sentMethods.optInt(method, 0))
                    }
                    if (counted.isEmpty()) {
                        methodUsage.remove(area)
                    }
                }
            }

            val sentCodes = sent.optJSONObject(requestKeyLogCodes)
            if (sentCodes != null) {
                for (code in sentCodes.keys()) {
                    logCodes.takeAway(code, sentCodes.optInt(code, 0))
                }
            }
        }
        saveState()
    }

    /** Takes [sent] away from the count of [key], removing the key when nothing is left. */
    private fun MutableMap<String, Int>.takeAway(key: String, sent: Int) {
        val left = (this[key] ?: 0) - sent
        if (left > 0) {
            this[key] = left
        } else {
            remove(key)
        }
    }

    /** The URL-encoded "&hc=" request parameter for [snapshot], see [snapshot]. */
    internal fun createRequestParam(snapshot: JSONObject): String =
        "&hc=" + UtilsNetworking.urlEncodeString(snapshot.toString())

    companion object {
        /** The highest count a health check reports for a method or a log code. */
        const val countCap = 65535

        /** The usage areas whose method calls are counted, each named after its consent feature. */
        private val usageAreas = setOf("sessions", "events", "views", "crashes")

        private const val keyLogError = "LErr"
        private const val keyLogWarning = "LWar"
        private const val keyStatusCode = "RStatC"
        private const val keyErrorMessage = "REMsg"
        private const val keyBackoffRequest = "BReq"
        private const val keyConsecutiveBackoffRequest = "CBReq"
        private const val keyMethodUsage = "MU"
        private const val keyLogCodes = "LC"

        const val requestKeyErrorCount = "el"
        const val requestKeyWarningCount = "wl"
        const val requestKeyStatusCode = "sc"
        const val requestKeyRequestError = "em"
        const val requestKeyBackoffRequest = "bom"
        const val requestKeyConsecutiveBackoffRequest = "cbom"
        const val requestKeyMethodUsage = "fu"
        const val requestKeyLogCodes = "lc"

        private fun optLong(jsonObject: JSONObject, key: String): Long = (jsonObject.opt(key) as? Number)?.toLong() ?: 0L

        /** [current] plus [count], at most [countCap]. */
        private fun capped(current: Int?, count: Int): Int = min((current ?: 0).toLong() + count, countCap.toLong()).toInt()
    }
}
