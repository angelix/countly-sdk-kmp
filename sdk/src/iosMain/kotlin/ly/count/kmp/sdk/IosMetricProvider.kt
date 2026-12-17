// Measures the device metrics on iOS as the Countly iOS SDK does: the device model and CPU from
// sysctl, the OS, battery, orientation and idiom from UIDevice, the screen from UIScreen, memory
// from Mach and NSProcessInfo, disk space from the home directory's file system when the app asks
// for it, and whether the device is online from its network interfaces. Metrics the iOS SDK does
// not send are left out.
package ly.count.kmp.sdk

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import platform.CoreTelephony.CTTelephonyNetworkInfo
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSFileSystemSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSProcessInfo
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.UIKit.UIScreen
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.darwin.HOST_VM_INFO
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.host_statistics
import platform.darwin.ifaddrs
import platform.darwin.integer_tVar
import platform.darwin.mach_host_self
import platform.darwin.mach_msg_type_number_tVar
import platform.darwin.sysctlbyname
import platform.darwin.vm_page_size
import platform.darwin.vm_statistics_data_t
import platform.posix.AF_INET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.size_tVar
import kotlin.math.abs

/** Measures the device metrics of the iOS device the app runs on, its disk space only when [readsDiskSpace]. */
internal class IosMetricProvider(private val readsDiskSpace: Boolean) : MetricProvider {
    private val networkInfo by lazy { CTTelephonyNetworkInfo() }

    override fun getOS(): String = "iOS"

    override fun getOSVersion(): String = UIDevice.currentDevice.systemVersion

    override fun getDevice(): String? = sysctlText("hw.machine")

    /**
     * Returns the screen's size in pixels in portrait orientation as "WxH", or null when UIKit
     * reports no screen size, as in a process without a UIApplication.
     */
    override fun getResolution(): String? = UIScreen.mainScreen.nativeBounds.useContents { resolutionText(size.width, size.height) }

    /** Returns the screen's scale as "@Nx", or null when UIKit reports no screen size. */
    override fun getDensity(): String? = if (getResolution() == null) null else densityText(UIScreen.mainScreen.scale)

    override fun getCarrier(): String? {
        //Note: "carrierName" is deprecated and returns '--' value for apps that are built with the iOS 16.4 SDK or later.
        val carrierNameRemoved = cValue<platform.Foundation.NSOperatingSystemVersion> {
            majorVersion = 16
            minorVersion = 4
            patchVersion = 0
        }
        if (NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(carrierNameRemoved)) {
            return null
        }
        @Suppress("DEPRECATION")
        return networkInfo.subscriberCellularProvider?.carrierName
    }

    override fun getLocale(): String = NSLocale.currentLocale.localeIdentifier

    override fun getAppVersion(): String? = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String

    override fun getDeviceType(): String = if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) "tablet" else "mobile"

    override fun getTotalRAM(): String = (totalRam() / BYTES_IN_MB).toString()

    /** Returns the RAM in use: the physical memory without the free pages. */
    override fun getRamCurrent(): String? {
        val free = freeRam() ?: return null
        return ((totalRam() - free) / BYTES_IN_MB).toString()
    }

    override fun getRamTotal(): String = getTotalRAM()

    override fun getCpu(): String? =
        when (sysctlInt("hw.cputype")) {
            CPU_TYPE_ARM64 -> "arm64"
            CPU_TYPE_ARM -> "armv7"
            CPU_TYPE_ARM64_32 -> "arm64_32"
            else -> null
        }

    override fun getBatteryLevel(): String? = batteryPercent(UIDevice.currentDevice.batteryState, UIDevice.currentDevice.batteryLevel)

    override fun getOrientation(): String? = orientationName(UIDevice.currentDevice.orientation.value)

    override fun isRooted(): String = fileOpensStatus("/bin/bash")

    override fun isOnline(): String = onlineStatus(ipv4InterfaceNames())

    override fun getDiskSpaces(): DiskMetric? {
        if (!readsDiskSpace) {
            return null
        }
        val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(NSHomeDirectory(), null) ?: return null
        val total = (attributes[NSFileSystemSize] as? NSNumber)?.unsignedLongLongValue ?: return null
        val free = (attributes[NSFileSystemFreeSize] as? NSNumber)?.unsignedLongLongValue ?: return null
        return DiskMetric((total / BYTES_IN_MB).toString(), ((total - free) / BYTES_IN_MB).toString())
    }

    private fun totalRam(): ULong = NSProcessInfo.processInfo.physicalMemory

    private fun freeRam(): ULong? = memScoped {
        val vms = alloc<vm_statistics_data_t>()
        val count = alloc<mach_msg_type_number_tVar>()
        count.value = (sizeOf<vm_statistics_data_t>() / sizeOf<integer_tVar>()).convert()
        if (host_statistics(mach_host_self(), HOST_VM_INFO, vms.ptr.reinterpret(), count.ptr) != 0) {
            return null
        }
        vm_page_size * vms.free_count.toULong()
    }

    private fun sysctlText(name: String): String? = memScoped {
        val size = alloc<size_tVar>()
        if (sysctlbyname(name, null, size.ptr, null, 0u) != 0) {
            return null
        }
        val text = allocArray<ByteVar>(size.value.toInt())
        if (sysctlbyname(name, text, size.ptr, null, 0u) != 0) {
            return null
        }
        text.toKString()
    }

    private fun sysctlInt(name: String): Int? = memScoped {
        val value = alloc<IntVar>()
        val size = alloc<size_tVar>()
        size.value = sizeOf<IntVar>().convert()
        if (sysctlbyname(name, value.ptr, size.ptr, null, 0u) != 0) {
            return null
        }
        value.value
    }

    companion object {
        private const val BYTES_IN_MB = 1_048_576uL

        private const val CPU_TYPE_ARM = 12
        private const val CPU_TYPE_ARM64 = CPU_TYPE_ARM or 0x01000000
        private const val CPU_TYPE_ARM64_32 = CPU_TYPE_ARM or 0x02000000

        private val ORIENTATION_NAMES = listOf("Unknown", "Portrait", "PortraitUpsideDown", "LandscapeLeft", "LandscapeRight", "FaceUp", "FaceDown")

        /** Returns a screen size in pixels as "WxH", or null when either side is not positive. */
        internal fun resolutionText(widthPx: Double, heightPx: Double): String? =
            if (widthPx > 0 && heightPx > 0) "${widthPx.toLong()}x${heightPx.toLong()}" else null

        /** Returns a screen scale as "@Nx". */
        internal fun densityText(scale: Double): String = "@${scale.toInt()}x"

        /**
         * Returns the battery level in whole percent, or null when [state] is unknown, which means
         * battery monitoring is not enabled and the level cannot be read.
         */
        internal fun batteryPercent(state: UIDeviceBatteryState, level: Float): String? =
            if (state == UIDeviceBatteryState.UIDeviceBatteryStateUnknown) null else abs((level * 100).toInt()).toString()

        /** Returns the name of a UIDeviceOrientation value, or null for a value iOS does not define. */
        internal fun orientationName(orientation: Long): String? = ORIENTATION_NAMES.getOrNull(orientation.toInt())

        /** Returns "true" when the file at [path] can be opened for reading, otherwise "false". */
        internal fun fileOpensStatus(path: String): String {
            val file = fopen(path, "r") ?: return "false"
            fclose(file)
            return "true"
        }

        /** Returns "true" when Wi-Fi (en0) or cellular (pdp_ip0) is among [ipv4InterfaceNames], otherwise "false". */
        internal fun onlineStatus(ipv4InterfaceNames: List<String>): String =
            if (ipv4InterfaceNames.any { it == "en0" || it == "pdp_ip0" }) "true" else "false"

        /** Returns the names of the network interfaces that have an IPv4 address. */
        internal fun ipv4InterfaceNames(): List<String> = memScoped {
            val interfaces = alloc<CPointerVar<ifaddrs>>()
            if (getifaddrs(interfaces.ptr) != 0) {
                return emptyList()
            }
            val names = mutableListOf<String>()
            var current = interfaces.value
            while (current != null) {
                val entry = current.pointed
                if (entry.ifa_addr?.pointed?.sa_family?.toInt() == AF_INET) {
                    entry.ifa_name?.toKString()?.let { names += it }
                }
                current = entry.ifa_next
            }
            freeifaddrs(interfaces.value)
            names
        }
    }
}
