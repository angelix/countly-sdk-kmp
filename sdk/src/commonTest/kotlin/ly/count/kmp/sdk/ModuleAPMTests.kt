// Tests for the performance monitoring module: the custom metrics a trace may carry, custom and network traces and the
// requests they queue, cancelling traces, the internal limits on trace keys and metrics, the trace keys the server
// would change, and the traces dropped when the APM consent is removed or the instance halts. Ported from the Countly
// Android SDK's ModuleAPMTests; where upstream verifies the calls a mocked request queue receives, these read the
// requests the real queue holds, and a test clock gives exact durations.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleAPMTests {
    private val clock = TestClock(1_700_000_000_000L)

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** An instance from the base config, changed by [configure], with the test clock in use. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler)
        config.configure()
        return Countly().init(config)
    }

    /** An instance whose server answers the behavior settings with [settings], with the test clock in use. */
    private fun TestScope.initWithServerSettings(settings: ServerConfigBuilder): Countly {
        clock.install()
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = settings.build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        runCurrent()
        return countly
    }

    /** The APM data of every APM request [countly]'s queue holds, in order. */
    private fun apmRequests(countly: Countly): List<JSONObject> =
        TestUtils.getCurrentRQ(countly, "&apm=").map { JSONObject(it.getValue("apm")) }

    /** Checks that [apm] is a network trace named [key] with these metrics, taken between [start] and [end]. */
    private fun validateNetworkTrace(apm: JSONObject, key: String, responseCode: Int, requestPayloadSize: Int, responsePayloadSize: Int, start: Long, end: Long) {
        assertEquals("network", apm.getString("type"))
        assertEquals(key, apm.getString("name"))
        val metrics = apm.getJSONObject("apm_metrics")
        assertEquals(end - start, metrics.getLong("response_time"))
        assertEquals(responseCode, metrics.getInt("response_code"))
        assertEquals(requestPayloadSize, metrics.getInt("request_payload_size"))
        assertEquals(responsePayloadSize, metrics.getInt("response_payload_size"))
        assertEquals(start, apm.getLong("stz"))
        assertEquals(end, apm.getLong("etz"))
    }

    /**
     * The end timestamp of [apm], checked to be now. A timestamp is unique among the SDK's latest ones, so with the
     * clock standing still it may be a few milliseconds past the clock.
     */
    private fun endedNow(apm: JSONObject): Long {
        val end = apm.getLong("etz")
        assertTrue(end in clock.nowMs until clock.nowMs + 20, "end timestamp [$end] for a clock at [${clock.nowMs}]")
        return end
    }

    /** Checks that [apm] is a network trace named [key] with these metrics, lasting [responseTime] and ending now. */
    private fun validateMeasuredNetworkTrace(apm: JSONObject, key: String, responseCode: Int, requestPayloadSize: Int, responsePayloadSize: Int, responseTime: Long) {
        val end = endedNow(apm)
        validateNetworkTrace(apm, key, responseCode, requestPayloadSize, responsePayloadSize, end - responseTime, end)
    }

    /** Checks that [apm] is a custom trace named [key] lasting [duration] that ended now, with [customMetrics]. */
    private fun validateCustomTrace(apm: JSONObject, key: String, duration: Long, customMetrics: Map<String, Int> = emptyMap()) {
        assertEquals("device", apm.getString("type"))
        assertEquals(key, apm.getString("name"))
        val metrics = apm.getJSONObject("apm_metrics")
        assertEquals(duration, metrics.getLong("duration"))
        assertEquals(setOf("duration") + customMetrics.keys, metrics.keys().asSequence().toSet())
        for ((metric, value) in customMetrics) {
            assertEquals(value, metrics.getInt(metric))
        }
        assertEquals(endedNow(apm) - duration, apm.getLong("stz"))
    }

    @Test
    fun customMetricFilter_invalidFields() = runCountlyTest {
        val countly = initCountly()
        //a map from Java code can hold a null key, which its Kotlin type does not show
        val javaMetrics = LinkedHashMap<String?, Int?>()
        @Suppress("UNCHECKED_CAST")
        val customMetrics = javaMetrics as MutableMap<String, Int?>

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(0, customMetrics.size)

        javaMetrics["a11"] = 2
        javaMetrics[null] = 1
        javaMetrics["2"] = null
        javaMetrics[""] = 44
        javaMetrics[null] = null

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(mapOf<String?, Int?>("a11" to 2), javaMetrics)
        assertEquals(3, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A metric with a null key, as a Java app's map can hold, is dropped with a w700 and the trace sent without it. */
    @Test
    fun endTrace_aNullMetricKey_isDropped() = runCountlyTest {
        val countly = initCountly()
        val javaMetrics = linkedMapOf<String?, Int?>("frames" to 7, null to 3)
        @Suppress("UNCHECKED_CAST")
        val customMetrics = javaMetrics as Map<String, Int?>

        countly.apm().startTrace("render")
        countly.apm().endTrace("render", customMetrics)

        validateCustomTrace(apmRequests(countly).single(), "render", 0, mapOf("frames" to 7))
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun customMetricFilter_reservedKeys() = runCountlyTest {
        val countly = initCountly()
        val customMetrics = LinkedHashMap<String, Int?>()

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(0, customMetrics.size)

        customMetrics["a11"] = 2

        for (key in ModuleAPM.reservedKeys) {
            customMetrics[key] = 4
        }

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(1, customMetrics.size)
        countly.halt()
    }

    @Test
    fun customMetricFilter_validKeyName() = runCountlyTest {
        val countly = initCountly()
        val customMetrics = LinkedHashMap<String, Int?>()

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(0, customMetrics.size)

        customMetrics["a11"] = 2
        customMetrics["a11111111111111111111111111111111111"] = 2
        customMetrics["_a11"] = 2
        customMetrics[" a11"] = 2
        customMetrics["a11 "] = 2

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)
        assertEquals(4, customMetrics.size)
        countly.halt()
    }

    /** A custom metric key starting with '$' or holding a '.' is kept, with a warning that the server changes it. */
    @Test
    fun customMetricFilter_keysTheServerChanges_areKeptWithAWarning() = runCountlyTest {
        val countly = initCountly()
        val log = LogRecorder()
        countly.L.SetListener(log)
        val customMetrics = linkedMapOf<String, Int?>("\$a" to 1, "a.b" to 2)

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)

        assertEquals(linkedMapOf<String, Int?>("\$a" to 1, "a.b" to 2), customMetrics)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAPM] custom metric key can't start with '$', it will be removed server side, [\$a]"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAPM] custom metric key can't contain '.', those will be removed server side, [a.b]"))
        assertEquals(0, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A custom metric key of 32 characters is kept; one of 33 is dropped with a w700. */
    @Test
    fun customMetricFilter_keyLengthLimit() = runCountlyTest {
        val countly = initCountly()
        val key32 = "k".repeat(32)
        val customMetrics = linkedMapOf<String, Int?>(key32 to 1, "k".repeat(33) to 2)

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)

        assertEquals(linkedMapOf<String, Int?>(key32 to 1), customMetrics)
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun customMetricToString() = runCountlyTest {
        val countly = initCountly()
        val customMetrics = LinkedHashMap<String, Int?>()
        customMetrics["a11"] = 2
        customMetrics["aaa"] = 23
        customMetrics["a351"] = 22
        customMetrics["a114"] = 21
        customMetrics["a1__f1"] = 24

        countly.moduleAPM!!.removeReservedInvalidKeys(customMetrics)

        assertEquals(5, customMetrics.size)

        val metricString = ModuleAPM.customMetricsToString(customMetrics)

        assertEquals(",\"a11\":2,\"aaa\":23,\"a351\":22,\"a114\":21,\"a1__f1\":24", metricString)
        countly.halt()
    }

    @Test
    fun recordNetworkTraceBasic() = runCountlyTest {
        val countly = initCountly()
        countly.apm().recordNetworkTrace("aaa", 234, 123, 456, 7654, 8765)
        // value 1111 has gotten by subtraction of values (8765 - 7654)
        validateNetworkTrace(apmRequests(countly).single(), "aaa", 234, 123, 456, 7654, 8765)
        countly.halt()
    }

    @Test
    fun recordNetworkTraceFalseValues_1() = runCountlyTest {
        val countly = initCountly()
        countly.apm().recordNetworkTrace("aaa", -100, -123, 456, 7654, 8765)
        // value 1111 has gotten by subtraction of values (8765 - 7654)
        validateNetworkTrace(apmRequests(countly).single(), "aaa", 0, 0, 456, 7654, 8765)
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun recordNetworkTraceFalseValues_2() = runCountlyTest {
        val countly = initCountly()
        countly.apm().recordNetworkTrace("aaa", 999, 123, -456, 8765, 7654)
        // value 1111 has gotten by subtraction of values (8765 - 7654)
        validateNetworkTrace(apmRequests(countly).single(), "aaa", 0, 123, 0, 7654, 8765)
        assertEquals(3, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** Response codes from 100 to 599 are sent as they are; one outside them is sent as 0 with a w700. */
    @Test
    fun recordNetworkTrace_responseCodeBounds() = runCountlyTest {
        val countly = initCountly()

        for (code in listOf(99, 100, 599, 600)) {
            countly.apm().recordNetworkTrace("request_$code", code, 1, 1, 1, 2)
        }

        assertEquals(listOf(0, 100, 599, 0), apmRequests(countly).map { it.getJSONObject("apm_metrics").getInt("response_code") })
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun recordNetworkTraceStartStop() = runCountlyTest {
        val countly = initCountly()
        val internalTraceKey = "abc|111"

        countly.apm().startNetworkRequest("abc", "111")
        assertTrue(countly.moduleAPM!!.networkTraces.containsKey(internalTraceKey))

        clock.advanceBy(40)
        countly.apm().endNetworkRequest("abc", "111", 345, 222, 555)

        assertFalse(countly.moduleAPM!!.networkTraces.containsKey(internalTraceKey))
        validateMeasuredNetworkTrace(apmRequests(countly).single(), "abc", 345, 222, 555, 40)
        countly.halt()
    }

    @Test
    fun customTrace() = runCountlyTest {
        val countly = initCountly()
        val key = "ddd"
        countly.apm().startTrace(key)

        assertEquals(UtilsTime.monotonicTimeMs(), countly.moduleAPM!!.codeTraces.getValue(key))

        clock.advanceBy(25)
        countly.apm().endTrace(key, null)

        validateCustomTrace(apmRequests(countly).single(), key, 25)
        assertFalse(countly.moduleAPM!!.codeTraces.containsKey(key))
        countly.halt()
    }

    /** Trace names and custom metric keys holding characters JSON escapes, a quote and a backslash, reach the server as they are. */
    @Test
    fun traceNamesAndMetricKeys_withCharactersJsonEscapes() = runCountlyTest {
        val countly = initCountly()
        val traceName = "load \"home\" \\ page"
        val metricKey = "\"quoted\" \\ metric"
        val networkTraceName = "/api/\"items\""

        countly.apm().startTrace(traceName)
        clock.advanceBy(25)
        countly.apm().endTrace(traceName, mapOf(metricKey to 3))
        countly.apm().recordNetworkTrace(networkTraceName, 200, 1, 2, 7654, 8765)

        val (custom, network) = apmRequests(countly)
        validateCustomTrace(custom, traceName, 25, mapOf(metricKey to 3))
        validateNetworkTrace(network, networkTraceName, 200, 1, 2, 7654, 8765)
        countly.halt()
    }

    /**
     * A custom trace's duration comes from the monotonic clock, and its start timestamp is its end timestamp minus
     * that duration; a change of the wall clock meanwhile does not change it
     */
    @Test
    fun customTrace_monotonicClock() = runCountlyTest {
        val countly = initCountly()
        countly.apm().startTrace("ddd")
        countly.moduleAPM!!.codeTraces["ddd"] = UtilsTime.monotonicTimeMs() - 2000
        clock.nowMs += 50_000
        countly.apm().endTrace("ddd", null)

        validateCustomTrace(apmRequests(countly).single(), "ddd", 2000)
        countly.halt()
    }

    /**
     * A network trace's response time comes from the monotonic clock, and its start timestamp is its end timestamp
     * minus that response time; a change of the wall clock meanwhile does not change it
     */
    @Test
    fun networkTrace_monotonicClock() = runCountlyTest {
        val countly = initCountly()
        countly.apm().startNetworkRequest("abc", "111")
        countly.moduleAPM!!.networkTraces["abc|111"] = UtilsTime.monotonicTimeMs() - 2000
        clock.nowMs -= 50_000
        countly.apm().endNetworkRequest("abc", "111", 200, 10, 20)

        validateMeasuredNetworkTrace(apmRequests(countly).single(), "abc", 200, 10, 20, 2000)
        countly.halt()
    }

    /**
     * Foreground and background time comes from the monotonic clock, and its start timestamp is its end timestamp
     * minus that time
     */
    @Test
    fun foregroundBackgroundTime_monotonicClock() = runCountlyTest {
        val countly = initCountly()
        countly.moduleAPM!!.lastScreenSwitchTime = UtilsTime.monotonicTimeMs() - 3000
        countly.moduleAPM!!.doForegroundBackgroundCalculations(true, false)

        val apm = apmRequests(countly).single()
        assertEquals("app_in_foreground", apm.getString("name"))
        assertEquals(3000, apm.getJSONObject("apm_metrics").getLong("duration"))
        assertEquals(endedNow(apm) - 3000, apm.getLong("stz"))
        countly.halt()
    }

    @Test
    fun cancelTrace() = runCountlyTest {
        val countly = initCountly()
        countly.apm().startTrace("11")
        countly.apm().startTrace("112")
        countly.apm().startTrace("113")
        countly.apm().startTrace("114")
        countly.apm().startTrace("115")

        assertEquals(5, countly.moduleAPM!!.codeTraces.size)

        countly.apm().cancelTrace("113")
        assertEquals(4, countly.moduleAPM!!.codeTraces.size)
        countly.apm().cancelTrace("115")
        assertEquals(3, countly.moduleAPM!!.codeTraces.size)
        countly.apm().cancelTrace("113")
        assertEquals(3, countly.moduleAPM!!.codeTraces.size)
        countly.apm().cancelTrace("11")
        assertEquals(2, countly.moduleAPM!!.codeTraces.size)
        countly.apm().cancelTrace("114")
        assertEquals(1, countly.moduleAPM!!.codeTraces.size)
        countly.apm().cancelTrace("112")
        assertEquals(0, countly.moduleAPM!!.codeTraces.size)
        assertTrue(apmRequests(countly).isEmpty())
        countly.halt()
    }

    @Test
    fun cancelAllTraces() = runCountlyTest {
        val countly = initCountly()
        assertEquals(0, countly.moduleAPM!!.codeTraces.size)

        countly.apm().startTrace("11")
        countly.apm().startTrace("112")
        countly.apm().startTrace("113")
        countly.apm().startTrace("114")
        countly.apm().startTrace("115")
        countly.apm().startNetworkRequest("aa", "11")

        assertEquals(6, countly.moduleAPM!!.codeTraces.size + countly.moduleAPM!!.networkTraces.size)
        countly.apm().cancelAllTraces()
        assertEquals(0, countly.moduleAPM!!.codeTraces.size + countly.moduleAPM!!.networkTraces.size)

        countly.apm().cancelTrace("115")
        countly.apm().cancelTrace("113")
        countly.apm().cancelTrace("11")
        countly.apm().cancelTrace("114")
        countly.apm().cancelTrace("112")
        assertEquals(0, countly.moduleAPM!!.codeTraces.size + countly.moduleAPM!!.networkTraces.size)
        countly.halt()
    }

    @Test
    fun clearNetworkTraces() = runCountlyTest {
        val countly = initCountly()
        assertEquals(0, countly.moduleAPM!!.networkTraces.size)

        countly.apm().startNetworkRequest("aa", "11")
        countly.apm().startNetworkRequest("aa", "12")
        countly.apm().startNetworkRequest("aa", "13")
        countly.apm().startNetworkRequest("aa", "14")

        countly.apm().startNetworkRequest("aa2", "13")
        countly.apm().startNetworkRequest("aa23", "14")

        assertEquals(6, countly.moduleAPM!!.networkTraces.size)

        countly.moduleAPM!!.clearNetworkTraces()

        assertEquals(0, countly.moduleAPM!!.networkTraces.size)
        countly.halt()
    }

    /**
     * Test that custom trace key is truncated to the correct length
     * Max segmentation values limit is applied, with server config
     * Validate custom metrics are merged and truncated to the correct length
     * Validate that the custom trace is sent to the server with correct values
     */
    @Test
    fun serverConfig_customTrace_keyLength_segmentationValues() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().keyLengthLimit(5).segmentationValuesLimit(3))

        val key = "a_trace_to_track"
        countly.apm().startTrace(key)

        assertTrue(countly.moduleAPM!!.codeTraces.containsKey(key))

        val customMetrics = linkedMapOf<String, Int?>(
            "a_trace_to_look" to 1,
            "a_trace_to_inspect" to 2,
            "look_here" to 3,
            "microphone_show" to 4,
            "berserk" to 5,
        )

        countly.apm().endTrace(key, customMetrics)

        //the two "a_tra" keys merge into the later one, and the limit of three drops the first entries
        validateCustomTrace(apmRequests(countly).single(), "a_tra", 0, mapOf("look_" to 3, "micro" to 4, "berse" to 5))
        countly.halt()
    }

    /**
     * Test that custom trace key is truncated to the correct length
     * Max segmentation values limit is applied,
     * Validate custom metrics are merged and truncated to the correct length
     * Validate that the custom trace is sent to the server with correct values
     */
    @Test
    fun internalLimits_customTrace_keyLength_segmentationValues() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5).setMaxSegmentationValues(3) }

        val key = "a_trace_to_track"
        countly.apm().startTrace(key)

        assertTrue(countly.moduleAPM!!.codeTraces.containsKey(key))

        val customMetrics = linkedMapOf<String, Int?>(
            "a_trace_to_look" to 1,
            "a_trace_to_inspect" to 2,
            "look_here" to 3,
            "microphone_show" to 4,
            "berserk" to 5,
        )

        countly.apm().endTrace(key, customMetrics)

        validateCustomTrace(apmRequests(countly).single(), "a_tra", 0, mapOf("look_" to 3, "micro" to 4, "berse" to 5))
        countly.halt()
    }

    /**
     * Test that custom trace key cancellability is working correctly
     * and not broken due to key length truncation
     * also validate that the truncated version of the key is not present because it is not truncated
     */
    @Test
    fun internalLimits_cancelTrace_keyLength() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5) }

        val key = "a_trace_to_track"
        countly.apm().startTrace(key)

        assertTrue(countly.moduleAPM!!.codeTraces.containsKey(key))

        countly.apm().cancelTrace(key)

        assertFalse(countly.moduleAPM!!.codeTraces.containsKey(key))
        // also validate that the truncated version of the key is not present because it is not truncated
        assertFalse(countly.moduleAPM!!.codeTraces.containsKey(UtilsInternalLimits.truncateKeyLength(key, 5, ModuleLog(), "tag")))
        countly.halt()
    }

    /**
     * Test that tracing network keys are affected by key length truncation
     * Validate that the truncated version of the key is present because it is truncated
     */
    @Test
    fun internalLimits_recordNetworkTrace_keyLength() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5) }

        val key = "a_trace_to_track"

        countly.apm().recordNetworkTrace(key, 234, 123, 456, 7654, 8765)
        assertFalse(countly.moduleAPM!!.networkTraces.containsKey(key)) // because it is sent to the request queue
        assertFalse(countly.moduleAPM!!.networkTraces.containsKey("a_tra")) // because it is sent to the request queue

        assertFalse(countly.moduleAPM!!.codeTraces.containsKey(key))
        assertFalse(countly.moduleAPM!!.codeTraces.containsKey("a_tra"))
        validateNetworkTrace(apmRequests(countly).single(), "a_tra", 234, 123, 456, 7654, 8765)
        countly.halt()
    }

    /**
     * Test that tracing network keys are not affected by key length truncation
     * Validate that network trace is sent to the server with correct values
     */
    @Test
    fun internalLimits_startNetworkTrace_keyLength() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5) }

        val key = "a_trace_to_track"

        countly.apm().startNetworkRequest(key, "ID")
        countly.apm().endNetworkRequest(key, "ID", 200, 123, 456)

        validateMeasuredNetworkTrace(apmRequests(countly).single(), "a_tra", 200, 123, 456, 0)
        countly.halt()
    }

    /**
     * A trace call without a key, or a uniqueId, or ending or cancelling a trace that was never started, counts a w700
     * and queues nothing.
     */
    @Test
    fun traceCalls_withoutAKeyOrAStartedTrace_countW700AndSendNothing() = runCountlyTest {
        val countly = initCountly()
        val apm = countly.apm()

        apm.startTrace(null)
        apm.startTrace("")
        apm.endTrace(null, null)
        apm.endTrace("", null)
        apm.endTrace("never_started", null)
        apm.cancelTrace(null)
        apm.cancelTrace("never_started")
        apm.startNetworkRequest(null, "1")
        apm.startNetworkRequest("key", "")
        apm.endNetworkRequest("", "1", 200, 1, 1)
        apm.endNetworkRequest("key", null, 200, 1, 1)
        apm.endNetworkRequest("key", "never_started", 200, 1, 1)
        apm.recordNetworkTrace(null, 200, 1, 1, 1, 2)

        assertEquals(13, TestUtils.logCode(countly, "w700"))
        assertTrue(apmRequests(countly).isEmpty())
        assertTrue(countly.moduleAPM!!.codeTraces.isEmpty())
        assertTrue(countly.moduleAPM!!.networkTraces.isEmpty())
        countly.halt()
    }

    /** Ending a trace sends its valid metrics and leaves the map the app passed as it was. */
    @Test
    fun endTrace_sendsTheValidMetricsAndLeavesTheAppsMap() = runCountlyTest {
        val countly = initCountly()
        val customMetrics = linkedMapOf<String, Int?>("frames" to 7, "duration" to 1, "empty" to null)

        countly.apm().startTrace("render")
        countly.apm().endTrace("render", customMetrics)

        validateCustomTrace(apmRequests(countly).single(), "render", 0, mapOf("frames" to 7))
        assertEquals(linkedMapOf<String, Int?>("frames" to 7, "duration" to 1, "empty" to null), customMetrics)
        countly.halt()
    }

    /**
     * A trace key longer than 2048 characters is cut to 2047, and one starting with '$' is sent with a warning that the
     * server removes it.
     */
    @Test
    fun traceKeysTheServerChanges() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5000) }
        val log = LogRecorder()
        countly.L.SetListener(log)
        val longKey = "k".repeat(3000)

        countly.apm().recordNetworkTrace(longKey, 200, 1, 1, 1, 2)
        countly.apm().recordNetworkTrace("\$key", 200, 1, 1, 1, 2)

        assertEquals(listOf("k".repeat(2047), "\$key"), apmRequests(countly).map { it.getString("name") })
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAPM] validateAndModifyTraceKey, trace keys can't be longer than 2048 characters, it will be trimmed down"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAPM] validateAndModifyTraceKey, trace keys can't start with '$', it will be removed server side"))
        countly.halt()
    }

    /** A trace key of 2048 characters is sent whole. */
    @Test
    fun traceKey_of2048Characters_isSentWhole() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(5000) }
        val key = "k".repeat(2048)

        countly.apm().recordNetworkTrace(key, 200, 1, 1, 1, 2)

        assertEquals(key, apmRequests(countly).single().getString("name"))
        countly.halt()
    }

    /** Removing the APM consent drops every running custom and network trace; removing another feature's does not. */
    @Test
    fun consentRemoval_dropsTheRunningTraces() = runCountlyTest {
        val countly = initCountly {
            setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.apm, Countly.CountlyFeatureNames.events))
        }
        countly.apm().startTrace("trace")
        countly.apm().startNetworkRequest("request", "1")

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
        assertEquals(setOf("trace"), countly.moduleAPM!!.codeTraces.keys)
        assertEquals(setOf("request|1"), countly.moduleAPM!!.networkTraces.keys)

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.apm))
        assertTrue(countly.moduleAPM!!.codeTraces.isEmpty())
        assertTrue(countly.moduleAPM!!.networkTraces.isEmpty())
        countly.halt()
    }

    /** Halt drops the running traces. */
    @Test
    fun halt_dropsTheRunningTraces() = runCountlyTest {
        val countly = initCountly()
        val module = countly.moduleAPM!!
        val apm = countly.apm()
        apm.startTrace("trace")
        apm.startNetworkRequest("request", "1")

        countly.halt()

        assertTrue(module.codeTraces.isEmpty())
        assertTrue(module.networkTraces.isEmpty())
    }

    /** Halt clears the module from the instance. */
    @Test
    fun halt_clearsTheModule() = runCountlyTest {
        val countly = initCountly()

        countly.halt()

        assertNull(countly.moduleAPM)
        assertFalse(countly.modules.any { it is ModuleAPM }, "the module list keeps the module")
    }

    /** The APM is reached only through an initialised instance. */
    @Test
    fun apm_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val thrown = assertFailsWith<IllegalStateException> { countly.apm() }

        assertEquals("Countly.sharedInstance().init must be called before accessing apm", thrown.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing apm"))
    }
}
