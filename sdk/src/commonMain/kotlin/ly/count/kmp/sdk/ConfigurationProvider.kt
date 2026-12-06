// The SDK behavior settings as the SDK's internals read them: which features may run, the backoff
// mechanism, the request timeout, the listing filters, request compression and the log gathering directive.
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

    // PER USER LOG GATHERING

    // The defaults below are the "no directive seen yet" state, so a provider that does not deal with log
    // gathering (test fakes included) does not have to spell them out.

    /** @return whether a log gathering directive has been seen at all and, if it has, what it decided */
    fun getLogGatheringState(): ModuleConfiguration.LogGatheringState = ModuleConfiguration.LogGatheringState.UNDECIDED

    /** @return the gather id that every uploaded batch has to carry, null while log gathering is not on */
    fun getLogGatheringId(): String? = null

    /** @return the level characters to gather, a subset of "ewidv" (e=Error w=Warning i=Info d=Debug v=Verbose), never empty */
    fun getLogGatheringLevels(): String = ModuleConfiguration.logGatheringAllLevels

    /** @return how many lines to buffer before uploading a batch, always within [10, 500] */
    fun getLogGatheringBatchSize(): Int = ModuleConfiguration.logGatheringDefaultBatchSize

    /**
     * A listing filter: the names in [filterList] are the only ones allowed when [isWhitelist], otherwise the ones
     * blocked. It never changes: new settings bring a filter of their own, so a list and a type read together always
     * belong together.
     */
    class FilterList<T>(val filterList: T, val isWhitelist: Boolean)
}
