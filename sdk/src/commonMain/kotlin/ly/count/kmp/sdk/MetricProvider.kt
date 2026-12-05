// The device metrics the SDK sends with its requests, one method per metric. The SDK measures them
// on each platform; an app can supply its own provider to replace any of those values.
package ly.count.kmp.sdk

/**
 * Supplies device metrics. Every method returns null by default, which leaves that metric to the
 * SDK: set a provider with the metric provider setting of the configuration and override only the
 * metrics to replace. Values are sent as given; a metric whose value is empty is left out.
 */
public interface MetricProvider {
    /** The name of the operating system, sent as `_os`. */
    public fun getOS(): String? = null

    /** The version of the operating system, sent as `_os_version`. */
    public fun getOSVersion(): String? = null

    /** The device model, sent as `_device`. */
    public fun getDevice(): String? = null

    /** The device manufacturer, sent as `_manufacturer`. */
    public fun getManufacturer(): String? = null

    /** The screen resolution in pixels as `"WxH"`, sent as `_resolution`. */
    public fun getResolution(): String? = null

    /** The screen density class, such as `"XHDPI"`, sent as `_density`. */
    public fun getDensity(): String? = null

    /** The name of the mobile network operator, sent as `_carrier`. */
    public fun getCarrier(): String? = null

    /** The offset of the device's time zone from UTC in minutes, sent as `tz`. */
    public fun getTimezoneOffset(): String? = null

    /** The language and country of the device as `"language_COUNTRY"`, sent as `_locale` and `locale`. */
    public fun getLocale(): String? = null

    /** The version of the app, sent as `_app_version`. */
    public fun getAppVersion(): String? = null

    /** The store the app was installed from, sent as `_store`. */
    public fun getStore(): String? = null

    /** The kind of device, such as `"mobile"`, `"tablet"` or `"smarttv"`, sent as `_device_type`. */
    public fun getDeviceType(): String? = null

    /** The total RAM of the device in megabytes. */
    public fun getTotalRAM(): String? = null

    /** The RAM in use in megabytes, sent with crash reports as `_ram_current`. */
    public fun getRamCurrent(): String? = null

    /** The total RAM of the device in megabytes, sent with crash reports as `_ram_total`. */
    public fun getRamTotal(): String? = null

    /** The processor architecture, sent with crash reports as `_cpu`. */
    public fun getCpu(): String? = null

    /** The OpenGL ES major version, sent with crash reports as `_opengl`. */
    public fun getOpenGL(): String? = null

    /** The battery level in percent, sent with crash reports as `_bat`. */
    public fun getBatteryLevel(): String? = null

    /** The screen orientation, such as `"Portrait"` or `"Landscape"`, sent with crash reports as `_orientation`. */
    public fun getOrientation(): String? = null

    /** `"true"` when the device is rooted or jailbroken, sent with crash reports as `_root`. */
    public fun isRooted(): String? = null

    /** `"true"` when the device has a network connection, sent with crash reports as `_online`. */
    public fun isOnline(): String? = null

    /** `"true"` when the device's sound is muted, sent with crash reports as `_muted`. */
    public fun isMuted(): String? = null

    /** `"true"` when the device has a hinge, as foldables do, sent as `_has_hinge`. */
    public fun hasHinge(): String? = null

    /** How long the SDK has been running in seconds, sent with crash reports as `_run`. */
    public fun getRunningTime(): String? = null

    /** The total and used disk space, sent with crash reports as `_disk_total` and `_disk_current`. */
    public fun getDiskSpaces(): DiskMetric? = null
}
