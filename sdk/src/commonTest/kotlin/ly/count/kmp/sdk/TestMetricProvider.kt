// A metric provider with a fixed, distinct value for every metric, for tests that check which
// provider a metric came from and how metrics are assembled into requests.
package ly.count.kmp.sdk

class TestMetricProvider : MetricProvider {
    override fun getOS(): String = "A"

    override fun getOSVersion(): String = "B"

    override fun getDevice(): String = "C"

    override fun getManufacturer(): String = "D"

    override fun getResolution(): String = "E"

    override fun getDensity(): String = "F"

    override fun getCarrier(): String = "G"

    override fun getTimezoneOffset(): String = "66"

    override fun getLocale(): String = "H"

    override fun getAppVersion(): String = DeviceInfo.DEFAULT_APP_VERSION

    override fun getStore(): String = "J"

    override fun getDeviceType(): String = "K"

    override fun getTotalRAM(): String = "42"

    override fun getRamCurrent(): String = "12"

    override fun getRamTotal(): String = "48"

    override fun getCpu(): String = "N"

    override fun getOpenGL(): String = "O"

    override fun getBatteryLevel(): String = "6"

    override fun getOrientation(): String = "S"

    override fun isRooted(): String = "T"

    override fun isOnline(): String = "U"

    override fun isMuted(): String = "V"

    override fun hasHinge(): String = "Z"

    override fun getRunningTime(): String = "88"

    override fun getDiskSpaces(): DiskMetric = DiskMetric("45", "23")
}
