// Tests for CountlyConfig on iOS, where the SDK needs nothing from the app to find its storage, and where crash reports
// carry the device's disk space only when the app asks for it.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountlyConfigIosTest {
    @Test
    fun platformContextIsReadyWithoutSettings() {
        assertNotNull(CountlyConfig().platformContext)
        assertNotNull(CountlyConfig("key", "https://example.com").platformContext)
    }

    @Test
    fun crashReport_hasNoDiskSpaceByDefault() = runCountlyTest {
        val report = crashReport(deviceMetricsConfig())

        assertFalse(report.has("_disk_total"), "report: $report")
        assertFalse(report.has("_disk_current"), "report: $report")
    }

    @Test
    fun crashReport_hasTheDiskSpaceWhenTheAppAsksForIt() = runCountlyTest {
        val config = deviceMetricsConfig()

        assertSame(config, config.enableDiskSpaceInCrashReports())

        val report = crashReport(config)
        val total = report.getString("_disk_total").toLong()
        assertTrue(report.getString("_disk_current").toLong() in 1..total, "report: $report")
    }

    /** What the app's own metric provider gives is the app's to report, whatever the SDK reads itself. */
    @Test
    fun crashReport_hasTheDiskSpaceOfTheAppsMetricProvider() = runCountlyTest {
        val config = deviceMetricsConfig().setMetricProvider(
            object : MetricProvider {
                override fun getDiskSpaces(): DiskMetric = DiskMetric("2000", "500")
            },
        )

        val report = crashReport(config)

        assertEquals("2000", report.getString("_disk_total"))
        assertEquals("500", report.getString("_disk_current"))
    }

    /** A test config whose metrics are the device's own, in place of the fixed ones of the base config. */
    private fun TestScope.deviceMetricsConfig(): CountlyConfig = TestUtils.createBaseConfig(testScheduler).setMetricProvider(null)

    /** The report of a crash that an instance started with [config] records. */
    private fun TestScope.crashReport(config: CountlyConfig): JSONObject {
        val countly = Countly().init(config)
        countly.crashes().recordHandledException(RuntimeException("A failure"))
        val report = JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash"))
        countly.halt()
        return report
    }
}
