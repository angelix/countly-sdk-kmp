// The SDK behavior settings as the SDK's internals read them: which features may run, the backoff
// mechanism, the request timeout, the listing filters and request compression.
package ly.count.kmp.sdk

/** Gives the SDK behavior settings in use, from the developer's config and the server. */
internal interface ConfigurationProvider {
    fun getNetworkingEnabled(): Boolean

    fun getTrackingEnabled(): Boolean

    fun getSessionTrackingEnabled(): Boolean

    fun getViewTrackingEnabled(): Boolean

    fun getCustomEventTrackingEnabled(): Boolean

    fun getCrashReportingEnabled(): Boolean

    fun getAutomaticSessionTrackingEnabled(): Boolean

    fun getAutomaticViewTrackingEnabled(): Boolean

    fun getAutomaticCrashReportingEnabled(): Boolean

    fun getLocationTrackingEnabled(): Boolean

    // BACKOFF MECHANISM
    fun getBOMEnabled(): Boolean

    fun getBOMAcceptedTimeoutSeconds(): Int

    fun getBOMRQPercentage(): Double

    fun getBOMRequestAge(): Int

    fun getBOMDuration(): Int

    fun getRequestTimeoutDurationMillis(): Int

    fun getUserPropertyCacheLimit(): Int

    // LISTING FILTERS
    fun getEventFilterList(): FilterList<Set<String>>

    fun getUserPropertyFilterList(): FilterList<Set<String>>

    fun getSegmentationFilterList(): FilterList<Set<String>>

    fun getEventSegmentationFilterList(): FilterList<Map<String, Set<String>>>

    // REQUEST COMPRESSION

    /**
     * @return whether a request body may be sent gzip-compressed now: the developer enabled it, the current server
     * said in its SDK behavior settings answer that it reads compressed bodies, and no compressed request was refused
     * since that answer
     */
    fun getRequestCompressionEnabled(): Boolean = false

    /**
     * Stops request compression until the next SDK behavior settings answer says that the server reads compressed
     * bodies, or the SDK starts again; called after the server or something in front of it answered a compressed
     * request without accepting it
     */
    fun blockRequestCompression() {}

    /** A listing filter: the names in [filterList] are the only ones allowed when [isWhitelist], otherwise the ones blocked. */
    class FilterList<T>(var filterList: T, var isWhitelist: Boolean)
}
