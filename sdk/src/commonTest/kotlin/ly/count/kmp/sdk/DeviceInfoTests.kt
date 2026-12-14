// Tests how DeviceInfo picks each metric from the developer's metric provider, the platform's
// provider or its own default, and how it assembles the metrics of session, crash and health check
// requests, with metric overrides applied.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceInfoTests {
    /** Stands in for the platform's provider, with the fixed values of [TestMetricProvider]. */
    private val regularDeviceInfo = DeviceInfo(null, TestMetricProvider())

    /** A platform provider that measures nothing. */
    private val noMetrics = object : MetricProvider {}

    /** A platform provider with the same value for every metric, so an overridden value stands out. */
    private val otherMetrics = object : MetricProvider {
        override fun getOS() = "other"
        override fun getOSVersion() = "other"
        override fun getDevice() = "other"
        override fun getManufacturer() = "other"
        override fun getResolution() = "other"
        override fun getDensity() = "other"
        override fun getCarrier() = "other"
        override fun getTimezoneOffset() = "other"
        override fun getLocale() = "other"
        override fun getAppVersion() = "other"
        override fun getStore() = "other"
        override fun getDeviceType() = "other"
        override fun getTotalRAM() = "other"
        override fun getRamCurrent() = "other"
        override fun getRamTotal() = "other"
        override fun getCpu() = "other"
        override fun getOpenGL() = "other"
        override fun getBatteryLevel() = "other"
        override fun getOrientation() = "other"
        override fun isRooted() = "other"
        override fun isOnline() = "other"
        override fun isMuted() = "other"
        override fun hasHinge() = "other"
        override fun getRunningTime() = "other"
        override fun getDiskSpaces() = DiskMetric("1", "1")
    }

    private fun decodedJson(encoded: String): Map<String, Any?> = JSONObject(UtilsNetworking.urlDecodeString(encoded)).asMap()

    private fun assertTestMetricProviderValues(mp: MetricProvider) {
        assertEquals("A", mp.getOS())
        assertEquals("B", mp.getOSVersion())
        assertEquals("C", mp.getDevice())
        assertEquals("D", mp.getManufacturer())
        assertEquals("E", mp.getResolution())
        assertEquals("F", mp.getDensity())
        assertEquals("G", mp.getCarrier())
        assertEquals("66", mp.getTimezoneOffset())
        assertEquals("H", mp.getLocale())
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, mp.getAppVersion())
        assertEquals("J", mp.getStore())
        assertEquals("K", mp.getDeviceType())
        assertEquals("42", mp.getTotalRAM())
        assertEquals("12", mp.getRamCurrent())
        assertEquals("48", mp.getRamTotal())
        assertEquals("N", mp.getCpu())
        assertEquals("O", mp.getOpenGL())
        assertEquals("6", mp.getBatteryLevel())
        assertEquals("S", mp.getOrientation())
        assertEquals("T", mp.isRooted())
        assertEquals("U", mp.isOnline())
        assertEquals("V", mp.isMuted())
        assertEquals("Z", mp.hasHinge())
        assertEquals("88", mp.getRunningTime())
        assertEquals(DiskMetric("45", "23"), mp.getDiskSpaces())
    }

    /** The running time sent with crash reports comes from the monotonic clock, which a change of the device clock does not move. */
    @Test
    fun runningTime_comesFromTheMonotonicClock() {
        val runningTime = DeviceInfo(null, noMetrics).mp.getRunningTime()!!.toLong()
        assertTrue(abs(UtilsTime.monotonicTimeSeconds() - DeviceInfo.startTime - runningTime) <= 1, "running time $runningTime")
    }

    @Test
    fun platformValues_areUsedWithoutOverride() {
        assertTestMetricProviderValues(regularDeviceInfo.mp)
    }

    @Test
    fun metricProviderOverride_fullOverride() {
        assertTestMetricProviderValues(DeviceInfo(TestMetricProvider(), otherMetrics).mp)
    }

    @Test
    fun metricProviderOverride_partialOverride() {
        val partial = object : MetricProvider {
            override fun getOS() = "CustomOS"
            override fun getDevice() = "CustomDevice"
        }
        val deviceInfo = DeviceInfo(partial, TestMetricProvider())

        // overridden values
        assertEquals("CustomOS", deviceInfo.mp.getOS())
        assertEquals("CustomDevice", deviceInfo.mp.getDevice())

        // non-overridden values fall back to the platform's
        assertEquals("B", deviceInfo.mp.getOSVersion())
        assertEquals("D", deviceInfo.mp.getManufacturer())
        assertEquals("H", deviceInfo.mp.getLocale())
        assertEquals("66", deviceInfo.mp.getTimezoneOffset())
        assertNotNull(deviceInfo.mp.getAppVersion())
    }

    @Test
    fun metricProviderOverride_nullOverride() {
        assertTestMetricProviderValues(DeviceInfo(null, TestMetricProvider()).mp)
    }

    @Test
    fun metricProviderOverride_emptyOverride() {
        assertTestMetricProviderValues(DeviceInfo(object : MetricProvider {}, TestMetricProvider()).mp)
    }

    @Test
    fun metricProviderOverride_diskSpacesOverride() {
        val diskOverride = object : MetricProvider {
            override fun getDiskSpaces() = DiskMetric("100", "50")
        }
        val deviceInfo = DeviceInfo(diskOverride, TestMetricProvider())

        assertEquals(DiskMetric("100", "50"), deviceInfo.mp.getDiskSpaces())
        // other metrics keep the platform's values
        assertEquals("A", deviceInfo.mp.getOS())
    }

    @Test
    fun metricProviderOverride_timezoneAndRamOverride() {
        val override = object : MetricProvider {
            override fun getTimezoneOffset() = "120"
            override fun getTotalRAM() = "8192"
            override fun getRamTotal() = "8192"
            override fun getRamCurrent() = "4096"
        }
        val deviceInfo = DeviceInfo(override, TestMetricProvider())

        assertEquals("120", deviceInfo.mp.getTimezoneOffset())
        assertEquals("8192", deviceInfo.mp.getTotalRAM())
        assertEquals("8192", deviceInfo.mp.getRamTotal())
        assertEquals("4096", deviceInfo.mp.getRamCurrent())
    }

    /** Time zone, running time and app version have a value even when no provider measures them. */
    @Test
    fun ownDefaults_whenNoProviderHasAValue() {
        val mp = DeviceInfo(null, noMetrics).mp

        assertEquals(UtilsTime.timezoneOffsetMinutes().toString(), mp.getTimezoneOffset())
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, mp.getAppVersion())
        assertNotNull(mp.getRunningTime())
        assertNull(mp.getOS())
        assertNull(mp.getLocale())
        assertNull(mp.getDiskSpaces())
    }

    @Test
    fun platformAppVersion_winsOverTheDefault() {
        val platform = object : MetricProvider {
            override fun getAppVersion() = "2.3"
        }
        assertEquals("2.3", DeviceInfo(null, platform).mp.getAppVersion())
    }

    @Test
    fun getMetrics() {
        val expected = mapOf(
            "_device" to "C",
            "_os" to "A",
            "_os_version" to "B",
            "_carrier" to "G",
            "_resolution" to "E",
            "_density" to "F",
            "_locale" to "H",
            "_app_version" to DeviceInfo.DEFAULT_APP_VERSION,
            "_manufacturer" to "D",
            "_has_hinge" to "Z",
            "_device_type" to "K",
            "_store" to "J",
        )
        assertEquals(expected, decodedJson(regularDeviceInfo.getMetrics(null, ModuleLog())))
    }

    @Test
    fun getMetricsWithOverride() {
        val metricOverride = mapOf("123" to "bb", "456" to "cc", "Test" to "aa")

        val expected = mapOf(
            "_device" to "C",
            "_os" to "A",
            "_os_version" to "B",
            "_carrier" to "G",
            "_resolution" to "E",
            "_density" to "F",
            "_locale" to "H",
            "_app_version" to DeviceInfo.DEFAULT_APP_VERSION,
            "_manufacturer" to "D",
            "_device_type" to "K",
            "_has_hinge" to "Z",
            "_store" to "J",
            "123" to "bb",
            "456" to "cc",
            "Test" to "aa",
        )
        assertEquals(expected, decodedJson(regularDeviceInfo.getMetrics(metricOverride, ModuleLog())))
    }

    @Test
    fun getMetricsWithOverride_2() {
        val metricOverride = mapOf(
            "_device" to "a1",
            "_os" to "b2",
            "_os_version" to "c3",
            "_carrier" to "d1",
            "_resolution" to "d2",
            "_density" to "d3",
            "_locale" to "d4",
            "_app_version" to "d5",
            "asd" to "123",
        )

        val expected = mapOf(
            "_device" to "a1",
            "_os" to "b2",
            "_os_version" to "c3",
            "_carrier" to "d1",
            "_resolution" to "d2",
            "_density" to "d3",
            "_locale" to "d4",
            "_app_version" to "d5",
            "_manufacturer" to "D",
            "_has_hinge" to "Z",
            "_device_type" to "K",
            "_store" to "J",
            "asd" to "123",
        )
        assertEquals(expected, decodedJson(regularDeviceInfo.getMetrics(metricOverride, ModuleLog())))
    }

    @Test
    fun getMetrics_skipsOverridesWithAnEmptyKeyOrNoValue() {
        val log = ModuleLog()
        val warnings = mutableListOf<String>()
        log.SetListener { message, level -> if (level == ModuleLog.LogLevel.Warning) warnings += message }

        val metrics = decodedJson(regularDeviceInfo.getMetrics(mapOf("" to "x", "_os" to null, "kept" to "y"), log))

        assertEquals("A", metrics["_os"])
        assertEquals("y", metrics["kept"])
        assertTrue("" !in metrics)
        assertEquals(
            listOf(
                "[DeviceInfo] getMetrics, Provided metric override key can't be null or empty",
                "[DeviceInfo] getMetrics, Provided metric override value can't be null, key:[_os]",
            ),
            warnings,
        )
        assertEquals(2, log.pendingLogCodes()["w700"])
    }

    @Test
    fun getMetrics_leavesOutMetricsWithoutAValue() {
        val emptyCarrier = object : MetricProvider {
            override fun getOS() = "A"
            override fun getCarrier() = ""
        }
        assertEquals(
            mapOf("_os" to "A", "_app_version" to DeviceInfo.DEFAULT_APP_VERSION),
            decodedJson(DeviceInfo(null, emptyCarrier).getMetrics(null, ModuleLog())),
        )
    }

    /** An empty carrier from the app's provider leaves the carrier out, whatever the platform's provider reads. */
    @Test
    fun getMetrics_appProviderWithAnEmptyCarrierLeavesItOut() {
        val withoutCarrier = object : MetricProvider {
            override fun getCarrier() = ""
        }
        val metrics = decodedJson(DeviceInfo(withoutCarrier, TestMetricProvider()).getMetrics(null, ModuleLog()))

        assertTrue("_carrier" !in metrics, metrics.toString())
        assertEquals("A", metrics["_os"])
    }

    @Test
    fun metricProviderOverride_metricsJson() {
        val partial = object : MetricProvider {
            override fun getOS() = "CustomOS"
            override fun getDevice() = "CustomDevice"
            override fun getManufacturer() = "CustomMfg"
        }
        val json = decodedJson(DeviceInfo(partial, TestMetricProvider()).getMetrics(null, ModuleLog()))

        assertEquals("CustomOS", json["_os"])
        assertEquals("CustomDevice", json["_device"])
        assertEquals("CustomMfg", json["_manufacturer"])
        // non-overridden metrics keep the platform's values
        assertEquals("B", json["_os_version"])
    }

    @Test
    fun getAppVersionWithOverride() {
        val metricOverride = mutableMapOf<String, String?>("_app_version" to "d5")

        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, regularDeviceInfo.getAppVersionWithOverride(null))
        assertEquals("d5", regularDeviceInfo.getAppVersionWithOverride(metricOverride))

        metricOverride["_app_version"] = null
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, regularDeviceInfo.getAppVersionWithOverride(metricOverride))

        metricOverride["_app_version"] = ""
        assertEquals("", regularDeviceInfo.getAppVersionWithOverride(metricOverride))
    }

    @Test
    fun metricsHealthCheck_carryOnlyTheAppVersion() {
        assertEquals(mapOf("_app_version" to DeviceInfo.DEFAULT_APP_VERSION), decodedJson(regularDeviceInfo.getMetricsHealthCheck(null)))
        assertEquals(mapOf("_app_version" to "d5"), decodedJson(regularDeviceInfo.getMetricsHealthCheck(mapOf("_app_version" to "d5", "_os" to "x"))))
        assertEquals(mapOf("_app_version" to DeviceInfo.DEFAULT_APP_VERSION), decodedJson(regularDeviceInfo.getMetricsHealthCheck(mapOf("_app_version" to null))))
    }

    @Test
    fun crashMetrics_carryTheDeviceStateOfTheCrash() {
        val expected = mapOf(
            "_device" to "C",
            "_os" to "A",
            "_os_version" to "B",
            "_resolution" to "E",
            "_app_version" to DeviceInfo.DEFAULT_APP_VERSION,
            "_manufacturer" to "D",
            "_has_hinge" to "Z",
            "_cpu" to "N",
            "_opengl" to "O",
            "_root" to "T",
            "_ram_total" to "48",
            "_disk_total" to "45",
            "_ram_current" to "12",
            "_disk_current" to "23",
            "_bat" to "6",
            "_run" to "88",
            "_orientation" to "S",
            "_online" to "U",
            "_muted" to "V",
            "_background" to "true",
        )
        assertEquals<Map<String, Any>>(expected, regularDeviceInfo.getCrashMetrics(false, null))
    }

    @Test
    fun crashMetrics_ofANativeCrashLeaveOutTheCurrentState() {
        val expected = mapOf(
            "_device" to "C",
            "_os" to "A",
            "_os_version" to "B",
            "_resolution" to "E",
            "_app_version" to DeviceInfo.DEFAULT_APP_VERSION,
            "_manufacturer" to "D",
            "_has_hinge" to "Z",
            "_cpu" to "N",
            "_opengl" to "O",
            "_root" to "T",
            "_ram_total" to "48",
            "_disk_total" to "45",
            "_native_cpp" to true,
        )
        assertEquals<Map<String, Any>>(expected, regularDeviceInfo.getCrashMetrics(true, null))
    }

    /** Crash metrics take the overrides of the metrics they share with sessions, and only those. */
    @Test
    fun crashMetrics_takeOnlyTheCommonOverrides() {
        val metricOverride = mapOf(
            "_device" to "a1",
            "_os" to "a2",
            "_os_version" to "a3",
            "_resolution" to "a4",
            "_app_version" to "a5",
            "_manufacturer" to "a6",
            "_has_hinge" to "a7",
            "_cpu" to "not applied",
            "custom" to "not applied",
        )
        val metrics = regularDeviceInfo.getCrashMetrics(true, metricOverride)

        assertEquals(
            listOf("a1", "a2", "a3", "a4", "a5", "a6", "a7"),
            listOf("_device", "_os", "_os_version", "_resolution", "_app_version", "_manufacturer", "_has_hinge").map { metrics[it] },
        )
        assertEquals("N", metrics["_cpu"])
        assertTrue("custom" !in metrics)
    }

    @Test
    fun commonMetrics_keepTheMeasuredValueForAnOverrideWithoutValue() {
        val metrics = regularDeviceInfo.getCommonMetrics(mapOf("_os" to null, "_device" to "a1"))

        assertEquals("A", metrics["_os"])
        assertEquals("a1", metrics["_device"])
    }

    @Test
    fun crashMetrics_reportWhetherTheAppIsInTheBackground() {
        assertEquals("true", regularDeviceInfo.isInBackground())

        regularDeviceInfo.inForeground()
        assertEquals("false", regularDeviceInfo.getCrashMetrics(false, null)["_background"])

        regularDeviceInfo.inBackground()
        assertEquals("true", regularDeviceInfo.getCrashMetrics(false, null)["_background"])
    }

    @Test
    fun crashMetrics_withoutDiskSpacesLeaveOutTheDiskMetrics() {
        val metrics = DeviceInfo(null, noMetrics).getCrashMetrics(false, null)

        assertTrue("_disk_total" !in metrics)
        assertTrue("_disk_current" !in metrics)
    }
}
