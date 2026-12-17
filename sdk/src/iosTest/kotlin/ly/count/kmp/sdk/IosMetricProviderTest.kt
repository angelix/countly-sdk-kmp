// Tests the device metrics measured on iOS, on the simulator: each metric's value and format, and
// the metrics the iOS SDK does not send, which are left out.
package ly.count.kmp.sdk

import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.UIKit.UIDeviceOrientation
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosMetricProviderTest {
    private val provider = IosMetricProvider(readsDiskSpace = false)

    @Test
    fun osIsIos() {
        assertEquals("iOS", provider.getOS())
    }

    @Test
    fun osVersionMatchesDevice() {
        assertEquals(UIDevice.currentDevice.systemVersion, provider.getOSVersion())
    }

    @Test
    fun platformProviderIsTheIosProvider() {
        assertEquals("iOS", createPlatformMetricProvider(PlatformContext(), ModuleLog()).getOS())
    }

    @Test
    fun resolutionFormat() {
        assertEquals("1179x2556", IosMetricProvider.resolutionText(1179.0, 2556.0))
        assertNull(IosMetricProvider.resolutionText(0.0, 0.0))
        assertNull(IosMetricProvider.resolutionText(1179.0, 0.0))
    }

    @Test
    fun densityIsTheScreenScale() {
        assertEquals("@3x", IosMetricProvider.densityText(3.0))
        assertEquals("@2x", IosMetricProvider.densityText(2.0))
    }

    /** The test process runs without a UIApplication, so UIKit reports a screen of 0x0 there. */
    @Test
    fun withoutAScreen_screenMetricsAreLeftOut() {
        assertNull(provider.getResolution())
        assertNull(provider.getDensity())
    }

    @Test
    fun deviceIsSimulatorModel() {
        assertTrue(provider.getDevice().orEmpty().isNotEmpty())
    }

    @Test
    fun localeFormat() {
        val locale = provider.getLocale()
        assertTrue(Regex("^[a-z]{2,3}(_[A-Z]{2})?").containsMatchIn(locale.orEmpty()), "locale: $locale")
    }

    @Test
    fun deviceTypeFollowsTheInterfaceIdiom() {
        assertTrue(provider.getDeviceType() in setOf("mobile", "tablet"), "device type: ${provider.getDeviceType()}")
    }

    @Test
    fun cpuIsTheArchitecture() {
        assertEquals("arm64", provider.getCpu())
    }

    @Test
    fun ramTotalIsThePhysicalMemory() {
        val totalMb = (NSProcessInfo.processInfo.physicalMemory / 1_048_576uL).toString()
        assertEquals(totalMb, provider.getRamTotal())
        assertEquals(totalMb, provider.getTotalRAM())

        val current = provider.getRamCurrent()!!.toLong()
        assertTrue(current in 1..totalMb.toLong(), "current RAM: $current of $totalMb")
    }

    @Test
    fun diskSpaces_areLeftOutUnlessTheyAreToBeRead() {
        assertNull(provider.getDiskSpaces())
    }

    @Test
    fun diskSpacesPositive() {
        val disk = assertNotNull(IosMetricProvider(readsDiskSpace = true).getDiskSpaces())
        val total = disk.totalMb.toLong()
        val used = disk.usedMb.toLong()
        assertTrue(total > 0, "total: $total")
        assertTrue(used in 1..total, "used: $used of $total")

        // the simulator shares the Mac's disk, whose free space other processes change meanwhile
        val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(NSHomeDirectory(), null)!!
        val freeMb = (attributes[NSFileSystemFreeSize] as NSNumber).longLongValue / 1_048_576L
        assertTrue(abs(total - freeMb - used) < 1024, "used: $used, total: $total, free: $freeMb")
    }

    @Test
    fun batteryLevel_isAWholePercentageWhenTheStateIsKnown() {
        assertNull(IosMetricProvider.batteryPercent(UIDeviceBatteryState.UIDeviceBatteryStateUnknown, 0.5f))
        assertEquals("42", IosMetricProvider.batteryPercent(UIDeviceBatteryState.UIDeviceBatteryStateUnplugged, 0.42f))
        assertEquals("100", IosMetricProvider.batteryPercent(UIDeviceBatteryState.UIDeviceBatteryStateFull, 1.0f))
    }

    /** Battery monitoring is off unless the app turns it on, so the level is unknown. */
    @Test
    fun batteryLevel_withoutMonitoring_isLeftOut() {
        assertNull(provider.getBatteryLevel())
    }

    @Test
    fun orientationNames() {
        val expected = mapOf(
            UIDeviceOrientation.UIDeviceOrientationUnknown to "Unknown",
            UIDeviceOrientation.UIDeviceOrientationPortrait to "Portrait",
            UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown to "PortraitUpsideDown",
            UIDeviceOrientation.UIDeviceOrientationLandscapeLeft to "LandscapeLeft",
            UIDeviceOrientation.UIDeviceOrientationLandscapeRight to "LandscapeRight",
            UIDeviceOrientation.UIDeviceOrientationFaceUp to "FaceUp",
            UIDeviceOrientation.UIDeviceOrientationFaceDown to "FaceDown",
        )
        assertEquals(expected, expected.keys.associateWith { IosMetricProvider.orientationName(it.value) })
        assertNull(IosMetricProvider.orientationName(42L))
    }

    @Test
    fun orientationIsANamedOrientation() {
        assertNotNull(provider.getOrientation())
    }

    @Test
    fun jailbroken_whenTheShellCanBeOpened() {
        val path = NSTemporaryDirectory() + NSUUID().UUIDString
        NSFileManager.defaultManager.createFileAtPath(path, null, null)
        try {
            assertEquals("true", IosMetricProvider.fileOpensStatus(path))
            assertEquals("false", IosMetricProvider.fileOpensStatus("$path-missing"))
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(path, null)
        }
        assertTrue(provider.isRooted() in setOf("true", "false"))
    }

    @Test
    fun online_whenWifiOrCellularHasAnIpv4Address() {
        assertEquals("true", IosMetricProvider.onlineStatus(listOf("lo0", "en0")))
        assertEquals("true", IosMetricProvider.onlineStatus(listOf("pdp_ip0")))
        assertEquals("false", IosMetricProvider.onlineStatus(listOf("lo0", "utun3")))
        assertEquals("false", IosMetricProvider.onlineStatus(emptyList()))
        // the loopback interface always has an IPv4 address, so reading the interfaces works
        assertTrue("lo0" in IosMetricProvider.ipv4InterfaceNames(), "interfaces: ${IosMetricProvider.ipv4InterfaceNames()}")
        assertTrue(provider.isOnline() in setOf("true", "false"))
    }

    /** From iOS 16.4 the carrier name is no longer available, so it is left out. */
    @Test
    fun carrierIsLeftOut() {
        assertNull(provider.getCarrier())
    }

    /** The test binary has no Info.plist, so the SDK's default version is used. */
    @Test
    fun appVersionWithoutABundleVersion_isLeftToTheSdk() {
        assertNull(provider.getAppVersion())
    }

    /** These metrics have no iOS counterpart in the iOS SDK; time zone and running time come from DeviceInfo. */
    @Test
    fun metricsTheIosSdkDoesNotSend_areLeftOut() {
        assertNull(provider.getManufacturer())
        assertNull(provider.getStore())
        assertNull(provider.getOpenGL())
        assertNull(provider.isMuted())
        assertNull(provider.hasHinge())
        assertNull(provider.getTimezoneOffset())
        assertNull(provider.getRunningTime())
    }
}
