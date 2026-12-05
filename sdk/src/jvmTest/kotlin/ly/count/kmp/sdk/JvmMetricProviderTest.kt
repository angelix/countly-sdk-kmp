// Tests the device metrics measured on the JVM: the OS, CPU, memory and disk the JVM reports, the
// app version the app gives, and the metrics that have no meaning on a desktop or server.
package ly.count.kmp.sdk

import java.awt.DisplayMode
import java.awt.GraphicsEnvironment
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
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

    /** The test task runs with java.awt.headless=true, as a server does. */
    @Test
    fun headlessResolutionIsNull() {
        assertTrue(GraphicsEnvironment.isHeadless())
        assertNull(provider.getResolution())
    }

    @Test
    fun resolutionIsTheDisplayModeSize() {
        assertEquals("2560x1440", JvmMetricProvider.resolutionText(DisplayMode(2560, 1440, 32, 60)))
    }

    /** Reading the screen fails without a display, here because the JVM is headless. */
    @Test
    fun unreadableScreen_resolutionIsNull() {
        assertNull(JvmMetricProvider.screenResolution())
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

    /** The JVM does not tell these; time zone and running time come from DeviceInfo. */
    @Test
    fun metricsTheJvmDoesNotTell_areNull() {
        assertNull(provider.getDevice())
        assertNull(provider.getManufacturer())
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
