// Tests for the SDK connection test that a live SDK behavior settings answer arms with its top level 'ct': the probe
// battery against the server's endpoints, how each probe is graded, the one 'ct_results' report it queues and under
// which device ID, when no battery runs at all, and the report's caps, the probe URLs and the reading of the flag.
// Probes and reports go through the real request queue to a TestServer whose route answers as a Countly server does.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.io.IOException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.ktor.client.request.HttpResponseData as EngineResponse

class ModuleConnectionTestTests {
    private var testServer: TestServer? = null

    /** Answers for the probes of a path, in place of the healthy server's. */
    private val probeOverrides = HashMap<String, suspend MockRequestHandleScope.() -> EngineResponse>()

    /** While set, the behavior settings requests wait for it, as if the server had not answered yet. */
    private var settingsHold: CompletableDeferred<Unit>? = null

    @AfterTest
    fun tearDown() {
        restoreSystemTime()
    }

    // ================ Full flow ================

    /**
     * A healthy server behind a path prefix. The armed flag on the live settings answer runs all twelve rows, every
     * probe is a parameterless GET resolved against the prefixed URL, the SDK's own endpoints carry its custom headers
     * while the pages and assets a web view loads carry none, the report is one request of its own with the SDK's
     * identity, its rows are in table order, and the flag never reaches the stored settings.
     */
    @Test
    fun armed_healthyServer_reportsAllRowsReachable() = runCountlyTest {
        answerSettings("1", """{"tracking":true,"vt":false}""")
        val countly = Countly().init(config().addCustomNetworkRequestHeaders(mapOf("X-Countly-Test" to "yes")))
        runCurrent()

        val report = reports().single()
        assertTrue(report.getLong("ts") > 0)
        assertEquals(countly.COUNTLY_SDK_NAME, report.getJSONObject("sdk").getString("name"))
        assertEquals(countly.COUNTLY_SDK_VERSION_STRING, report.getJSONObject("sdk").getString("version"))
        assertRowOrder(report)

        val rows = rowsByFeature(report)
        assertRow(rows.getValue("core"), true, 200, null, null)
        assertRow(rows.getValue("core-write"), true, 400, null, null)
        assertRow(rows.getValue("sc"), true, 200, null, null)
        assertRow(rows.getValue("rc"), true, 400, null, null)
        assertRow(rows.getValue("ab"), true, 400, null, null)
        assertRow(rows.getValue("feedback"), true, 400, null, null)
        assertRow(rows.getValue("feedback-widget"), true, 400, null, 4)
        assertRow(rows.getValue("feedback-submit"), true, 400, null, null)
        assertRow(rows.getValue("content"), true, 400, null, null)
        assertRow(rows.getValue("feedback-page"), true, 200, null, 3)
        assertRow(rows.getValue("feedback-assets"), true, 200, null, 2)
        assertRow(rows.getValue("content-page"), true, 200, null, null)

        val probes = probes()
        assertEquals(probesPerBattery, probes.size)
        for (probe in probes) {
            assertEquals("GET", probe.method)
            assertTrue(probe.path.startsWith("$prefix/"), probe.path)
            assertEquals("1", probe.params["ct"], probe.query)
            assertTrue(probe.params.containsKey("_"), probe.query)
            assertFalse(probe.params.containsKey("app_key"), probe.query)
            assertFalse(probe.params.containsKey("device_id"), probe.query)
            if (isWebViewPath(probe.path)) {
                assertNull(header(probe, "X-Countly-Test"), probe.path)
            } else {
                assertEquals("yes", header(probe, "X-Countly-Test"), probe.path)
            }
            assertEquals(0, probe.body.size)
        }
        val probedPaths = probes.map { it.path }
        for (row in ModuleConnectionTest.ROWS) {
            for (path in row.paths) {
                assertTrue(prefix + path.substringBefore('?') in probedPaths, path)
            }
        }
        //method selectors survive as routing details
        assertTrue(probes.any { it.path == "$prefix/o/sdk" && it.query.startsWith("method=rc&") })

        //the report is its own request with the normal identity parameters and the custom header
        val reportRequest = reportRequests().single()
        assertEquals("appKeyCt", reportRequest.params["app_key"])
        assertEquals("deviceCt", reportRequest.params["device_id"])
        assertEquals(countly.COUNTLY_SDK_VERSION_STRING, reportRequest.params["sdk_version"])
        assertFalse(reportRequest.params.containsKey("events"))
        assertFalse(reportRequest.params.containsKey("begin_session"))
        assertEquals("yes", header(reportRequest, "X-Countly-Test"))

        //the flag was stripped before the settings were stored, and the rest of them still applied
        val stored = countly.countlyStore!!.getServerConfig()!!
        assertFalse(stored.contains("\"ct\""), stored)
        assertFalse(countly.moduleConfiguration!!.getViewTrackingEnabled())
        assertFalse(countly.moduleConnectionTest!!.isBatteryRunning())
        countly.halt()
    }

    /**
     * A broken server: each failure class is graded to its own reason, a redirect is read as a 3xx and never followed,
     * ping and the asset row need a real 2xx, and a row of several paths keeps probing after its first failure while
     * reporting the first failing status.
     */
    @Test
    fun armed_brokenServer_gradesEachFailure() = runCountlyTest {
        probeOverrides["$prefix/o/ping"] = { json(404, """{"result":"DB Error"}""") }
        probeOverrides["$prefix/i"] = { respond("forbidden", HttpStatusCode.Forbidden) }
        probeOverrides["$prefix/o/sdk"] = { json(500, """{"result":"boom"}""") }
        probeOverrides["$prefix/o/surveys/survey/widget"] = { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "$prefix/o/ping")) }
        //a later failing path of the same row does not change what the first one decided
        probeOverrides["$prefix/o/surveys/rating/widget"] = { json(500, """{"result":"boom"}""") }
        probeOverrides["$prefix/star-rating/images/ct-probe.png"] = { respond("nope", HttpStatusCode.NotFound) }
        probeOverrides["$prefix/feedback/rating"] = { respond("bad gateway", HttpStatusCode.BadGateway) }
        answerSettings("true")
        val countly = Countly().init(config())
        runCurrent()

        val report = reports().single()
        assertRowOrder(report)
        val rows = rowsByFeature(report)
        assertRow(rows.getValue("core"), false, 404, "HTTP 404", null)
        assertRow(rows.getValue("core-write"), false, 403, "HTTP 403", null)
        assertRow(rows.getValue("sc"), true, 200, null, null)
        //every /o/sdk selector shares the 500
        assertRow(rows.getValue("rc"), false, 500, "HTTP 500", null)
        assertRow(rows.getValue("ab"), false, 500, "HTTP 500", null)
        assertRow(rows.getValue("feedback"), false, 500, "HTTP 500", null)
        assertRow(rows.getValue("feedback-widget"), false, 302, "redirected", 4)
        assertRow(rows.getValue("feedback-submit"), true, 400, null, null)
        assertRow(rows.getValue("content"), true, 400, null, null)
        assertRow(rows.getValue("feedback-page"), false, 502, "HTTP 502", 3)
        assertRow(rows.getValue("feedback-assets"), false, 404, "HTTP 404", 2)
        assertRow(rows.getValue("content-page"), true, 200, null, null)

        //every probe still went out, rows of several paths do not stop at their first failure, and the redirect was
        //not followed: ping was asked once, by its own row
        assertEquals(probesPerBattery, probes().size)
        assertEquals(1, probes().count { it.path == "$prefix/o/ping" })
        countly.halt()
    }

    /**
     * No flag, a zero, a false, an empty string, "0" and "false" all mean nothing is armed: no probe goes out and no
     * report is queued, while the settings themselves still apply.
     */
    @Test
    fun notArmed_variants_doNothing() = runCountlyTest {
        for (variant in listOf(null, "0", "false", "\"\"", "\"0\"", "\"false\"")) {
            testServer = null
            answerSettings(variant, """{"vt":false}""")
            val countly = Countly().init(config())
            runCurrent()

            assertEquals(0, probes().size, "variant $variant")
            assertEquals(0, reports().size, "variant $variant")
            assertFalse(countly.moduleConnectionTest!!.isBatteryRunning(), "variant $variant")
            assertFalse(countly.moduleConfiguration!!.getViewTrackingEnabled(), "variant $variant")
            val stored = countly.countlyStore!!.getServerConfig()!!
            assertFalse(stored.contains("\"ct\""), stored)
            countly.halt()
        }
    }

    /**
     * The settings answer that arms the test also turns networking or tracking off. Without networking an operator who
     * turned it off gets no probe traffic; without tracking the queue would refuse the report, so probing would be
     * wasted, and a warning says so. Either way no battery runs and nothing is reported.
     */
    @Test
    fun armed_networkingOrTrackingDisabled_skipsBattery() = runCountlyTest {
        val trackingWarning = "[ModuleConnectionTest] startBattery, tracking is disabled by server config, so the report could not be queued, skipping the battery"
        for (innerConfig in listOf("""{"networking":false}""", """{"tracking":false}""")) {
            testServer = null
            val log = LogRecorder()
            answerSettings("1", innerConfig)
            val countly = Countly().init(config().setLogListener(log))
            runCurrent()

            assertEquals(0, probes().size, innerConfig)
            assertEquals(0, reports().size, innerConfig)
            assertEquals(0, TestUtils.getCurrentRQ(countly, resultsTag).size, innerConfig)
            assertFalse(countly.moduleConnectionTest!!.isBatteryRunning(), innerConfig)
            assertEquals(innerConfig.contains("networking"), !countly.moduleConfiguration!!.getNetworkingEnabled(), innerConfig)
            assertEquals(innerConfig.contains("tracking"), !countly.moduleConfiguration!!.getTrackingEnabled(), innerConfig)
            assertEquals(innerConfig.contains("tracking"), log.has(ModuleLog.LogLevel.Warning, trackingWarning), innerConfig)
            countly.halt()
        }
    }

    /**
     * The server armed the test for the user the settings were fetched for. When the app switches to another user
     * while the battery runs, the report still goes out under the device ID it was armed for, the only one the server
     * accepts it for.
     */
    @Test
    fun report_isFiledUnderTheDeviceIdTheTestWasArmedFor() = runCountlyTest {
        answerSettings(null)
        val config = config()
        val countly = Countly().init(config)
        runCurrent()
        val transport = GatedTransport(400)
        countly.moduleConnectionTest!!.transport = transport
        answerSettings("1")
        countly.moduleConfiguration!!.fetchConfigFromServer(config)
        runCurrent()
        assertEquals(1, transport.probes, "the battery waits in its first probe")

        answerSettings(null)
        countly.deviceId().changeWithoutMerge("deviceCtNext")
        transport.gate.complete(Unit)
        runCurrent()

        val reportRequest = reportRequests().single()
        assertEquals("deviceCt", reportRequest.params["device_id"])
        assertEquals("appKeyCt", reportRequest.params["app_key"])
        assertEquals("deviceCtNext", countly.deviceId().getID())
        assertEquals(probesPerBattery, transport.probes)
        countly.halt()
    }

    /**
     * The test is armed for the device the settings were fetched for. When the app switches to another user without
     * merge while that fetch is on its way, the battery still runs and its report goes under the device ID of the fetch.
     */
    @Test
    fun report_isFiledUnderTheFetchTimeDeviceId_whenTheIdChangesWithoutMergeDuringTheFetch() = runCountlyTest {
        //the fetch made at init arms the test, any fetch after it does not
        answerSettings("1")
        answerSettings(null)
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()

        countly.deviceId().changeWithoutMerge("deviceCtNext")
        settingsHold!!.complete(Unit)
        runCurrent()

        val reportRequest = reportRequests().single()
        assertEquals("deviceCt", reportRequest.params["device_id"])
        assertEquals("deviceCtNext", countly.deviceId().getID())
        assertEquals(probesPerBattery, probes().size)
        countly.halt()
    }

    /**
     * A merge while the arming fetch is on its way folds the armed user into the merged one on the server. The battery
     * does not run, so no report can create that user again.
     */
    @Test
    fun battery_isSkippedWhenTheIdIsMergedDuringTheFetch() = runCountlyTest {
        answerSettings("1")
        answerSettings(null)
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()

        countly.deviceId().changeWithMerge("deviceCtMerged")
        settingsHold!!.complete(Unit)
        runCurrent()

        assertFalse(countly.moduleConnectionTest!!.isBatteryRunning())
        assertEquals(0, reports().size)
        assertEquals(0, TestUtils.getCurrentRQ(countly, resultsTag).size)
        assertEquals(0, probes().size)
        countly.halt()
    }

    /**
     * A merge during the battery folds the armed user into the merged one on the server, which cancels the run. A
     * report under the device ID before the merge would only create that user again, so it is dropped.
     */
    @Test
    fun report_isDroppedWhenTheDeviceIdIsMergedDuringTheBattery() = runCountlyTest {
        answerSettings(null)
        val config = config()
        val countly = Countly().init(config)
        runCurrent()
        val transport = GatedTransport(400)
        countly.moduleConnectionTest!!.transport = transport
        answerSettings("1")
        countly.moduleConfiguration!!.fetchConfigFromServer(config)
        runCurrent()
        assertEquals(1, transport.probes, "the battery waits in its first probe")

        answerSettings(null)
        countly.deviceId().changeWithMerge("deviceCtMerged")
        transport.gate.complete(Unit)
        runCurrent()

        assertFalse(countly.moduleConnectionTest!!.isBatteryRunning())
        assertEquals(0, reports().size)
        assertEquals(0, TestUtils.getCurrentRQ(countly, resultsTag).size)
        assertEquals(probesPerBattery, transport.probes)
        assertEquals("deviceCtMerged", countly.deviceId().getID())
        countly.halt()
    }

    /**
     * The connect and read timeouts each bound one phase only, so a body that keeps trickling in never trips them. The
     * probe still ends at its total budget: the status had arrived in time, so the row is reachable, and its time is
     * the budget rather than the many seconds the whole body would take.
     */
    @Test
    fun probe_slowBodyIsCutAtTheTotalBudget() = runCountlyTest {
        probeOverrides["$prefix/_external/content/"] = {
            val body = ByteChannel(autoFlush = true)
            backgroundScope.launch {
                try {
                    repeat(64) {
                        body.writeFully(ByteArray(1024) { 'a'.code.toByte() })
                        delay(500)
                    }
                    body.flushAndClose()
                } catch (ignored: IOException) {
                    //the client stops reading at the budget, after which the writes fail
                }
            }
            respond(body, HttpStatusCode.OK)
        }
        val countly = initArmedByHand(perRequestTimeoutMs = 2000)

        advanceTimeBy(2001)
        runCurrent()

        val rows = rowsByFeature(reports().single())
        val contentPage = rows.getValue("content-page")
        assertRow(contentPage, true, 200, null, null)
        assertEquals(2000L, contentPage.getLong("ms"))
        assertRow(rows.getValue("core"), true, 200, null, null)
        countly.halt()
    }

    /**
     * The server is unreachable: every probed row is a transport error with status 0, the sc row still carries its
     * measurement, and the report is queued, where it stays since it cannot be sent either.
     */
    @Test
    fun armed_serverDown_reportsTransportErrorsAndQueuesReport() = runCountlyTest {
        answerSettings("1")
        server().route = { request ->
            //only the settings fetch gets through, so that the test is armed
            if (request.params["method"] == "sc") null else throw IOException("connection refused")
        }
        val countly = Countly().init(config())
        runCurrent()

        val queuedReports = TestUtils.getCurrentRQ(countly, resultsTag)
        val queued = queuedReports.single()
        assertEquals("appKeyCt", queued["app_key"])
        assertEquals("deviceCt", queued["device_id"])
        val report = JSONObject(queued.getValue(ModuleConnectionTest.keyResults))
        assertRowOrder(report)

        val rows = rowsByFeature(report)
        for (feature in expectedOrder) {
            val row = rows.getValue(feature)
            if (feature == "sc") {
                assertRow(row, true, 200, null, null)
                continue
            }
            assertFalse(row.getBoolean("ok"), feature)
            assertEquals(0, row.getInt("st"), feature)
            assertEquals("transport error", row.getString("e"), feature)
        }
        assertEquals(4, rows.getValue("feedback-widget").getInt("n"))
        assertEquals(2, rows.getValue("feedback-assets").getInt("n"))
        countly.halt()
    }

    /**
     * An endpoint that takes the connection but never answers: the probe's budget turns into a "timeout" row with
     * status 0 and the budget as its time, while the other rows are unaffected.
     */
    @Test
    fun armed_silentEndpoint_reportsTimeout() = runCountlyTest {
        probeOverrides["$prefix/o/sdk/content"] = { awaitCancellation() }
        val countly = initArmedByHand(perRequestTimeoutMs = 2000)

        advanceTimeBy(2001)
        runCurrent()

        val rows = rowsByFeature(reports().single())
        val content = rows.getValue("content")
        assertRow(content, false, 0, "timeout", null)
        assertEquals(2000L, content.getLong("ms"))
        assertRow(rows.getValue("core"), true, 200, null, null)
        assertRow(rows.getValue("content-page"), true, 200, null, null)
        countly.halt()
    }

    /**
     * A connection the HTTP client gives up on for its own connect or read timeout is graded a timeout too, not a
     * transport error.
     */
    @Test
    fun probe_clientTimeouts_areGradedTimeout() = runCountlyTest {
        probeOverrides["$prefix/i"] = { throw ConnectTimeoutException("connect timed out") }
        probeOverrides["$prefix/o/sdk/content"] = { throw SocketTimeoutException("read timed out") }
        answerSettings("1")
        val countly = Countly().init(config())
        runCurrent()

        val rows = rowsByFeature(reports().single())
        assertRow(rows.getValue("core-write"), false, 0, "timeout", null)
        assertRow(rows.getValue("content"), false, 0, "timeout", null)
        assertRow(rows.getValue("core"), true, 200, null, null)
        countly.halt()
    }

    /**
     * Only the start of a body is read, up to 64 KB: a page larger than that, whose rest never comes, is done once that
     * much has arrived, rather than at the budget.
     */
    @Test
    fun probe_bodyIsReadOnlyUpToTheDrainLimit() = runCountlyTest {
        probeOverrides["$prefix/_external/content/"] = {
            val body = ByteChannel(autoFlush = true)
            backgroundScope.launch {
                try {
                    body.writeFully(ByteArray(ModuleConnectionTest.HttpProbeTransport.MAX_DRAIN_BYTES) { 'a'.code.toByte() })
                    //the rest of the page never comes
                    awaitCancellation()
                } catch (ignored: IOException) {
                    //the client stops reading at the limit, after which the channel is cancelled
                }
            }
            respond(body, HttpStatusCode.OK)
        }
        val countly = initArmedByHand(perRequestTimeoutMs = 2000)

        val contentPage = rowsByFeature(reports().single()).getValue("content-page")
        assertRow(contentPage, true, 200, null, null)
        assertEquals(0L, contentPage.getLong("ms"))
        countly.halt()
    }

    /** The sc row reports how long the settings fetch that armed the test took. */
    @Test
    fun scRow_carriesTheLatencyOfTheArmingFetch() = runCountlyTest {
        answerSettings("1")
        server().onRequest = { request ->
            if (request.params["method"] == "sc") {
                delay(750)
            }
        }
        val countly = Countly().init(config())
        runCurrent()
        advanceTimeBy(751)
        runCurrent()

        assertRow(rowsByFeature(reports().single()).getValue("sc"), true, 200, null, null)
        assertEquals(750L, rowsByFeature(reports().single()).getValue("sc").getLong("ms"))
        countly.halt()
    }

    // ================ Battery control ================

    /**
     * One battery at a time: an armed delivery while one is running is ignored, but a delivery after it finished runs
     * again, since a delivery again means the server never got the first report.
     */
    @Test
    fun startBattery_secondDeliveryIgnoredWhileRunning_reRunsAfterCompletion() = runCountlyTest {
        val countly = initWithoutBattery()
        val module = countly.moduleConnectionTest!!
        val transport = GatedTransport(400)
        module.transport = transport

        module.startBattery(12, null)
        runCurrent()
        assertEquals(1, transport.probes)
        assertTrue(module.isBatteryRunning())

        module.startBattery(13, null)
        module.startBattery(14, null)
        runCurrent()
        assertEquals(1, transport.probes)

        transport.gate.complete(Unit)
        runCurrent()
        assertFalse(module.isBatteryRunning())
        assertEquals(probesPerBattery, transport.probes)
        assertEquals(12L, rowsByFeature(reports().single()).getValue("sc").getLong("ms"))

        //a delivery after the battery finished runs again
        val second = GatedTransport(400)
        second.gate.complete(Unit)
        module.transport = second
        module.startBattery(99, null)
        runCurrent()
        assertFalse(module.isBatteryRunning())
        assertEquals(probesPerBattery, second.probes)
        assertEquals(2, reports().size)
        assertEquals(99L, rowsByFeature(reports().last()).getValue("sc").getLong("ms"))
        countly.halt()
    }

    /**
     * Halting the module during a battery stops it at the next row and drops the report instead of queueing it into a
     * stopped instance, and a later delivery to the halted module is refused.
     */
    @Test
    fun halt_duringBattery_dropsReport() = runCountlyTest {
        val countly = initWithoutBattery()
        val module = countly.moduleConnectionTest!!
        val transport = GatedTransport(400)
        module.transport = transport

        module.startBattery(5, null)
        runCurrent()
        module.halt()
        transport.gate.complete(Unit)
        runCurrent()

        assertFalse(module.isBatteryRunning())
        assertEquals(0, TestUtils.getCurrentRQ(countly, resultsTag).size)
        assertEquals(0, reports().size)
        //the first row has one path, the battery stops before the second
        assertEquals(1, transport.probes)

        module.startBattery(6, null)
        //a halted module does not start a battery at all
        assertFalse(module.isBatteryRunning())
        runCurrent()
        assertEquals(0, TestUtils.getCurrentRQ(countly, resultsTag).size)
        assertEquals(1, transport.probes)
        countly.halt()
        assertNull(countly.moduleConnectionTest)
    }

    /**
     * The battery's deadline: with a tiny budget per request and a slow transport, the rows the deadline passes before
     * are reported as "not run: battery cap" with status 0, in table order, and the report still goes out.
     */
    @Test
    fun batteryCap_marksUnreachedRowsNotRun() = runCountlyTest {
        val countly = initWithoutBattery()
        val module = countly.moduleConnectionTest!!
        module.perRequestTimeoutMs = 20
        module.batteryCapExtraMs = 0
        //cap = 17 * 20 + 0 = 340 ms against 120 ms probes: the first rows start, the later ones never fit
        module.transport = ModuleConnectionTest.ProbeTransport { url, _, _, _, _ ->
            delay(120)
            //ping and the asset routes need a 2xx to be graded reachable
            ModuleConnectionTest.ProbeOutcome(status = if (url.contains("/o/ping") || url.contains(".png")) 200 else 400, ms = 120)
        }

        val rows = module.runBattery(7)
        assertEquals(12, rows.size)
        assertEquals("core", rows[0].feature)
        assertTrue(rows[0].ok)
        assertEquals("core-write", rows[1].feature)
        assertTrue(rows[1].ok)
        assertEquals("sc", rows[2].feature)
        assertEquals(7L, rows[2].ms)

        var sawNotRun = false
        for (i in 3 until rows.size) {
            val row = rows[i]
            assertEquals(expectedOrder[i], row.feature)
            if (sawNotRun) {
                assertEquals(ModuleConnectionTest.errorNotRun, row.error, row.feature)
            }
            if (row.error == ModuleConnectionTest.errorNotRun) {
                sawNotRun = true
                assertFalse(row.ok)
                assertEquals(0, row.status)
                assertEquals(0L, row.ms)
            }
        }
        assertTrue(sawNotRun)
        assertEquals("not run: battery cap", rows[11].error)

        //a row that did not run is written with ok, st, ms and e, and no n
        val json = ModuleConnectionTest.rowToJson(rows[11])
        assertFalse(json.getBoolean("ok"))
        assertEquals(0, json.getInt("st"))
        assertEquals("not run: battery cap", json.getString("e"))
        assertFalse(json.has("n"))
        countly.halt()
    }

    /** The battery's deadline adds the extra allowance to the per-request budgets, so a battery within it runs every row. */
    @Test
    fun batteryCap_includesTheExtraAllowance() = runCountlyTest {
        val countly = initWithoutBattery()
        val module = countly.moduleConnectionTest!!
        module.perRequestTimeoutMs = 20
        module.batteryCapExtraMs = 5_000
        //cap = 17 * 20 + 5000 = 5340 ms against 17 probes of 120 ms
        module.transport = ModuleConnectionTest.ProbeTransport { _, _, _, _, _ ->
            delay(120)
            ModuleConnectionTest.ProbeOutcome(status = 200, ms = 120)
        }

        val rows = module.runBattery(7)
        assertEquals(expectedOrder, rows.map { it.feature })
        for (row in rows) {
            assertTrue(row.ok, row.feature)
            assertNull(row.error, row.feature)
        }
        countly.halt()
    }

    // ================ Multi instance ================

    /**
     * Two named instances against two path prefixes on the same server, both armed: each runs its own battery against
     * its own URL and reports through its own queue with its own identity.
     */
    @Test
    fun multiInstance_eachArmedInstanceRunsAndReportsIndependently() = runCountlyTest {
        val prefixA = "/tenantA"
        val prefixB = "/tenantB"
        server().route = { request ->
            val path = request.path
            when {
                isSdkRequest(request) -> null
                path.startsWith("$prefixB/o/ping") -> json(404, """{"result":"DB Error"}""")
                path.endsWith("/o/ping") -> json(200, TestServer.SUCCESS)
                path.endsWith("/ct-probe.png") || path.contains("/feedback/") || path.endsWith("/_external/content/") -> respond("ok")
                else -> json(400, missingParameter)
            }
        }
        answerSettings("1", serverPrefix = prefixA)
        answerSettings("1", serverPrefix = prefixB)

        //named, so that each keeps its requests under its own namespace
        val a = Countly.instance("ctA").init(config(deviceId = "deviceA", appKey = "appKeyA", serverPrefix = prefixA))
        val b = Countly.instance("ctB").init(config(deviceId = "deviceB", appKey = "appKeyB", serverPrefix = prefixB))
        try {
            runCurrent()
            assertBothInstancesReported(prefixA, prefixB)
            assertEquals(0, TestUtils.getCurrentRQ(a, resultsTag).size)
            assertEquals(0, TestUtils.getCurrentRQ(b, resultsTag).size)
        } finally {
            Countly.removeInstance("ctA")
            Countly.removeInstance("ctB")
        }
    }

    private fun assertBothInstancesReported(prefixA: String, prefixB: String) {

        assertEquals(2, reports().size)
        val probes = probes()
        assertEquals(2 * probesPerBattery, probes.size)
        assertEquals(probesPerBattery, probes.count { it.path.startsWith("$prefixA/") })
        assertEquals(probesPerBattery, probes.count { it.path.startsWith("$prefixB/") })

        val reportA = reportRequests().single { it.params["app_key"] == "appKeyA" }
        assertEquals("deviceA", reportA.params["device_id"])
        assertTrue(reportA.path.startsWith("$prefixA/i"), reportA.path)
        val reportB = reportRequests().single { it.params["app_key"] == "appKeyB" }
        assertEquals("deviceB", reportB.params["device_id"])
        assertTrue(reportB.path.startsWith("$prefixB/i"), reportB.path)

        val resultsA = JSONObject(reportA.params.getValue(ModuleConnectionTest.keyResults))
        val resultsB = JSONObject(reportB.params.getValue(ModuleConnectionTest.keyResults))
        assertRowOrder(resultsA)
        assertRowOrder(resultsB)
        assertRow(rowsByFeature(resultsA).getValue("core"), true, 200, null, null)
        assertRow(rowsByFeature(resultsB).getValue("core"), false, 404, "HTTP 404", null)
    }

    // ================ Pure logic ================

    /** The grading table, including the strict 2xx rule of the ping and asset rows. */
    @Test
    fun grade_followsSpecTable() {
        //status, failure, strict, expected reason (null = reachable)
        val cases = listOf<List<Any?>>(
            listOf(200, null, false, null),
            listOf(204, null, false, null),
            listOf(400, null, false, null),
            listOf(404, null, false, null),
            listOf(403, null, false, "HTTP 403"),
            listOf(500, null, false, "HTTP 500"),
            listOf(502, null, false, "HTTP 502"),
            listOf(301, null, false, "redirected"),
            listOf(302, null, false, "redirected"),
            listOf(307, null, false, "redirected"),
            listOf(0, "timeout", false, "timeout"),
            listOf(0, "transport error", false, "transport error"),
            listOf(0, null, false, "transport error"),
            listOf(100, null, false, "HTTP 100"),
            //strict rows
            listOf(200, null, true, null),
            listOf(400, null, true, "HTTP 400"),
            listOf(404, null, true, "HTTP 404"),
            listOf(403, null, true, "HTTP 403"),
            listOf(302, null, true, "redirected"),
            listOf(0, "timeout", true, "timeout"),
        )
        for ((status, failure, strict, expected) in cases) {
            val outcome = ModuleConnectionTest.ProbeOutcome(status = status as Int, failure = failure as String?)
            assertEquals(expected, ModuleConnectionTest.grade(outcome, strict as Boolean), "status $status strict $strict")
        }
    }

    /** A probe URL keeps the path prefix, tolerates trailing slashes, joins the query correctly, and ends with the time it is given. */
    @Test
    fun buildProbeUrl_resolvesAgainstConfiguredUrl() {
        val plain = ModuleConnectionTest.buildProbeUrl("https://x.com", "/o/ping", 17L)
        assertEquals("https://x.com/o/ping?ct=1&_=17", plain)

        val prefixed = ModuleConnectionTest.buildProbeUrl("https://x.com/countly/", "/o/ping", 17L)
        assertEquals("https://x.com/countly/o/ping?ct=1&_=17", prefixed)

        val doubleSlash = ModuleConnectionTest.buildProbeUrl("https://x.com/countly//", "o/ping", 17L)
        assertEquals("https://x.com/countly/o/ping?ct=1&_=17", doubleSlash)

        val withQuery = ModuleConnectionTest.buildProbeUrl("https://x.com", "/o/sdk?method=rc", 17L)
        assertEquals("https://x.com/o/sdk?method=rc&ct=1&_=17", withQuery)
    }

    /** The report's time and the probes' cache buster are the clock moved back by the instance's timestamp offset. */
    @Test
    fun reportAndProbes_followTheTimestampOffset() = runCountlyTest {
        TestClock(1_700_000_000_000L).install()
        answerSettings("1")
        val countly = Countly().init(config().setTimestampOffset(3_600_000L))
        runCurrent()

        assertEquals(1_699_996_400_000L, reports().single().getLong("ts"))
        val cacheBusters = probes().map { it.params.getValue("_") }.toSet()
        assertEquals(setOf("1699996400000"), cacheBusters)
        countly.halt()
    }

    /** The flag is read once and removed, for every JSON shape the server might use. */
    @Test
    fun extractConnectionTestFlag_readsAndStrips() {
        val cases = listOf(
            """{"v":1,"ct":1}""" to true,
            """{"v":1,"ct":true}""" to true,
            """{"v":1,"ct":"1"}""" to true,
            """{"v":1,"ct":2.5}""" to true,
            """{"v":1,"ct":{}}""" to true,
            """{"v":1,"ct":"yes"}""" to true,
            """{"v":1,"ct":0}""" to false,
            """{"v":1,"ct":false}""" to false,
            """{"v":1,"ct":""}""" to false,
            """{"v":1,"ct":"0"}""" to false,
            """{"v":1,"ct":"false"}""" to false,
            """{"v":1,"ct":" FALSE "}""" to false,
            """{"v":1,"ct":" 0 "}""" to false,
            """{"v":1,"ct":"  "}""" to false,
            """{"v":1,"ct":null}""" to false,
            """{"v":1}""" to false,
        )
        for ((json, expected) in cases) {
            val response = JSONObject(json)
            assertEquals(expected, ModuleConfiguration.extractConnectionTestFlag(response), json)
            assertFalse(response.has("ct"), json)
            assertEquals(1, response.getInt("v"))
        }
        assertFalse(ModuleConfiguration.extractConnectionTestFlag(null))
    }

    /**
     * The report's caps: at most 32 rows, every reason cut to 256 characters, and while the report is over 8 KB the
     * reasons are dropped, "opaque" kept as the confidence qualifier, and then the last rows; both steps are warned of.
     */
    @Test
    fun buildReport_enforcesCaps() = runCountlyTest {
        val log = LogRecorder()
        val countly = initWithoutBattery(log)
        val module = countly.moduleConnectionTest!!
        val longError = "x".repeat(300)

        //40 rows, each with a 300 character reason: over 8 KB, so the reasons are dropped, then 32 rows fit
        val rows = MutableList(40) { i ->
            ModuleConnectionTest.ResultRow("row$i").apply {
                ok = false
                status = 403
                ms = i.toLong()
                error = longError
            }
        }
        rows[5] = ModuleConnectionTest.ResultRow("opaque-row").apply {
            ok = true
            status = 0
            ms = 3
            error = "opaque"
        }

        val report = JSONObject(module.buildReport(rows))
        val results = report.getJSONArray("results")
        assertEquals(32, results.length())
        assertTrue(ModuleConnectionTest.utf8Length(report.toString()) <= 8 * 1024)
        assertEquals(countly.COUNTLY_SDK_NAME, report.getJSONObject("sdk").getString("name"))
        for (i in 0 until results.length()) {
            val row = results.getJSONObject(i)
            if (i == 5) {
                assertEquals("opaque-row", row.getString("f"))
                assertEquals("opaque", row.getString("e"))
            } else {
                assertEquals("row$i", row.getString("f"))
                assertFalse(row.has("e"))
            }
        }
        assertEquals(
            listOf("[ModuleConnectionTest] buildReport, report is over the size cap, dropping error details"),
            log.messages(ModuleLog.LogLevel.Warning).distinct().filter { it.contains("dropping error details") },
        )

        //a small report keeps its reason, cut to 256 characters
        val one = ModuleConnectionTest.ResultRow("core").apply {
            ok = false
            status = 500
            ms = 10
            error = longError
        }
        val small = JSONObject(module.buildReport(listOf(one)))
        val row = small.getJSONArray("results").getJSONObject(0)
        assertEquals(256, row.getString("e").length)
        assertEquals(500, row.getInt("st"))
        assertFalse(row.has("n"))
        assertTrue(small.getLong("ts") > 0)
        countly.halt()
    }

    /** A report whose rows are over 8 KB even without their reasons loses its last rows until it fits. */
    @Test
    fun buildReport_dropsTheLastRowsWhileOverTheCap() = runCountlyTest {
        val log = LogRecorder()
        val countly = initWithoutBattery(log)
        val module = countly.moduleConnectionTest!!
        //feature names long enough that 32 rows are over 8 KB without any reason
        val rows = List(32) { i -> ModuleConnectionTest.ResultRow("row$i-" + "f".repeat(300)).apply { ok = true; status = 200 } }

        val report = module.buildReport(rows)
        val results = JSONObject(report).getJSONArray("results")
        assertTrue(results.length() in 1 until 32, "rows:[${results.length()}]")
        assertTrue(ModuleConnectionTest.utf8Length(report) <= 8 * 1024)
        assertTrue(results.getJSONObject(results.length() - 1).getString("f").startsWith("row${results.length() - 1}-"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConnectionTest] buildReport, report is still over the size cap, dropping the last row"))
        countly.halt()
    }

    /**
     * The 8 KB cap counts the report's UTF-8 bytes: reasons of three-byte characters put it over the cap while it is
     * well under 8192 characters, so the reasons are dropped.
     */
    @Test
    fun buildReport_capsTheUtf8Bytes() = runCountlyTest {
        val log = LogRecorder()
        val countly = initWithoutBattery(log)
        val module = countly.moduleConnectionTest!!
        val rows = List(20) { i -> ModuleConnectionTest.ResultRow("row$i").apply { status = 500; error = "\u20AC".repeat(256) } }

        val report = module.buildReport(rows)
        assertTrue(report.length < 8 * 1024, "chars:[${report.length}]")
        assertTrue(report.encodeToByteArray().size <= 8 * 1024)
        val results = JSONObject(report).getJSONArray("results")
        assertEquals(20, results.length())
        for (i in 0 until results.length()) {
            assertFalse(results.getJSONObject(i).has("e"), "row:[$i]")
        }
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConnectionTest] buildReport, report is over the size cap, dropping error details"))
        countly.halt()
    }

    /** The sc row is left out, not invented, when no measurement exists. */
    @Test
    fun runBattery_noScLatency_omitsScRow() = runCountlyTest {
        val countly = initWithoutBattery()
        val module = countly.moduleConnectionTest!!
        module.transport = ModuleConnectionTest.ProbeTransport { _, _, _, _, _ -> ModuleConnectionTest.ProbeOutcome(status = 400, ms = 2) }

        val rows = module.runBattery(-1)
        assertEquals(11, rows.size)
        for (row in rows) {
            assertNotEquals("sc", row.feature)
        }
        //a row of several paths adds up their times and counts them
        val widget = rows[5]
        assertEquals("feedback-widget", widget.feature)
        assertEquals(8L, widget.ms)
        assertEquals(4, widget.pathCount)
        assertTrue(widget.ok)
        assertEquals(400, widget.status)
        countly.halt()
    }

    // ================ Helpers ================

    /** A transport whose probes all wait for [gate], counting them, so a test can act while a battery runs. */
    private class GatedTransport(private val status: Int) : ModuleConnectionTest.ProbeTransport {
        val gate = CompletableDeferred<Unit>()
        var probes = 0

        override suspend fun probe(url: String, timeoutMs: Int, cp: ConnectionProcessor, route: Route, loadedByWebView: Boolean): ModuleConnectionTest.ProbeOutcome {
            probes++
            gate.await()
            return ModuleConnectionTest.ProbeOutcome(status = status, ms = 1)
        }
    }

    /**
     * The server of this test, healthy as a Countly server is: the SDK's own requests get the queued answers, a probe
     * of ping or of a page or asset a web view loads gets a 2xx, any other probe the 400 the server gives a request
     * without an app key, and the paths in [probeOverrides] what is set for them.
     */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also {
        it.onRequest = { request ->
            if (request.params["method"] == "sc") {
                settingsHold?.await()
            }
        }
        it.route = { request -> if (isSdkRequest(request)) null else healthyProbeAnswer(request.path) }
        testServer = it
    }

    private suspend fun MockRequestHandleScope.healthyProbeAnswer(path: String): EngineResponse {
        probeOverrides[path]?.let { return it() }
        return when {
            path == "$prefix/o/ping" -> json(200, TestServer.SUCCESS)
            path.endsWith("/ct-probe.png") -> respond("png", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/png"))
            isWebViewPath(path) -> respond("<html></html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
            else -> json(400, missingParameter)
        }
    }

    private fun MockRequestHandleScope.json(status: Int, body: String): EngineResponse =
        respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))

    /** The settings requests wait from now until the test completes [settingsHold]. */
    private fun holdSettingsAnswers() {
        settingsHold = CompletableDeferred()
    }

    /** Queues a settings answer whose 'ct' is the JSON text [ct], left out when null, around [innerConfig]. */
    private fun TestScope.answerSettings(ct: String?, innerConfig: String? = null, serverPrefix: String = prefix) {
        val inner = innerConfig ?: """{"tracking":true}"""
        val ctPart = if (ct == null) "" else ""","ct":$ct"""
        server().respond("$serverPrefix/o/sdk", body = """{"v":1,"t":1786273877636,"c":$inner$ctPart}""")
    }

    /**
     * A config for this test's server behind [serverPrefix], whose durations are measured in the test scheduler's
     * time, so a probe's time is the virtual time it waited.
     */
    private fun TestScope.config(deviceId: String = "deviceCt", appKey: String = "appKeyCt", serverPrefix: String = prefix): CountlyConfig {
        val scheduler = testScheduler
        UtilsTime.monotonicClock = MonotonicClock { scheduler.currentTime * 1_000_000L }
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId)
        config.appKey = appKey
        config.serverURL = TestUtils.commonURL + serverPrefix
        return config
    }

    /** An instance without settings requests, so that nothing arms the test; a test starts the battery by hand. */
    private fun TestScope.initWithoutBattery(log: LogRecorder? = null): Countly {
        val config = config().disableSDKBehaviorSettingsUpdates()
        log?.let { config.setLogListener(it) }
        val countly = Countly().init(config)
        runCurrent()
        return countly
    }

    /**
     * An instance armed only after its probe budget is set to [perRequestTimeoutMs]: init's fetch arms nothing, then a
     * fetch by hand does.
     */
    private fun TestScope.initArmedByHand(perRequestTimeoutMs: Int): Countly {
        answerSettings(null)
        val config = config()
        val countly = Countly().init(config)
        runCurrent()
        countly.moduleConnectionTest!!.perRequestTimeoutMs = perRequestTimeoutMs
        answerSettings("1")
        countly.moduleConfiguration!!.fetchConfigFromServer(config)
        runCurrent()
        return countly
    }

    private fun isSdkRequest(request: ReceivedRequest): Boolean = request.params.containsKey("app_key")

    /** The pages and assets a web view loads: the feedback pages, their assets and the content page. */
    private fun isWebViewPath(path: String): Boolean =
        path.startsWith("$prefix/feedback/") || path.endsWith("/ct-probe.png") || path == "$prefix/_external/content/"

    private fun header(request: ReceivedRequest, name: String): String? =
        request.headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun probes(): List<ReceivedRequest> = testServer!!.received.filter { !isSdkRequest(it) }

    private fun reportRequests(): List<ReceivedRequest> = testServer!!.received.filter { it.params.containsKey(ModuleConnectionTest.keyResults) }

    private fun reports(): List<JSONObject> = reportRequests().map { JSONObject(it.params.getValue(ModuleConnectionTest.keyResults)) }

    private fun rowsByFeature(report: JSONObject): Map<String, JSONObject> {
        val results = report.getJSONArray("results")
        return (0 until results.length()).map { results.getJSONObject(it) }.associateBy { it.getString("f") }
    }

    private fun assertRowOrder(report: JSONObject) {
        val results = report.getJSONArray("results")
        assertEquals(expectedOrder, (0 until results.length()).map { results.getJSONObject(it).getString("f") })
    }

    private fun assertRow(row: JSONObject, ok: Boolean, status: Int, error: String?, pathCount: Int?) {
        val label = row.getString("f")
        assertEquals(ok, row.getBoolean("ok"), "$label ok")
        assertEquals(status, row.getInt("st"), "$label st")
        assertTrue(row.getLong("ms") >= 0, "$label ms")
        if (error == null) {
            assertFalse(row.has("e"), "$label should have no e")
        } else {
            assertEquals(error, row.getString("e"), "$label e")
        }
        if (pathCount == null) {
            assertFalse(row.has("n"), "$label should have no n")
        } else {
            assertEquals(pathCount, row.getInt("n"), "$label n")
        }
        assertFalse(row.has("sk"), "$label must not be marked unsupported")
    }

    companion object {
        /** The mock server's path prefix, as a reverse proxy in front of the server would add. */
        private const val prefix = "/countly"

        /** The requests one battery makes: every path of every row. */
        private const val probesPerBattery = 17

        private const val missingParameter = """{"result":"Missing parameter \"app_key\" or \"device_id\""}"""

        /** Marks the stored requests that carry a report. */
        private const val resultsTag = "&" + ModuleConnectionTest.keyResults + "="

        private val expectedOrder = listOf(
            "core", "core-write", "sc", "rc", "ab", "feedback", "feedback-widget", "feedback-submit", "content",
            "feedback-page", "feedback-assets", "content-page",
        )
    }
}
