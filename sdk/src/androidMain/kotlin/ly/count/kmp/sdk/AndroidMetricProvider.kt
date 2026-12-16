// Measures the device metrics on Android: the device and its OS from Build, and the screen,
// carrier, store, device type and hardware state from the app's Context. Time zone and running
// time are left to DeviceInfo, which computes them the same way on every platform.
package ly.count.kmp.sdk

import android.app.ActivityManager
import android.app.UiModeManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import java.io.File
import java.util.Locale
import kotlin.concurrent.Volatile

/** Measures the device metrics of the device [context] runs on, logging through [L]. */
internal class AndroidMetricProvider(private val context: Context, private val L: ModuleLog) : MetricProvider {
    override fun getOS(): String = "Android"

    override fun getOSVersion(): String = Build.VERSION.RELEASE

    override fun getDevice(): String = Build.MODEL

    override fun getManufacturer(): String = Build.MANUFACTURER

    /**
     * Returns the non-scaled pixel resolution of the default display as "WxH", or the empty
     * string "" if resolution cannot be determined.
     */
    override fun getResolution(): String {
        // getSystemService or getDefaultDisplay can return null on some devices, though their documentation does
        // not say so, and a user reported the NPE that follows; any Throwable here gives the empty string
        var resolution = ""
        try {
            val metrics = UtilsDevice.getDisplayMetrics(context)
            resolution = "${metrics.widthPixels}x${metrics.heightPixels}"
        } catch (t: Throwable) {
            L.i("[DeviceInfo] Device resolution cannot be determined")
        }
        return resolution
    }

    override fun getDensity(): String = densityName(context.resources.displayMetrics.densityDpi)

    override fun getCarrier(): String {
        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager?
        val carrier = manager?.networkOperatorName
        if (carrier.isNullOrEmpty()) {
            L.i("[DeviceInfo] No carrier found")
            return ""
        }
        if (carrier == "--") {
            return ""
        }
        return carrier
    }

    override fun getLocale(): String {
        val locale = Locale.getDefault()
        return locale.language + "_" + locale.country
    }

    /** Returns the versionName of the app's package, or null when it has none. */
    override fun getAppVersion(): String? {
        try {
            return packageInfo().versionName
        } catch (e: PackageManager.NameNotFoundException) {
            L.i("[DeviceInfo] No app version found")
        }
        return null
    }

    private fun packageInfo(): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

    /** Returns the package name of the app that installed this app */
    override fun getStore(): String {
        var result: String? = ""
        try {
            result = installerPackageName()
        } catch (e: Exception) {
            L.d("[DeviceInfo, getStore] Can't get Installer package ")
        }
        if (result.isNullOrEmpty()) {
            L.d("[DeviceInfo, getStore] No store found")
            return ""
        }
        return result
    }

    private fun installerPackageName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }

    /**
     * Returns what kind of device this is. The potential values are:
     * ["console", "mobile", "tablet", "smarttv", "wearable", "embedded", "desktop"]
     * Android differentiates between ["mobile", "tablet", "smarttv"]
     */
    override fun getDeviceType(): String {
        if (isDeviceTv()) {
            return "smarttv"
        }
        if (isDeviceTablet()) {
            return "tablet"
        }
        return "mobile"
    }

    private fun isDeviceTablet(): Boolean =
        (context.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE

    private fun isDeviceTv(): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager? ?: return false
        return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    override fun getTotalRAM(): String? = memoryInfo()?.let { (it.totalMem / BYTES_IN_MB).toString() }

    /** Returns the RAM in use. */
    override fun getRamCurrent(): String? = memoryInfo()?.let { (it.totalMem / BYTES_IN_MB - it.availMem / BYTES_IN_MB).toString() }

    /** Returns the total device RAM amount. */
    override fun getRamTotal(): String? = getTotalRAM()

    private fun memoryInfo(): ActivityManager.MemoryInfo? {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager? ?: return null
        return ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
    }

    override fun getCpu(): String? = Build.SUPPORTED_ABIS.firstOrNull()

    override fun getOpenGL(): String {
        val featureInfos: Array<FeatureInfo>? = context.packageManager.systemAvailableFeatures
        for (featureInfo in featureInfos.orEmpty()) {
            // Null feature name means this feature is the open gl es version feature.
            if (featureInfo.name == null) {
                return if (featureInfo.reqGlEsVersion != FeatureInfo.GL_ES_VERSION_UNDEFINED) {
                    ((featureInfo.reqGlEsVersion and 0xffff0000.toInt()) shr 16).toString()
                } else {
                    "1" // Lack of property means OpenGL ES version 1
                }
            }
        }
        return "1"
    }

    override fun getDiskSpaces(): DiskMetric {
        var totalBytes = 0L
        var usedBytes = 0L
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager?
        // StorageStatsManager is there from Android 8.0 on
        if (sm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                for (sv in sm.storageVolumes) {
                    if (sv.isPrimary) {
                        val stm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                        totalBytes += stm.getTotalBytes(StorageManager.UUID_DEFAULT)
                        usedBytes += stm.getTotalBytes(StorageManager.UUID_DEFAULT) - stm.getFreeBytes(StorageManager.UUID_DEFAULT)
                    }
                }
            } catch (e: Exception) {
                L.w("[DeviceInfo] getDiskSpaces, Got exception while trying to get all volumes storage", e)
            }
        } else {
            try {
                val statFs = StatFs(Environment.getDataDirectory().absolutePath) // /data
                totalBytes = statFs.blockCountLong * statFs.blockSizeLong
                usedBytes = totalBytes - statFs.availableBlocksLong * statFs.blockSizeLong
            } catch (e: Exception) {
                L.w("[DeviceInfo] getDiskSpaces, Got exception while trying to get all volumes storage", e)
            }
        }
        val totalMb = totalBytes / BYTES_IN_MB
        val usedMb = usedBytes / BYTES_IN_MB
        L.d("[DeviceInfo] getDiskSpaces, totalSpaceInMB:[$totalMb], usedSpaceInMB:[$usedMb]")
        return DiskMetric(totalMb.toString(), usedMb.toString())
    }

    /** Returns the battery level in percent from the last battery broadcast, or null when there is none. */
    override fun getBatteryLevel(): String? {
        try {
            val batteryChanged = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryIntent: Intent? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.registerReceiver(null, batteryChanged, null, null, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    context.registerReceiver(null, batteryChanged)
                }
            if (batteryIntent != null) {
                val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)

                // a missing level or scale reads as -1, and a scale of 0 would divide by zero: no percentage then
                if (level > -1 && scale > 0) {
                    return (level.toFloat() / scale.toFloat() * 100.0f).toString()
                }
            }
        } catch (e: Exception) {
            L.i("Can't get battery level")
        }
        return null
    }

    override fun getOrientation(): String? = orientationName(context.resources.configuration.orientation)

    override fun isRooted(): String = rootedStatus ?: suBinaryStatus(SU_PATHS).also { rootedStatus = it }

    @Suppress("DEPRECATION")
    override fun isOnline(): String? {
        try {
            val conMgr = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
            val activeNetwork = conMgr?.activeNetworkInfo
            if (activeNetwork != null && activeNetwork.isAvailable && activeNetwork.isConnected) {
                return "true"
            }
            return "false"
        } catch (e: Exception) {
            L.w("isOnline, Got exception determining network connectivity", e)
        }
        return null
    }

    override fun isMuted(): String =
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            when (audio.ringerMode) {
                AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE -> "true"
                else -> "false"
            }
        } catch (thr: Throwable) {
            "false"
        }

    override fun hasHinge(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE).toString()
        } else {
            "false"
        }

    companion object {
        private const val BYTES_IN_MB = 1_048_576L

        /** The well known paths of a su binary on rooted devices. */
        private val SU_PATHS = listOf(
            "/sbin/su", "/system/bin/su", "/system/xbin/su", "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su",
            "/system/bin/failsafe/su", "/data/local/su",
        )

        /** Whether a su binary exists, checked once per process: "true" or "false", or null until checked. */
        @Volatile
        private var rootedStatus: String? = null

        /** Returns "true" when a file exists at one of [suPaths], otherwise "false". */
        internal fun suBinaryStatus(suPaths: List<String>): String = if (suPaths.any { File(it).exists() }) "true" else "false"

        /** Returns the name of the density class of a screen with [densityDpi]. */
        internal fun densityName(densityDpi: Int): String =
            when (densityDpi) {
                DisplayMetrics.DENSITY_LOW -> "LDPI"
                DisplayMetrics.DENSITY_MEDIUM -> "MDPI"
                DisplayMetrics.DENSITY_TV -> "TVDPI"
                DisplayMetrics.DENSITY_HIGH -> "HDPI"
                DisplayMetrics.DENSITY_260, DisplayMetrics.DENSITY_280, DisplayMetrics.DENSITY_300, DisplayMetrics.DENSITY_XHIGH -> "XHDPI"
                DisplayMetrics.DENSITY_340, DisplayMetrics.DENSITY_360, DisplayMetrics.DENSITY_400, DisplayMetrics.DENSITY_420,
                DisplayMetrics.DENSITY_XXHIGH,
                -> "XXHDPI"
                DisplayMetrics.DENSITY_560, DisplayMetrics.DENSITY_XXXHIGH -> "XXXHDPI"
                else -> "other"
            }

        /** Returns the name of a [Configuration.orientation] value, or null for a value Android does not define. */
        @Suppress("DEPRECATION")
        internal fun orientationName(orientation: Int): String? =
            when (orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> "Landscape"
                Configuration.ORIENTATION_PORTRAIT -> "Portrait"
                Configuration.ORIENTATION_SQUARE -> "Square"
                Configuration.ORIENTATION_UNDEFINED -> "Unknown"
                else -> null
            }
    }
}
