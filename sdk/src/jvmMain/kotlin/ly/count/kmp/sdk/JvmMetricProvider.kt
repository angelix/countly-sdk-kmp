// Measures the device metrics on the JVM as the Countly Java SDK does: the OS, its version and the
// CPU architecture from system properties, memory from the operating system's MXBean, disk space
// from the file-system roots and the locale from the JVM's default. The screen resolution is read
// only when the JVM has a display. Metrics with no desktop meaning are left out.
package ly.count.kmp.sdk

import java.awt.DisplayMode
import java.awt.GraphicsEnvironment
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale

/** Measures the device metrics of the machine the JVM runs on, with [appVersion] as the app's version. */
internal class JvmMetricProvider(private val appVersion: String?) : MetricProvider {
    override fun getOS(): String? = System.getProperty("os.name")

    override fun getOSVersion(): String? = System.getProperty("os.version")

    override fun getCpu(): String? = System.getProperty("os.arch")

    override fun getLocale(): String {
        val locale = Locale.getDefault()
        return locale.language + "_" + locale.country
    }

    override fun getAppVersion(): String? = appVersion

    /** Returns the default screen's resolution, or null when the JVM is headless, as on a server. */
    override fun getResolution(): String? = if (GraphicsEnvironment.isHeadless()) null else screenResolution()

    override fun getTotalRAM(): String? = osBean()?.let { (it.totalMemorySize / BYTES_IN_MB).toString() }

    /** Returns the RAM in use: the physical memory without the free memory. */
    override fun getRamCurrent(): String? = osBean()?.let { ((it.totalMemorySize - it.freeMemorySize) / BYTES_IN_MB).toString() }

    override fun getRamTotal(): String? = getTotalRAM()

    /** Returns the size and used space of all file-system roots together. */
    override fun getDiskSpaces(): DiskMetric {
        val roots = File.listRoots().orEmpty()
        val total = roots.sumOf { it.totalSpace }
        val free = roots.sumOf { it.usableSpace }
        return DiskMetric((total / BYTES_IN_MB).toString(), ((total - free) / BYTES_IN_MB).toString())
    }

    /** The operating system's MXBean, or null on a JVM that does not report physical memory. */
    private fun osBean(): com.sun.management.OperatingSystemMXBean? =
        ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean

    companion object {
        private const val BYTES_IN_MB = 1024L * 1024

        /**
         * Returns the default screen's resolution, or null when it cannot be read, as when the JVM is
         * headless or cannot reach the display.
         */
        internal fun screenResolution(): String? =
            try {
                resolutionText(GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.displayMode)
            } catch (t: Throwable) {
                null
            }

        /** Returns a display mode's size as "WxH". */
        internal fun resolutionText(mode: DisplayMode): String = "${mode.width}x${mode.height}"
    }
}
