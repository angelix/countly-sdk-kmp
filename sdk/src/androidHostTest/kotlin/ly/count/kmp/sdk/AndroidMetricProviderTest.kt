// Tests the device metrics measured on Android, under Robolectric: each metric's value and format,
// and what is reported when the device cannot tell.
package ly.count.kmp.sdk

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Insets
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.Display
import android.view.DisplayCutout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.shadows.ShadowStatFs
import org.robolectric.shadows.StorageVolumeBuilder
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// SDK 35 is the newest Android level Robolectric runs on the JDK 17 toolchain; 36 and up need Java 21.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidMetricProviderTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val provider get() = AndroidMetricProvider(context, ModuleLog())

    private fun providerWith(context: Context) = AndroidMetricProvider(context, ModuleLog())

    @Test
    fun osIsAndroid() {
        assertEquals("Android", provider.getOS())
    }

    @Test
    fun osVersionDeviceAndManufacturerComeFromBuild() {
        assertEquals(Build.VERSION.RELEASE, provider.getOSVersion())
        assertEquals(Build.MODEL, provider.getDevice())
        assertEquals(Build.MANUFACTURER, provider.getManufacturer())
    }

    @Test
    fun platformProviderIsTheAndroidProvider() {
        assertEquals("Android", createPlatformMetricProvider(PlatformContext(context), ModuleLog()).getOS())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun resolutionMatchesDisplay() {
        assertEquals("1233x2673", provider.getResolution())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun resolution_leavesOutTheDisplayCutout() {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        shadowOf(display).setDisplayCutout(DisplayCutout(Insets.of(10, 80, 20, 40), null, null, null, null))

        assertEquals("1203x2553", provider.getResolution())
    }

    @Test
    fun resolution_whenItCannotBeRead_isEmpty() {
        val unreadable = AlteredContext(context, missingServices = setOf(Context.DISPLAY_SERVICE), resourcesFail = true)

        assertEquals("", providerWith(unreadable).getResolution())
    }

    @Test
    fun densityNames() {
        val expected = mapOf(
            DisplayMetrics.DENSITY_LOW to "LDPI",
            DisplayMetrics.DENSITY_MEDIUM to "MDPI",
            DisplayMetrics.DENSITY_TV to "TVDPI",
            DisplayMetrics.DENSITY_HIGH to "HDPI",
            DisplayMetrics.DENSITY_XHIGH to "XHDPI",
            DisplayMetrics.DENSITY_XXHIGH to "XXHDPI",
            DisplayMetrics.DENSITY_XXXHIGH to "XXXHDPI",
            DisplayMetrics.DENSITY_260 to "XHDPI",
            DisplayMetrics.DENSITY_280 to "XHDPI",
            DisplayMetrics.DENSITY_300 to "XHDPI",
            DisplayMetrics.DENSITY_340 to "XXHDPI",
            DisplayMetrics.DENSITY_360 to "XXHDPI",
            DisplayMetrics.DENSITY_400 to "XXHDPI",
            DisplayMetrics.DENSITY_420 to "XXHDPI",
            DisplayMetrics.DENSITY_560 to "XXXHDPI",
            0 to "other",
            1_234_567_890 to "other",
        )
        assertEquals(expected, expected.keys.associateWith { AndroidMetricProvider.densityName(it) })
    }

    @Test
    @Config(qualifiers = "xxhdpi")
    fun density_comesFromTheScreen() {
        assertEquals("XXHDPI", provider.getDensity())
    }

    @Test
    fun carrier_isTheNetworkOperatorName() {
        val telephonyManager = context.getSystemService(TelephonyManager::class.java)

        shadowOf(telephonyManager).setNetworkOperatorName("Verizon")
        assertEquals("Verizon", provider.getCarrier())

        shadowOf(telephonyManager).setNetworkOperatorName(null)
        assertEquals("", provider.getCarrier())

        shadowOf(telephonyManager).setNetworkOperatorName("")
        assertEquals("", provider.getCarrier())

        shadowOf(telephonyManager).setNetworkOperatorName("--")
        assertEquals("", provider.getCarrier())
    }

    @Test
    fun carrier_withoutTelephony_isEmpty() {
        assertEquals("", providerWith(AlteredContext(context, missingServices = setOf(Context.TELEPHONY_SERVICE))).getCarrier())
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
    fun appVersion_isTheVersionName() {
        val packageManager = context.packageManager
        val packageInfo = packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        packageInfo.versionName = "42.0"
        shadowOf(packageManager).installPackage(packageInfo)

        assertEquals("42.0", provider.getAppVersion())
    }

    /** An app version that cannot be read is left to the SDK's default. */
    @Test
    fun appVersion_ofAnUnknownPackage_isNull() {
        assertNull(providerWith(AlteredContext(context, packageName = "i.like.chicken")).getAppVersion())
    }

    @Test
    fun store_isTheInstallingPackage() {
        assertEquals("", provider.getStore())

        shadowOf(context.packageManager).setInstallSourceInfo(context.packageName, "com.android.vending", "com.android.vending")
        assertEquals("com.android.vending", provider.getStore())
    }

    @Test
    fun store_ofAnUnknownPackage_isEmpty() {
        assertEquals("", providerWith(AlteredContext(context, packageName = "i.like.chicken")).getStore())
    }

    @Test
    fun deviceType_ofAPhone_isMobile() {
        assertEquals("mobile", provider.getDeviceType())
    }

    @Test
    @Config(qualifiers = "large")
    fun deviceType_ofALargeScreen_isTablet() {
        assertEquals("tablet", provider.getDeviceType())
    }

    @Test
    fun deviceType_ofATelevision_isSmartTv() {
        shadowOf(context.getSystemService(UiModeManager::class.java)).setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)

        assertEquals("smarttv", provider.getDeviceType())
    }

    @Test
    fun ram_comesFromTheMemoryInfo() {
        val memoryInfo = ActivityManager.MemoryInfo().apply {
            totalMem = 4096L * 1_048_576L
            availMem = 1024L * 1_048_576L
        }
        shadowOf(context.getSystemService(ActivityManager::class.java)).setMemoryInfo(memoryInfo)

        assertEquals("4096", provider.getTotalRAM())
        assertEquals("4096", provider.getRamTotal())
        assertEquals("3072", provider.getRamCurrent())
    }

    @Test
    fun cpu_isThePreferredAbi() {
        assertEquals(Build.SUPPORTED_ABIS.firstOrNull(), provider.getCpu())
    }

    @Test
    fun openGL_isTheMajorVersionOfTheGlFeature() {
        // the device reports no features at all
        assertEquals("1", provider.getOpenGL())

        val packageManager = shadowOf(context.packageManager)

        packageManager.addSystemAvailableFeature(FeatureInfo().apply { reqGlEsVersion = 0x00030002 })
        assertEquals("3", provider.getOpenGL())

        packageManager.clearSystemAvailableFeatures()
        packageManager.addSystemAvailableFeature(FeatureInfo().apply { name = "android.hardware.camera" })
        packageManager.addSystemAvailableFeature(FeatureInfo().apply { reqGlEsVersion = FeatureInfo.GL_ES_VERSION_UNDEFINED })
        assertEquals("1", provider.getOpenGL())
    }

    @Test
    fun diskSpaces_comeFromThePrimaryVolume() {
        assertEquals(DiskMetric("0", "0"), provider.getDiskSpaces())

        val primary = StorageVolumeBuilder("primary", Files.createTempDirectory("volume").toFile(), "Internal", android.os.Process.myUserHandle(), "mounted")
            .setIsPrimary(true)
            .build()
        shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(primary)
        shadowOf(context.getSystemService(android.app.usage.StorageStatsManager::class.java))
            .setStorageDeviceFreeAndTotalBytes(StorageManager.UUID_DEFAULT, 1024L * 1_048_576L, 4096L * 1_048_576L)

        assertEquals(DiskMetric("4096", "3072"), provider.getDiskSpaces())
    }

    @Test
    fun diskSpaces_withoutStorageManager_comeFromTheDataDirectory() {
        val blocksPerMb = 1_048_576 / ShadowStatFs.BLOCK_SIZE
        ShadowStatFs.registerStats(Environment.getDataDirectory(), 2048 * blocksPerMb, 512 * blocksPerMb, 512 * blocksPerMb)

        val noStorageManager = AlteredContext(context, missingServices = setOf(Context.STORAGE_SERVICE))
        assertEquals(DiskMetric("2048", "1536"), providerWith(noStorageManager).getDiskSpaces())
    }

    /** Android before 8.0 does not tell the sizes of a storage volume: they are the data directory's. */
    @Test
    @Config(sdk = [24])
    fun diskSpaces_beforeAndroid8_comeFromTheDataDirectory() {
        val primary = StorageVolumeBuilder("primary", Files.createTempDirectory("volume").toFile(), "Internal", android.os.Process.myUserHandle(), "mounted")
            .setIsPrimary(true)
            .build()
        shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(primary)
        val blocksPerMb = 1_048_576 / ShadowStatFs.BLOCK_SIZE
        ShadowStatFs.registerStats(Environment.getDataDirectory(), 2048 * blocksPerMb, 512 * blocksPerMb, 512 * blocksPerMb)

        assertEquals(DiskMetric("2048", "1536"), provider.getDiskSpaces())
    }

    @Test
    fun batteryLevel_isThePercentageOfTheLastBatteryBroadcast() {
        assertNull(provider.getBatteryLevel())

        val batteryChanged = Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 50).putExtra(BatteryManager.EXTRA_SCALE, 200)
        assertEquals("25.0", providerWith(AlteredContext(context, stickyIntent = batteryChanged)).getBatteryLevel())

        val noScale = Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 50)
        assertNull(providerWith(AlteredContext(context, stickyIntent = noScale)).getBatteryLevel())
    }

    /** Android before 8.0 registers a receiver without flags, so the last battery broadcast is asked for without them. */
    @Test
    @Config(sdk = [24])
    fun batteryLevel_beforeAndroid8_isThePercentageOfTheLastBatteryBroadcast() {
        val batteryChanged = Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 50).putExtra(BatteryManager.EXTRA_SCALE, 200)
        assertEquals("25.0", providerWith(AlteredContext(context, stickyIntent = batteryChanged)).getBatteryLevel())
    }

    @Test
    fun orientationNames() {
        @Suppress("DEPRECATION")
        val square = Configuration.ORIENTATION_SQUARE
        val expected = mapOf(
            Configuration.ORIENTATION_LANDSCAPE to "Landscape",
            Configuration.ORIENTATION_PORTRAIT to "Portrait",
            square to "Square",
            Configuration.ORIENTATION_UNDEFINED to "Unknown",
            42 to null,
        )
        assertEquals(expected, expected.keys.associateWith { AndroidMetricProvider.orientationName(it) })
    }

    @Test
    @Config(qualifiers = "land")
    fun orientation_comesFromTheConfiguration() {
        assertEquals("Landscape", provider.getOrientation())
    }

    @Test
    fun rooted_whenASuBinaryExists() {
        val su = File.createTempFile("subinary", null).apply { deleteOnExit() }

        assertEquals("true", AndroidMetricProvider.suBinaryStatus(listOf("/no/such/su", su.path)))
        assertEquals("false", AndroidMetricProvider.suBinaryStatus(listOf("/no/such/su")))
        // the machine running the tests has none at the well known paths
        assertEquals("false", provider.isRooted())
    }

    @Test
    @Suppress("DEPRECATION")
    fun online_whenTheActiveNetworkIsConnected() {
        val connectivityManager = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivityManager.setActiveNetworkInfo(
            ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, NetworkInfo.State.CONNECTED),
        )
        assertEquals("true", provider.isOnline())

        connectivityManager.setActiveNetworkInfo(
            ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.DISCONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, NetworkInfo.State.DISCONNECTED),
        )
        assertEquals("false", provider.isOnline())

        connectivityManager.setActiveNetworkInfo(null)
        assertEquals("false", provider.isOnline())
    }

    @Test
    fun muted_inSilentAndVibrateMode() {
        val audioManager = context.getSystemService(AudioManager::class.java)

        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertEquals("true", provider.isMuted())

        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertEquals("true", provider.isMuted())

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertEquals("false", provider.isMuted())
    }

    @Test
    fun hinge_isTheHingeAngleSensorFeature() {
        assertEquals("false", provider.hasHinge())

        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE, true)
        assertEquals("true", provider.hasHinge())
    }

    /** The time zone and the running time are the same on every platform, so DeviceInfo computes them. */
    @Test
    fun timezoneAndRunningTime_areLeftToTheSdk() {
        assertNull(provider.getTimezoneOffset())
        assertNull(provider.getRunningTime())
    }

    /** On the oldest Android the SDK runs on, as on the newest. */
    @Test
    @Config(sdk = [24, 35])
    fun everyMetricIsReadableOnTheDevice() {
        val metrics = DeviceInfo(null, provider).getCrashMetrics(false, null)

        assertTrue(metrics.keys.containsAll(listOf("_os", "_os_version", "_device", "_resolution", "_cpu", "_ram_total", "_run")), "metrics: $metrics")
    }
}
