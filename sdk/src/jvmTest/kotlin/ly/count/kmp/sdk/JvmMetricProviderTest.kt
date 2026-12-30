// Tests the device metrics measured on the JVM: the OS, CPU, memory and disk the JVM reports, the
// machine's model and manufacturer, the app version the app gives, the screen resolution it never
// reads, and the metrics that have no meaning on a desktop or server.
package ly.count.kmp.sdk

import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JvmMetricProviderTest {
    private val provider = JvmMetricProvider("1.2.3")

    private val osBean get() = ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean

    @Test
    fun osMatchesSystemProperty() {
        assertEquals(System.getProperty("os.name"), provider.getOS())
        assertEquals(System.getProperty("os.version"), provider.getOSVersion())
    }

    @Test
    fun cpuIsTheOsArchitecture() {
        assertEquals(System.getProperty("os.arch"), provider.getCpu())
    }

    /**
     * The screen resolution is not read, even on a machine with a display: reading it would load the desktop's
     * graphics, which on macOS gives the process a Dock icon. An app gives it through a metric provider.
     */
    @Test
    fun resolutionIsNotRead() {
        assertNull(provider.getResolution())
    }

    @Test
    fun carrierIsNull() {
        assertNull(provider.getCarrier())
    }

    /** Metrics with no desktop meaning are left out of requests. */
    @Test
    fun metricsWithoutADesktopMeaning_areNull() {
        assertNull(provider.getBatteryLevel())
        assertNull(provider.getOrientation())
        assertNull(provider.isMuted())
        assertNull(provider.hasHinge())
        assertNull(provider.getOpenGL())
        assertNull(provider.getStore())
        assertNull(provider.getDensity())
    }

    /** The device is the machine's model, made by its manufacturer, as the operating system tells them. */
    @Test
    fun deviceAndManufacturerAreTheMachines() {
        val machine = readMachineIdentity()
        assertEquals(machine.model, provider.getDevice())
        assertEquals(machine.manufacturer, provider.getManufacturer())
    }

    /**
     * The machine is read on another thread as soon as the provider is made, before any metric asks for it, so that the
     * first request, which can be made on the app's UI thread, does not wait for the operating system's command.
     */
    @Test
    fun machineIsReadInTheBackgroundFromTheStart() {
        val read = CountDownLatch(1)
        var readingThread: Thread? = null
        val provider = JvmMetricProvider(null) {
            readingThread = Thread.currentThread()
            read.countDown()
            MachineIdentity("Model", "Maker")
        }
        assertTrue(read.await(5, TimeUnit.SECONDS), "the machine was read before any metric asked for it")
        assertNotEquals(Thread.currentThread(), readingThread)
        assertEquals("Model", provider.getDevice())
        assertEquals("Maker", provider.getManufacturer())
    }

    @Test
    fun machineIsReadOnce() {
        val reads = AtomicInteger()
        val provider = JvmMetricProvider(null) { reads.incrementAndGet(); MachineIdentity("Model", "Maker") }
        repeat(2) {
            provider.getDevice()
            provider.getManufacturer()
        }
        assertEquals(1, reads.get())
    }

    /** The JVM does not tell these; time zone and running time come from DeviceInfo. */
    @Test
    fun metricsTheJvmDoesNotTell_areNull() {
        assertNull(provider.getDeviceType())
        assertNull(provider.isRooted())
        assertNull(provider.isOnline())
        assertNull(provider.getTimezoneOffset())
        assertNull(provider.getRunningTime())
    }

    @Test
    fun appVersionComesFromConstructor() {
        assertEquals("1.2.3", provider.getAppVersion())
        assertNull(JvmMetricProvider(null).getAppVersion())
    }

    @Test
    fun platformProviderTakesTheAppVersionOfThePlatformContext() {
        val directory = Files.createTempDirectory("countly-kmp-test").toFile()
        try {
            val platformProvider = createPlatformMetricProvider(PlatformContext(directory.path, "4.5"), ModuleLog())
            assertEquals("4.5", platformProvider.getAppVersion())
            assertEquals(System.getProperty("os.name"), platformProvider.getOS())
            assertNull(createPlatformMetricProvider(PlatformContext(directory.path), ModuleLog()).getAppVersion())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun localeFormat() {
        val defaultLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.Builder().setLanguage("ab").setRegion("CD").build())
            assertEquals("ab_CD", provider.getLocale())
        } finally {
            Locale.setDefault(defaultLocale)
        }
    }

    @Test
    fun ramComesFromTheOperatingSystem() {
        val totalMb = osBean.totalMemorySize / 1_048_576L
        assertEquals(totalMb.toString(), provider.getRamTotal())
        assertEquals(totalMb.toString(), provider.getTotalRAM())

        // free memory changes while the test runs
        val usedMb = (osBean.totalMemorySize - osBean.freeMemorySize) / 1_048_576L
        val current = provider.getRamCurrent()!!.toLong()
        assertTrue(current in 1..totalMb, "current RAM: $current of $totalMb")
        assertTrue(abs(current - usedMb) < 1024, "current RAM: $current, used: $usedMb")
    }

    @Test
    fun diskSpacesComeFromTheFileSystemRoots() {
        val roots = File.listRoots()
        val totalMb = roots.sumOf { it.totalSpace } / 1_048_576L
        val usedMb = (roots.sumOf { it.totalSpace } - roots.sumOf { it.usableSpace }) / 1_048_576L

        val disk = provider.getDiskSpaces()
        assertEquals(totalMb.toString(), disk.totalMb)
        // free space changes while the test runs
        assertTrue(abs(disk.usedMb.toLong() - usedMb) < 1024, "used: ${disk.usedMb}, expected about $usedMb")
    }
}
