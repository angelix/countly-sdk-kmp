// Assembles the device metrics the SDK sends with session, remote config, crash and health check
// requests. Each metric comes from the app's metric provider when it has a value, otherwise from
// the platform's provider; time zone, running time and app version fall back to the SDK's own values.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile

/**
 * Provides the device metrics of requests, from [mpOverride] (the app's metric provider) first and
 * from [platformProvider] second.
 */
internal class DeviceInfo(private val mpOverride: MetricProvider?, private val platformProvider: MetricProvider) {
    @Volatile
    private var inBackground = true

    /** The device's metrics, each from the first provider that has a value for it. */
    val mp: MetricProvider = object : MetricProvider {
        override fun getOS(): String? = mpOverride?.getOS() ?: platformProvider.getOS()

        override fun getOSVersion(): String? = mpOverride?.getOSVersion() ?: platformProvider.getOSVersion()

        override fun getDevice(): String? = mpOverride?.getDevice() ?: platformProvider.getDevice()

        override fun getManufacturer(): String? = mpOverride?.getManufacturer() ?: platformProvider.getManufacturer()

        override fun getResolution(): String? = mpOverride?.getResolution() ?: platformProvider.getResolution()

        override fun getDensity(): String? = mpOverride?.getDensity() ?: platformProvider.getDensity()

        override fun getCarrier(): String? = mpOverride?.getCarrier() ?: platformProvider.getCarrier()

        override fun getTimezoneOffset(): String =
            mpOverride?.getTimezoneOffset() ?: platformProvider.getTimezoneOffset() ?: UtilsTime.timezoneOffsetMinutes().toString()

        override fun getLocale(): String? = mpOverride?.getLocale() ?: platformProvider.getLocale()

        override fun getAppVersion(): String = appVersion()

        override fun getStore(): String? = mpOverride?.getStore() ?: platformProvider.getStore()

        override fun getDeviceType(): String? = mpOverride?.getDeviceType() ?: platformProvider.getDeviceType()

        override fun getTotalRAM(): String? = mpOverride?.getTotalRAM() ?: platformProvider.getTotalRAM()

        override fun getRamCurrent(): String? = mpOverride?.getRamCurrent() ?: platformProvider.getRamCurrent()

        override fun getRamTotal(): String? = mpOverride?.getRamTotal() ?: platformProvider.getRamTotal()

        override fun getCpu(): String? = mpOverride?.getCpu() ?: platformProvider.getCpu()

        override fun getOpenGL(): String? = mpOverride?.getOpenGL() ?: platformProvider.getOpenGL()

        override fun getBatteryLevel(): String? = mpOverride?.getBatteryLevel() ?: platformProvider.getBatteryLevel()

        override fun getOrientation(): String? = mpOverride?.getOrientation() ?: platformProvider.getOrientation()

        override fun isRooted(): String? = mpOverride?.isRooted() ?: platformProvider.isRooted()

        override fun isOnline(): String? = mpOverride?.isOnline() ?: platformProvider.isOnline()

        override fun isMuted(): String? = mpOverride?.isMuted() ?: platformProvider.isMuted()

        override fun hasHinge(): String? = mpOverride?.hasHinge() ?: platformProvider.hasHinge()

        override fun getRunningTime(): String =
            mpOverride?.getRunningTime() ?: platformProvider.getRunningTime() ?: (UtilsTime.monotonicTimeSeconds() - startTime).toString()

        override fun getDiskSpaces(): DiskMetric? = mpOverride?.getDiskSpaces() ?: platformProvider.getDiskSpaces()
    }

    /** The app's version, from the app's metric provider, the platform's, or [DEFAULT_APP_VERSION] when neither has one. */
    fun appVersion(): String = mpOverride?.getAppVersion() ?: platformProvider.getAppVersion() ?: DEFAULT_APP_VERSION

    /**
     * Returns the common metrics that would be shared with session, remote config and crash metrics.
     * Of [metricOverride], the values of those common metrics replace the measured ones.
     */
    fun getCommonMetrics(metricOverride: Map<String, String?>?): MutableMap<String, Any> {
        val map = LinkedHashMap<String, Any>()
        putIfNotNullAndNotEmpty(map, "_device", mp.getDevice())
        putIfNotNullAndNotEmpty(map, "_os", mp.getOS())
        putIfNotNullAndNotEmpty(map, "_os_version", mp.getOSVersion())
        putIfNotNullAndNotEmpty(map, "_resolution", mp.getResolution())
        putIfNotNullAndNotEmpty(map, "_app_version", mp.getAppVersion())
        putIfNotNullAndNotEmpty(map, "_manufacturer", mp.getManufacturer())
        putIfNotNullAndNotEmpty(map, "_has_hinge", mp.hasHinge())

        if (metricOverride != null) {
            for (key in COMMON_METRIC_KEYS) {
                metricOverride[key]?.let { map[key] = it }
            }
        }

        return map
    }

    private fun putIfNotNullAndNotEmpty(metrics: MutableMap<String, in String>, key: String, value: String?) {
        if (!value.isNullOrEmpty()) {
            metrics[key] = value
        }
    }

    /**
     * Returns url encoded metrics that would be used for "begin_session" requests and remote config,
     * with every entry of [metricOverride] added or replacing the measured value.
     */
    fun getMetrics(metricOverride: Map<String, String?>?, L: ModuleLog): String {
        //we set the override to null because all of the entries will be overwritten anyway
        val metrics = getCommonMetrics(null)

        putIfNotNullAndNotEmpty(metrics, "_carrier", mp.getCarrier())
        putIfNotNullAndNotEmpty(metrics, "_density", mp.getDensity())
        putIfNotNullAndNotEmpty(metrics, "_locale", mp.getLocale())
        putIfNotNullAndNotEmpty(metrics, "_store", mp.getStore())
        putIfNotNullAndNotEmpty(metrics, "_device_type", mp.getDeviceType())

        if (metricOverride != null) {
            for ((k, overrideValue) in metricOverride) {
                if (k.isEmpty()) {
                    L.w("[DeviceInfo] getMetrics, Provided metric override key can't be null or empty")
                    L.trackLogCode("w700")
                    continue
                }

                if (overrideValue == null) {
                    L.w("[DeviceInfo] getMetrics, Provided metric override value can't be null, key:[$k]")
                    L.trackLogCode("w700")
                    continue
                }

                metrics[k] = overrideValue
            }
        }

        return UtilsNetworking.urlEncodeString(JSONObject(metrics).toString())
    }

    /** Returns the url encoded metrics of health check requests: the app version, with its override. */
    fun getMetricsHealthCheck(metricOverride: Map<String, String?>?): String =
        UtilsNetworking.urlEncodeString(JSONObject().put("_app_version", getAppVersionWithOverride(metricOverride)).toString())

    /**
     * Returns a JSON object containing the device crash report: the metrics of [crashData], and the fields its crash
     * filter changed, its stack trace, whether it was fatal, its breadcrumbs unless [isNativeCrash], and its
     * segmentation.
     */
    fun getCrashDataJSON(crashData: CrashData, isNativeCrash: Boolean): JSONObject {
        val crashDataMap = crashData.getCrashMetrics()

        //setting this first so the followup are not picked up as "dev changes" in the change field
        crashDataMap["_ob"] = crashData.getChangedFieldsAsInt()

        putIfNotNullAndNotEmpty(crashDataMap, "_error", crashData.getStackTrace())
        putIfNotNullAndNotEmpty(crashDataMap, "_nonfatal", (!crashData.getFatal()).toString())

        if (!isNativeCrash) {
            val breadcrumbs = crashData.getBreadcrumbsAsString()
            if (breadcrumbs.isNotEmpty()) {
                crashDataMap["_logs"] = breadcrumbs
            }
        }

        if (crashData.getCrashSegmentation().isNotEmpty()) {
            crashDataMap["_custom"] = crashData.getCrashSegmentation()
        }

        return JSONObject(crashDataMap)
    }

    /**
     * Returns the metrics of a crash report: the common metrics with their overrides from
     * [metricOverride], the device's hardware and, unless [isNativeCrash], its state at the time of
     * the crash.
     */
    fun getCrashMetrics(isNativeCrash: Boolean, metricOverride: Map<String, String?>?): MutableMap<String, Any> {
        val metrics = getCommonMetrics(metricOverride)
        val diskMetric = mp.getDiskSpaces()

        putIfNotNullAndNotEmpty(metrics, "_cpu", mp.getCpu())
        putIfNotNullAndNotEmpty(metrics, "_opengl", mp.getOpenGL())
        putIfNotNullAndNotEmpty(metrics, "_root", mp.isRooted())
        putIfNotNullAndNotEmpty(metrics, "_ram_total", mp.getRamTotal())
        putIfNotNullAndNotEmpty(metrics, "_disk_total", diskMetric?.totalMb)

        if (!isNativeCrash) {
            //if is not a native crash
            putIfNotNullAndNotEmpty(metrics, "_ram_current", mp.getRamCurrent())
            putIfNotNullAndNotEmpty(metrics, "_disk_current", diskMetric?.usedMb)
            putIfNotNullAndNotEmpty(metrics, "_bat", mp.getBatteryLevel())
            putIfNotNullAndNotEmpty(metrics, "_run", mp.getRunningTime())
            putIfNotNullAndNotEmpty(metrics, "_orientation", mp.getOrientation())
            putIfNotNullAndNotEmpty(metrics, "_online", mp.isOnline())
            putIfNotNullAndNotEmpty(metrics, "_muted", mp.isMuted())
            putIfNotNullAndNotEmpty(metrics, "_background", isInBackground())
        } else {
            //if is a native crash
            metrics["_native_cpp"] = true
        }

        return metrics
    }

    /** Returns the app version, replaced by the `_app_version` value of [metricOverride] when it has one. */
    fun getAppVersionWithOverride(metricOverride: Map<String, String?>?): String = metricOverride?.get("_app_version") ?: appVersion()

    /** Notify when app is in foreground */
    fun inForeground() {
        inBackground = false
    }

    /** Notify when app is in background */
    fun inBackground() {
        inBackground = true
    }

    /** Returns app background state */
    fun isInBackground(): String = inBackground.toString()

    companion object {
        /** The app version sent when no provider knows the app's version. */
        const val DEFAULT_APP_VERSION = "1.0"

        /** When the SDK started, in seconds of the monotonic clock; the running time counts from here. */
        val startTime: Long = UtilsTime.monotonicTimeSeconds()

        /** The metrics that session, remote config and crash requests share. */
        private val COMMON_METRIC_KEYS = listOf("_device", "_os", "_os_version", "_resolution", "_app_version", "_manufacturer", "_has_hinge")
    }
}
