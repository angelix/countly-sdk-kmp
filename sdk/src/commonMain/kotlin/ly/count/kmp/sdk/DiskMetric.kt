// The disk space figures a metric provider reports for crash reports.
package ly.count.kmp.sdk

/**
 * The disk space of the device.
 *
 * @property totalMb total disk space in megabytes
 * @property usedMb used (current) disk space in megabytes
 */
public data class DiskMetric(val totalMb: String, val usedMb: String)
