// The SDK connection test a live SDK behavior settings answer arms with its top level 'ct': one battery of
// parameterless GET probes against the endpoints of the server and the pages a web view loads from it, each row graded
// by whether the Countly application answered, and one 'ct_results' report queued under the device ID the test was
// armed for. The configuration module starts it; nothing about it is stored.
package ly.count.kmp.sdk

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.discard
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException

/**
 * Server armed connection test: a top level 'ct' on a live server config response runs one probe battery of
 * parameterless GETs and queues one 'ct_results' report. Nothing about it is persisted.
 */
internal class ModuleConnectionTest(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    /** A row of the report: the paths probed for one feature, and how their answers are graded. */
    internal class ProbeRow(
        /** The row's name in the report. */
        val feature: String,
        /** The ping and asset rows have no legitimate 4xx answer, so anything but a 2xx is a fault there. */
        val requiresSuccessStatus: Boolean,
        /**
         * Pages and assets a web view loads. A web view does not send the SDK's custom headers, so these rows are
         * probed without them, the way a web view reaches them.
         */
        val loadedByWebView: Boolean,
        /** The paths probed, relative to the server URL. */
        vararg val paths: String,
    )

    /** What one probe got, before grading. */
    internal class ProbeOutcome(
        /** The HTTP status, or 0 when no status could be read. */
        var status: Int = 0,
        var ms: Long = 0,
        /** [errorTimeout] or [errorTransport] when [status] is 0, otherwise null. */
        var failure: String? = null,
    )

    /** One graded row of the report. */
    internal class ResultRow(val feature: String) {
        var ok = false
        var status = 0
        var ms = 0L
        var error: String? = null
        var pathCount = 0
    }

    /** Issues one probe; tests swap the network out with their own. */
    internal fun interface ProbeTransport {
        /**
         * @param url the whole URL to probe
         * @param timeoutMs the most the whole request may take, connecting and reading included
         * @param cp the instance's processor, which reaches the server the way the instance's requests do
         * @param route the route [url] was made for, which the probe is sent on
         * @param loadedByWebView whether a web view loads [url], which is then probed without the custom request headers
         */
        suspend fun probe(url: String, timeoutMs: Int, cp: ConnectionProcessor, route: Route, loadedByWebView: Boolean): ProbeOutcome
    }

    private val batteryRunning = atomic(false)

    @Volatile
    private var halted = false

    //device ID changes with merge so far, and their number when the running battery was armed
    private val mergeCount = atomic(0)

    @Volatile
    private var mergesAtBatteryStart = 0

    // settable so tests can shrink the deadlines and swap the network out
    internal var perRequestTimeoutMs = DEFAULT_PER_REQUEST_TIMEOUT_MS
    internal var batteryCapExtraMs = BATTERY_CAP_EXTRA_MS
    internal var transport: ProbeTransport = HttpProbeTransport

    init {
        L.v("[ModuleConnectionTest] Initialising")
    }

    /** @return whether a battery is running */
    fun isBatteryRunning(): Boolean = batteryRunning.value

    /** @return how many times the device ID was changed with merge so far */
    fun mergesSoFar(): Int = mergeCount.value

    /**
     * Counts the device ID changes with merge, see [runBatteryAndReport].
     *
     * @param withoutMerge whether the device ID was changed without merge
     */
    override fun deviceIdChanged(withoutMerge: Boolean) {
        if (!withoutMerge) {
            mergeCount.incrementAndGet()
        }
    }

    override fun halt() {
        halted = true
    }

    /**
     * Runs the battery in the background and queues its report, unless the device ID is changed with merge in the
     * meantime, see [runBatteryAndReport]. Once per delivery: a delivery while a battery runs is ignored.
     *
     * @param scLatencyMs how long the configuration fetch that armed the test took, a negative value leaves the 'sc'
     * row out
     * @param armedForDeviceId the device ID the test was armed for, which the report is filed under; null files it
     * under the current one
     * @param mergesAtArming the merges counted when the arming fetch was made, so a merge since then drops the report
     */
    fun startBattery(scLatencyMs: Long, armedForDeviceId: String?, mergesAtArming: Int = mergeCount.value) {
        if (halted) {
            L.d("[ModuleConnectionTest] startBattery, module halted, ignoring")
            return
        }

        if (!configProvider.getNetworkingEnabled()) {
            L.d("[ModuleConnectionTest] startBattery, networking is disabled by server config, ignoring")
            return
        }

        if (!configProvider.getTrackingEnabled()) {
            L.w("[ModuleConnectionTest] startBattery, tracking is disabled by server config, so the report could not be queued, skipping the battery")
            return
        }

        if (!batteryRunning.compareAndSet(expect = false, update = true)) {
            L.d("[ModuleConnectionTest] startBattery, a battery is already running, ignoring this delivery")
            return
        }
        mergesAtBatteryStart = mergesAtArming

        L.i("[ModuleConnectionTest] startBattery, connection test armed by the server, running the probe battery")

        _cly.scope.launch {
            try {
                runBatteryAndReport(scLatencyMs, armedForDeviceId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                L.e("[ModuleConnectionTest] Battery failed unexpectedly, $t")
            } finally {
                batteryRunning.value = false
            }
        }
    }

    /**
     * Runs the battery and queues its report.
     *
     * @param scLatencyMs how long the configuration fetch that armed the test took, a negative value leaves the 'sc' row out
     * @param armedForDeviceId the device ID the test was armed for, which the report is filed under
     */
    private suspend fun runBatteryAndReport(scLatencyMs: Long, armedForDeviceId: String?) {
        val rows = runBattery(scLatencyMs)

        if (halted) {
            L.d("[ModuleConnectionTest] runBatteryAndReport, module halted during the battery, dropping the report")
            return
        }

        if (mergeCount.value != mergesAtBatteryStart) {
            //the merge cancelled the run on the server, and a report under the ID merged away would only recreate that user
            L.d("[ModuleConnectionTest] runBatteryAndReport, the device ID was changed with merge during the battery, dropping the report")
            return
        }

        val report = buildReport(rows)
        L.d("[ModuleConnectionTest] runBatteryAndReport, queueing report [$report]")
        if (!requestQueueProvider.sendConnectionTestResults(report, armedForDeviceId)) {
            L.w("[ModuleConnectionTest] runBatteryAndReport, the request queue refused the report, it is dropped")
        }
    }

    /**
     * Probes every row in table order, until the battery's deadline passes or the module is halted.
     *
     * @param scLatencyMs the measurement of the 'sc' row, a negative value leaves the row out
     * @return the graded rows; the rows the deadline passed before are marked [errorNotRun]
     */
    suspend fun runBattery(scLatencyMs: Long): List<ResultRow> {
        val serverUrl = baseInfoProvider.getServerURL()
        val cp = requestQueueProvider.createConnectionProcessor()

        val requestCount = ROWS.sumOf { it.paths.size }
        val capMs = requestCount.toLong() * perRequestTimeoutMs + batteryCapExtraMs
        val batteryStart = UtilsTime.getNanoTime()

        val results = ArrayList<ResultRow>(ROWS.size)
        for (row in ROWS) {
            if (halted) {
                break
            }

            if (row.paths.isEmpty()) {
                if (scLatencyMs >= 0) {
                    val sc = ResultRow(row.feature)
                    sc.ok = true
                    sc.status = HTTP_OK
                    sc.ms = scLatencyMs
                    results.add(sc)
                }
                continue
            }

            val elapsedMs = (UtilsTime.getNanoTime() - batteryStart) / 1_000_000L
            if (elapsedMs > capMs) {
                val notRun = ResultRow(row.feature)
                notRun.error = errorNotRun
                results.add(notRun)
                continue
            }

            results.add(probeRow(row, serverUrl, cp))
        }

        return results
    }

    private suspend fun probeRow(row: ProbeRow, serverUrl: String, cp: ConnectionProcessor): ResultRow {
        val result = ResultRow(row.feature)
        result.ok = true
        result.pathCount = row.paths.size

        for ((i, path) in row.paths.withIndex()) {
            //read once for the probe, whose URL is made for it and which is sent with its client
            val route = cp.routeInForce()
            val url = buildProbeUrl(route.urlToSendTo(serverUrl, baseInfoProvider.getServerURLOnion()), path, _cly.reportedTime.clockMs())
            val outcome = transport.probe(url, perRequestTimeoutMs, cp, route, row.loadedByWebView)
            result.ms += outcome.ms

            val failure = grade(outcome, row.requiresSuccessStatus)
            L.v("[ModuleConnectionTest] probeRow, [${row.feature}] $url -> status[${outcome.status}] ms[${outcome.ms}] failure[$failure]")

            if (i == 0) {
                //the row reports the first status observed, unless a failing path overrides it below
                result.status = outcome.status
            }

            if (failure != null && result.ok) {
                // first failing path decides the row's status and reason
                result.ok = false
                result.status = outcome.status
                result.error = failure
            }
        }

        return result
    }

    /**
     * Builds the report: the time, the SDK's identity and at most [MAX_ROWS] rows, kept within [MAX_REPORT_BYTES] by
     * dropping the reasons, all but "opaque", and then the last rows.
     *
     * @param rows the graded rows, in table order
     * @return the report as JSON text
     */
    fun buildReport(rows: List<ResultRow>): String {
        val report = JSONObject()
        val results = JSONArray()
        report.put("ts", _cly.reportedTime.clockMs())
        val sdk = JSONObject()
        sdk.put("name", _cly.COUNTLY_SDK_NAME)
        sdk.put("version", _cly.COUNTLY_SDK_VERSION_STRING)
        report.put("sdk", sdk)
        report.put("results", results)

        val rowLimit = minOf(rows.size, MAX_ROWS)
        for (i in 0 until rowLimit) {
            results.put(rowToJson(rows[i]))
        }

        if (utf8Length(report.toString()) > MAX_REPORT_BYTES) {
            L.w("[ModuleConnectionTest] buildReport, report is over the size cap, dropping error details")
            for (i in 0 until results.length()) {
                val row = results.getJSONObject(i)
                if (errorOpaque != row.optString("e")) {
                    row.remove("e")
                }
            }
        }

        while (utf8Length(report.toString()) > MAX_REPORT_BYTES && results.length() > 0) {
            L.w("[ModuleConnectionTest] buildReport, report is still over the size cap, dropping the last row")
            results.remove(results.length() - 1)
        }

        return report.toString()
    }

    /** The probe of the HTTP client, a bare GET sent through the instance's processor, see [ConnectionProcessor.probe]. */
    internal object HttpProbeTransport : ProbeTransport {
        //the body is read to its end so 'ms' covers the whole response, but a page can be large and only the status
        //matters, so the read stops here
        const val MAX_DRAIN_BYTES = 64 * 1024

        override suspend fun probe(url: String, timeoutMs: Int, cp: ConnectionProcessor, route: Route, loadedByWebView: Boolean): ProbeOutcome {
            val outcome = ProbeOutcome()
            val start = UtilsTime.getNanoTime()
            try {
                //the connect and read timeouts each bound only their own phase, so this ends a request that runs past its total
                withTimeout(timeoutMs.toLong()) {
                    cp.probe(url, timeoutMs, withCustomHeaders = !loadedByWebView, route) { response ->
                        outcome.status = response.status.value
                        drain(response)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                //a status that arrived in time stands, only the body was cut
                if (outcome.status == 0) {
                    outcome.failure = errorTimeout
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConnectTimeoutException) {
                outcome.status = 0
                outcome.failure = errorTimeout
            } catch (e: SocketTimeoutException) {
                outcome.status = 0
                outcome.failure = errorTimeout
            } catch (e: Exception) {
                outcome.status = 0
                outcome.failure = errorTransport
            } finally {
                outcome.ms = (UtilsTime.getNanoTime() - start) / 1_000_000L
            }
            return outcome
        }

        /** Reads the body, up to [MAX_DRAIN_BYTES], and discards it. */
        private suspend fun drain(response: HttpResponse) {
            try {
                response.bodyAsChannel().discard(MAX_DRAIN_BYTES.toLong())
            } catch (ignored: IOException) {
                // the status is already known, a body read failure changes nothing
            }
        }
    }

    internal companion object {
        const val keyResults = "ct_results"

        const val DEFAULT_PER_REQUEST_TIMEOUT_MS = 10_000
        const val BATTERY_CAP_EXTRA_MS = 30_000L
        const val MAX_ROWS = 32
        const val MAX_REPORT_BYTES = 8 * 1024
        const val MAX_ERROR_LENGTH = 256

        const val errorTimeout = "timeout"
        const val errorTransport = "transport error"
        const val errorRedirected = "redirected"
        const val errorNotRun = "not run: battery cap"

        //success qualifier of opaque (browser) probes, never produced here, but by cross SDK rule it survives the size cap
        const val errorOpaque = "opaque"

        private const val HTTP_OK = 200
        private const val HTTP_FORBIDDEN = 403

        /** Feature rows in report order. A row with no paths is the 'sc' row, measured from the fetch that armed the test. */
        val ROWS: Array<ProbeRow> = arrayOf(
            ProbeRow("core", true, false, "/o/ping"),
            ProbeRow("core-write", false, false, "/i"),
            ProbeRow("sc", false, false),
            ProbeRow("rc", false, false, "/o/sdk?method=rc"),
            ProbeRow("ab", false, false, "/o/sdk?method=ab_fetch_variants"),
            ProbeRow("feedback", false, false, "/o/sdk?method=feedback"),
            ProbeRow("feedback-widget", false, false, "/o/surveys/nps/widget", "/o/surveys/survey/widget", "/o/feedback/widget", "/o/surveys/rating/widget"),
            ProbeRow("feedback-submit", false, false, "/i/feedback/inputs"),
            ProbeRow("content", false, false, "/o/sdk/content"),
            ProbeRow("feedback-page", false, true, "/feedback/nps", "/feedback/survey", "/feedback/rating"),
            ProbeRow("feedback-assets", true, true, "/surveys/images/ct-probe.png", "/star-rating/images/ct-probe.png"),
            ProbeRow("content-page", false, true, "/_external/content/"),
        )

        /**
         * @return null when the Countly application answered, otherwise the 'e' reason
         */
        fun grade(outcome: ProbeOutcome, requiresSuccessStatus: Boolean): String? {
            val status = outcome.status
            if (status <= 0) {
                return outcome.failure ?: errorTransport
            }
            if (status in 200..299) {
                return null
            }
            if (status in 300..399) {
                return errorRedirected
            }
            //a 4xx other than 403 is the Countly application answering, unless this row has no legitimate 4xx answer
            if (!requiresSuccessStatus && status in 400..499 && status != HTTP_FORBIDDEN) {
                return null
            }
            return "HTTP $status"
        }

        /** Resolves a path against the configured URL (path prefix included) and appends the marker and [nowMs] as the cache buster. */
        fun buildProbeUrl(serverUrl: String, path: String, nowMs: Long): String {
            val base = serverUrl.trimEnd('/')
            val joined = if (path.startsWith("/")) base + path else "$base/$path"
            val separator = if (joined.contains("?")) "&" else "?"
            return joined + separator + "ct=1&_=" + nowMs
        }

        fun rowToJson(row: ResultRow): JSONObject {
            val json = JSONObject()
            json.put("f", row.feature)
            json.put("ok", row.ok)
            json.put("st", row.status)
            json.put("ms", row.ms)
            row.error?.let { error ->
                json.put("e", error.take(MAX_ERROR_LENGTH))
            }
            if (row.pathCount > 1) {
                json.put("n", row.pathCount)
            }
            return json
        }

        fun utf8Length(value: String): Int = value.encodeToByteArray().size
    }
}
