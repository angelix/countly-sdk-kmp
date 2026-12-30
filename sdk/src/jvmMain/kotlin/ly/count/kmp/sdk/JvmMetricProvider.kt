// Measures the device metrics on the JVM as the Countly Java SDK does: the OS, its version and the
// CPU architecture from system properties, memory from the operating system's MXBean, disk space
// from the file-system roots and the locale from the JVM's default. Unlike the Java SDK, it also
// reports the machine's model and manufacturer, which MachineIdentity.kt reads from the operating
// system. The screen resolution is not read, as reading it loads the desktop's graphics. Metrics
// with no desktop meaning are left out.
package ly.count.kmp.sdk

import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import java.util.concurrent.CompletableFuture

/** Measures the device metrics of the machine the JVM runs on, with [appVersion] as the app's version. */
internal class JvmMetricProvider(
    private val appVersion: String?,
    readMachine: () -> MachineIdentity = ::readMachineIdentity,
) : MetricProvider {
    /**
     * The machine's model and manufacturer, read once on a background thread from the provider's creation on, so that
     * the first request that carries them, which the app can make on its UI thread, does not wait for the operating
     * system's command. A metric asked for before the read ends waits for the rest of it.
     */
    private val machine: CompletableFuture<MachineIdentity> = CompletableFuture.supplyAsync { readMachine() }

    override fun getOS(): String? = System.getProperty("os.name")

    /** Returns the machine's model, such as Mac16,10, or null when the operating system does not tell it. */
    override fun getDevice(): String? = machine.join().model

    /** Returns the machine's manufacturer, or null when the operating system does not tell it. */
    override fun getManufacturer(): String? = machine.join().manufacturer

    override fun getOSVersion(): String? = System.getProperty("os.version")

    override fun getCpu(): String? = System.getProperty("os.arch")

    override fun getLocale(): String {
        val locale = Locale.getDefault()
        return locale.language + "_" + locale.country
    }

    override fun getAppVersion(): String? = appVersion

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

    /**
     * The operating system's MXBean, or null on a JVM that does not report physical memory. A Java runtime that holds
     * only some of the JDK's modules is one when it lacks jdk.management, whose class this bean is.
     */
    private fun osBean(): com.sun.management.OperatingSystemMXBean? =
        try {
            ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
        } catch (e: LinkageError) {
            //the runtime has no class of this name: it holds no jdk.management, or no java.management either
            null
        }

    companion object {
        private const val BYTES_IN_MB = 1024L * 1024
    }
}
