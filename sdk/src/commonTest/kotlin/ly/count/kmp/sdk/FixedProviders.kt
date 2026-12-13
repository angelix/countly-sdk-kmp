// Fixed-value implementations of the SDK's provider interfaces, for tests that need a provider whose
// answers they set.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.ConfigurationProvider.FilterList
import kotlin.jvm.JvmField

/** Consent given for every feature while [allGiven], otherwise only for the features in [given]. */
internal class FixedConsentProvider(var allGiven: Boolean = true) : ConsentProvider {
    val given: MutableSet<String> = mutableSetOf()

    override fun getConsent(featureName: String): Boolean = allGiven || featureName in given

    override fun getConsentSilently(featureName: String): Boolean = getConsent(featureName)

    override fun anyConsentGiven(): Boolean = allGiven || given.isNotEmpty()
}

/** The app key and server URL, each of which can be changed, and the onion URL of the server, if any. */
internal class FixedBaseInfoProvider(@JvmField var appKey: String, @JvmField var serverURL: String, private val serverURLOnion: String? = null) : BaseInfoProvider {
    override fun getAppKey(): String = appKey

    override fun getServerURL(): String = serverURL

    override fun getServerURLOnion(): String? = serverURLOnion
}

/**
 * The state of an SDK instance as its request queue sees it, each part of which can be changed:
 * initialized, with this SDK's name and version, until a test says otherwise.
 */
internal class FixedInstanceStateProvider(
    @JvmField var sdkName: String = SDK_NAME,
    @JvmField var sdkVersion: String = SDK_VERSION,
    var initialized: Boolean = true,
) : InstanceStateProvider {
    /** Whether the queue reported a queued begin_session request. */
    var beginSessionSent: Boolean = false

    override fun getSdkName(): String = sdkName

    override fun getSdkVersion(): String = sdkVersion

    override fun isInitialized(): Boolean = initialized

    override fun setBeginSessionSent() {
        beginSessionSent = true
    }
}

/** The device ID [id], in temporary ID mode when [id] is the temporary ID. */
internal class FixedDeviceIdProvider(var id: String) : DeviceIdProvider {
    override fun getDeviceId(): String = id

    override fun getDeviceIdInstance(): DeviceId =
        DeviceId(id, CountlyStore(InMemoryKeyValueStorage(), ModuleLog()), ModuleLog(), OpenUDIDProvider { id })

    override fun isTemporaryIdEnabled(): Boolean = id == DeviceId.temporaryCountlyDeviceId
}

/** SDK behavior settings with the SDK's default for every setting; each can be changed. */
internal class DefaultsConfigurationProvider : ConfigurationProvider {
    @JvmField
    var networkingEnabled = true
    @JvmField
    var trackingEnabled = true
    @JvmField
    var sessionTrackingEnabled = true
    @JvmField
    var viewTrackingEnabled = true
    @JvmField
    var customEventTrackingEnabled = true
    @JvmField
    var crashReportingEnabled = true
    @JvmField
    var automaticSessionTrackingEnabled = true
    @JvmField
    var automaticViewTrackingEnabled = false
    @JvmField
    var automaticCrashReportingEnabled = false
    @JvmField
    var locationTrackingEnabled = true
    @JvmField
    var bomEnabled = true
    @JvmField
    var bomAcceptedTimeoutSeconds = 10
    @JvmField
    var bomRQPercentage = 0.5
    @JvmField
    var bomRequestAge = 24
    @JvmField
    var bomDuration = 60
    @JvmField
    var requestTimeoutDurationMillis = 30_000
    @JvmField
    var userPropertyCacheLimit = 100
    @JvmField
    var eventFilterList = FilterList<Set<String>>(emptySet(), isWhitelist = false)
    @JvmField
    var userPropertyFilterList = FilterList<Set<String>>(emptySet(), isWhitelist = false)
    @JvmField
    var segmentationFilterList = FilterList<Set<String>>(emptySet(), isWhitelist = false)
    @JvmField
    var eventSegmentationFilterList = FilterList<Map<String, Set<String>>>(emptyMap(), isWhitelist = false)
    @JvmField
    var requestCompressionEnabled = false

    override fun getNetworkingEnabled(): Boolean = networkingEnabled
    override fun getTrackingEnabled(): Boolean = trackingEnabled
    override fun getSessionTrackingEnabled(): Boolean = sessionTrackingEnabled
    override fun getViewTrackingEnabled(): Boolean = viewTrackingEnabled
    override fun getCustomEventTrackingEnabled(): Boolean = customEventTrackingEnabled
    override fun getCrashReportingEnabled(): Boolean = crashReportingEnabled
    override fun getAutomaticSessionTrackingEnabled(): Boolean = automaticSessionTrackingEnabled
    override fun getAutomaticViewTrackingEnabled(): Boolean = automaticViewTrackingEnabled
    override fun getAutomaticCrashReportingEnabled(): Boolean = automaticCrashReportingEnabled
    override fun getLocationTrackingEnabled(): Boolean = locationTrackingEnabled
    override fun getBOMEnabled(): Boolean = bomEnabled
    override fun getBOMAcceptedTimeoutSeconds(): Int = bomAcceptedTimeoutSeconds
    override fun getBOMRQPercentage(): Double = bomRQPercentage
    override fun getBOMRequestAge(): Int = bomRequestAge
    override fun getBOMDuration(): Int = bomDuration
    override fun getRequestTimeoutDurationMillis(): Int = requestTimeoutDurationMillis
    override fun getUserPropertyCacheLimit(): Int = userPropertyCacheLimit
    override fun getEventFilterList(): FilterList<Set<String>> = eventFilterList
    override fun getUserPropertyFilterList(): FilterList<Set<String>> = userPropertyFilterList
    override fun getSegmentationFilterList(): FilterList<Set<String>> = segmentationFilterList
    override fun getEventSegmentationFilterList(): FilterList<Map<String, Set<String>>> = eventSegmentationFilterList
    override fun getRequestCompressionEnabled(): Boolean = requestCompressionEnabled

    override fun blockRequestCompression() {
        requestCompressionEnabled = false
    }
}

/** Request settings with fixed values, each of which can be changed. */
internal class FixedRequestInfoProvider(
    var httpPostForced: Boolean = false,
    var deviceAppCrawler: Boolean = false,
    var ignoreCrawlers: Boolean = false,
    @JvmField var requestDropAgeHours: Int = 0,
    @JvmField var requestSalt: String? = null,
) : RequestInfoProvider {
    override fun isHttpPostForced(): Boolean = httpPostForced

    override fun isDeviceAppCrawler(): Boolean = deviceAppCrawler

    override fun ifShouldIgnoreCrawlers(): Boolean = ignoreCrawlers

    override fun getRequestDropAgeHours(): Int = requestDropAgeHours

    override fun getRequestSalt(): String? = requestSalt
}
