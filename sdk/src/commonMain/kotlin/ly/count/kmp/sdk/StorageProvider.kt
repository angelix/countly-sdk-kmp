// What the SDK keeps between runs, as its modules see it: the request queue, the event queue, the
// device ID and the stored values of the other features.
package ly.count.kmp.sdk

/** Persistent storage of the SDK's queues and stored values. */
internal interface StorageProvider {
    /** The queued requests, oldest first. */
    fun getRequests(): Array<String>

    /** The queued events as JSON text, in the order they are stored. */
    fun getEvents(): Array<String>

    /** The queued events that can be read, oldest timestamp first. */
    fun getEventList(): List<Event>

    /** The request queue as it is stored: the requests joined with the store's delimiter. */
    fun getRequestQueueRaw(): String

    /**
     * Adds a request to the end of the queue. When the queue is full, requests older than the age
     * limit are removed first, then the oldest ones. With [writeInSync] the queue reaches storage
     * before this returns.
     */
    fun addRequest(requestStr: String, writeInSync: Boolean)

    /** Removes the first request equal to [requestStr], if there is one. */
    fun removeRequest(requestStr: String)

    /** Replaces the whole request queue with [newConns]. */
    fun replaceRequests(newConns: Array<String>)

    /** Replaces the whole request queue with [newConns]. */
    fun replaceRequestList(newConns: List<String>)

    /**
     * Replaces the request queue with what [update] makes of the stored requests, with no other change to the queue
     * in between, so a request removed once sent is not written back. A null from [update] leaves the queue as it is.
     * [update] either rewrites each request in its place or leaves some out unchanged, so the request being sent is
     * followed through it.
     */
    fun updateRequests(update: (List<String>) -> List<String>?)

    /**
     * Marks [requestStr], the request at the head of the queue as it was read, as the one being sent, so a rewrite of
     * the queue while it is on its way is followed. False when the queue no longer holds it.
     */
    fun markRequestBeingSent(requestStr: String): Boolean

    /**
     * Removes [requestStr], a request that was sent, as the queue holds it now: when it is the request marked as being
     * sent, what a rewrite of the queue made of it.
     */
    fun removeSentRequest(requestStr: String)

    /** Removes the queued events equal to any of [eventsToRemove]. */
    fun removeEvents(eventsToRemove: List<Event>)

    /** The number of queued events. */
    fun getEventQueueSize(): Int

    /** The most requests the queue holds. */
    val maxRequestQueueSize: Int

    /** Empties the event queue and returns its events as a URL-encoded JSON array. */
    fun getEventsForRequestAndEmptyEventQueue(): String

    fun getDeviceID(): String?

    fun getDeviceIDType(): String?

    /** Stores the device ID; null removes it. */
    fun setDeviceID(id: String?)

    /** Stores the device ID type; null removes it. */
    fun setDeviceIDType(type: String?)

    fun setStarRatingPreferences(preferences: String)

    /** The star rating preferences, or "" when none are stored. */
    fun getStarRatingPreferences(): String

    fun setCachedAdvertisingId(advertisingId: String)

    /** The cached advertising ID, or "" when none is stored. */
    fun getCachedAdvertisingId(): String

    fun setRemoteConfigValues(values: String)

    /** The stored remote config values, or "" when none are stored. */
    fun getRemoteConfigValues(): String

    /**
     * In explicit storage mode, writes the cached queues and health check state to storage if they
     * changed, then tells [callback] whether anything was written. Does nothing otherwise.
     */
    fun esWriteCacheToStorage(callback: ExplicitStorageCallback?)

    fun setServerConfig(config: String)

    /** The stored server config, or null when none is stored. */
    fun getServerConfig(): String?

    /** The version of the stored data's layout, or -1 when none is stored. */
    fun getDataSchemaVersion(): Int

    fun setDataSchemaVersion(version: Int)

    /** True when any of the SDK's stored values is set, which shows the SDK ran before. */
    fun anythingSetInStorage(): Boolean

    /**
     * Stores when each content trigger last started a round, so that its gap holds after a restart.
     * [gaps] is a JSON object of gap key to milliseconds.
     */
    fun setContentTriggerGaps(gaps: String)

    /** The times content triggers last started a round, a JSON object of gap key to milliseconds, "" when none. */
    fun getContentTriggerGaps(): String

    /** The stored health check counters, or "" when none are stored. */
    fun getHealthCheckCounterState(): String

    fun setHealthCheckCounterState(counterState: String)

    /**
     * Adds one automatically detected crash to the count the next start reports in the health check,
     * without the health check counters, because it runs while the crash is reported. Call it before
     * the crash report is queued: the synchronous save of the report writes the count to storage too.
     */
    fun incrementAutomaticCrashCount()

    /** Returns the automatically detected crashes counted since the last call, and sets the stored count back to 0. */
    fun takeAutomaticCrashCount(): Int
}
