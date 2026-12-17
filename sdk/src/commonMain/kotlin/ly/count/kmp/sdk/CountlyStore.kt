// The SDK's persistent store: the request queue, the event queue and the values the SDK keeps between
// runs (device ID, server config, remote config, ratings, health check state, schema version), all in
// one key-value storage. In explicit storage mode the queues and the health check state are held in
// memory until esWriteCacheToStorage writes them.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.math.min

/**
 * What the stores over one storage share: the lock of their queues, and in explicit storage mode the cache of what the
 * storage holds, so that the request a stopped instance's processor sends after the stop is gone for the store of the
 * next init over the same storage too.
 */
internal class SharedStoreState {
    val lock = SynchronizedObject()

    /**
     * Whether the stores keep the queues and the health check state in [esCache] until told to write them: the
     * explicit storage mode of the store built last over the storage. Guarded by [lock].
     */
    var explicitStorageMode = false

    /** In explicit storage mode, what the stores read from or wrote for the storage, by key. Guarded by [lock]. */
    val esCache = HashMap<String, String>()

    /** In explicit storage mode, whether [esCache] holds queue changes not yet written to storage. Guarded by [lock]. */
    var esDirtyFlag = false

    /** How many of the stores over the storage an instance still uses ([CountlyStore.endUse]). Guarded by [lock]. */
    var storesInUse = 0

    /** The request a processor over the storage is sending, while it is on its way. Guarded by [lock]. */
    var requestOnItsWay: RequestOnItsWay? = null
}

/** A request being sent: as the processor read it, and as the queue holds it now, null when the queue left it out. */
internal class RequestOnItsWay(val read: String) {
    var queued: String? = read
}

/** The version of the stored data's layout that this SDK writes. */
internal const val DATA_SCHEMA_VERSIONS = 4

/**
 * Keeps the SDK's queues and stored values in [storage]. Writes reach storage in the background,
 * except a request added with writeInSync and the explicit storage cache, which are flushed at once.
 *
 * [lock] guards the queues and the explicit storage cache. Reentrant: the locked methods call each other. Stores over
 * the same storage share one lock, one explicit storage mode and one explicit storage cache ([shared]), so a stopped
 * instance's queue that is still sending and the next instance over the same storage do not overwrite each other's
 * queue changes. The mode is that of the store built last: [explicitStorageMode] of this one, until another is built.
 *
 * [pushStorage] is what the platform's push code shares with the default instance ([createPushStorage]); the store of
 * any other instance has none, and neither reads nor writes push values.
 */
internal class CountlyStore(
    private val storage: KeyValueStorage,
    private val L: ModuleLog,
    explicitStorageMode: Boolean = false,
    private val shared: SharedStoreState = SharedStoreState(),
    private val pushStorage: KeyValueStorage? = null,
) : StorageProvider, EventQueueProvider {
    private val lock: SynchronizedObject = shared.lock

    /** Whether the queues and the health check state are kept in [esCache] until told to write them. */
    private val explicitStorageModeEnabled: Boolean get() = synchronized(lock) { shared.explicitStorageMode }

    /**
     * In explicit storage mode, the request queue, event queue and health check state by storage key. A key that is
     * missing has not been read from storage yet, or storage could not read its value yet ([keptInCache]).
     */
    private val esCache: HashMap<String, String> = shared.esCache

    @Volatile
    override var maxRequestQueueSize: Int = 1000

    @Volatile
    internal var dropAgeHours: Int = 0
        private set

    /** The time of the instance the store belongs to, on which the age of a request is told; the clock's until the instance sets its own. */
    @Volatile
    internal var reportedTime: ReportedTime = ReportedTime()

    /**
     * When true, a full request queue drops all overflowing requests at once (plus one slot), instead
     * of at most [REQUEST_REMOVAL_LOOP_LIMIT] per added request.
     */
    @Volatile
    private var disableGradualRequestCleaner: Boolean = false

    /** Collects how long the store's operations take, when set. */
    @Volatile
    internal var pcc: PerformanceCounterCollector? = null

    /** The SDK behavior settings, which can turn tracking off; until set, tracking is on. */
    @Volatile
    private var configurationProvider: ConfigurationProvider? = null

    /** Whether [erase] emptied the storage, after which this store writes nothing. */
    private var erased = false

    /** Whether the store's instance stopped or halted ([endUse]). Guarded by [lock]. */
    private var useEnded = false

    init {
        synchronized(lock) {
            shared.storesInUse++
            if (shared.explicitStorageMode != explicitStorageMode) {
                //storage gets what a store leaving the mode still held in the cache, and one entering it reads storage
                if (shared.explicitStorageMode) {
                    esWriteCacheToStorage(null)
                }
                esCache.clear()
                shared.esDirtyFlag = false
                shared.explicitStorageMode = explicitStorageMode
            }
        }
    }

    fun setLimits(maxRequestQueueSize: Int) {
        this.maxRequestQueueSize = maxRequestQueueSize
    }

    /** Sets the age, in hours, past which queued requests are dropped when the queue is full. 0 or less keeps them all. */
    fun setRequestAgeLimit(dropAgeHours: Int) {
        this.dropAgeHours = dropAgeHours
    }

    fun setDisableGradualRequestCleaner(disable: Boolean) {
        disableGradualRequestCleaner = disable
    }

    fun setConfigurationProvider(configurationProvider: ConfigurationProvider?) {
        this.configurationProvider = configurationProvider
    }

    /** False when the SDK behavior settings turned tracking off. */
    private fun trackingEnabled(): Boolean = configurationProvider?.getTrackingEnabled() ?: true

    /**
     * Whether [key] is read from and written to the explicit storage cache: in explicit storage mode, unless storage
     * could not read its value yet. Storage joins such a value with what is put meanwhile once it can read it, and a
     * cache filled before that would be written over the joined value; so until a read finds it joined, the value is
     * read from and put into storage, which keeps it in memory while it can not read the stored one.
     */
    private fun keptInCache(key: String): Boolean = synchronized(lock) {
        explicitStorageModeEnabled && (key in esCache || !storage.holdsUnreadValue(key))
    }

    /** Reads [key], in explicit storage mode from the cache, which the first read fills from storage ([keptInCache]). */
    private fun storageRead(key: String): String = synchronized(lock) {
        if (keptInCache(key)) {
            esCache.getOrPut(key) {
                L.v("[CountlyStore] Reading initial [$key] from storage")
                storage.getString(key) ?: ""
            }
        } else {
            storage.getString(key) ?: ""
        }
    }

    /** Runs [block] and, when [pcc] is set, adds its duration to the counter [counterName]. */
    private inline fun <T> timed(counterName: String, block: () -> T): T {
        val collector = pcc ?: return block()
        val tsStart = UtilsTime.getNanoTime()
        val result = block()
        collector.TrackCounterTimeNs(counterName, UtilsTime.getNanoTime() - tsStart)
        return result
    }

    private fun storageReadRequestQueue(): String = timed("CountlyStore_storageReadRequestQueue") { storageRead(REQUEST_PREFERENCE) }

    private fun storageWriteRequestQueue(requestQueue: String, writeInSync: Boolean) = timed("CountlyStore_storageWriteRequestQueue") {
        synchronized(lock) {
            if (keptInCache(REQUEST_PREFERENCE)) {
                writeCache(REQUEST_PREFERENCE, requestQueue)
                //a synchronous write is a fatal crash report, and nothing persists the cache once the process ends
                if (writeInSync) {
                    esWriteCacheToStorage(null)
                }
            } else {
                writeStorage { putString(REQUEST_PREFERENCE, requestQueue) }
                if (writeInSync) {
                    storage.flush()
                }
            }
        }
    }

    private fun storageReadEventQueue(): String = timed("CountlyStore_storageReadEventQueue") { storageRead(EVENTS_PREFERENCE) }

    private fun storageWriteEventQueue(eventQueue: String) = timed("CountlyStore_storageWriteEventQueue") {
        synchronized(lock) {
            if (keptInCache(EVENTS_PREFERENCE)) {
                L.v("[CountlyStore] Writing EQ to cache")
                writeCache(EVENTS_PREFERENCE, eventQueue)
            } else {
                L.v("[CountlyStore] Writing EQ to preferences")
                writeStorage { putString(EVENTS_PREFERENCE, eventQueue) }
            }
        }
    }

    override fun esWriteCacheToStorage(callback: ExplicitStorageCallback?) {
        synchronized(lock) {
            L.v("[CountlyStore] Trying to write ES cache to storage[$explicitStorageModeEnabled], is dirty flag:[${shared.esDirtyFlag}]")
            if (!explicitStorageModeEnabled) {
                return
            }
            var writePerformed = false //flag for indicating if anything will be written
            if (shared.esDirtyFlag && !erased) {
                for ((key, cachedValue) in esCache) {
                    //write only the values that differ from what is in persistent storage
                    if (cachedValue != (storage.getString(key) ?: "")) {
                        writeStorage { putString(key, cachedValue) }
                        writePerformed = true
                    }
                }
                if (writePerformed) {
                    storage.flush()
                }
                shared.esDirtyFlag = false
            }
            //signal the caller about the write that was potentially done
            callback?.WriteToStorageFinished(writePerformed)
        }
    }

    /**
     * Tells the store that its instance stopped or halted. A processor the instance started may still take the request
     * it is sending out of the queue through this store.
     */
    fun endUse() {
        synchronized(lock) {
            if (!useEnded) {
                useEnded = true
                shared.storesInUse--
            }
        }
    }

    /**
     * Writes the explicit storage cache when no instance uses a store over the storage any more: a stopped instance's
     * processor took the request it sent after the stop out of the queue, and no instance is left to be told to write
     * that. While an instance uses the storage, its app says when the caches are written.
     */
    fun esWriteCacheToStorageWhenUnused() {
        synchronized(lock) {
            if (shared.storesInUse == 0) {
                esWriteCacheToStorage(null)
            }
        }
    }

    /**
     * Writes the explicit storage cache, then returns once storage holds every change made so far. False when a
     * write failed.
     */
    fun flush(): Boolean {
        esWriteCacheToStorage(null)
        return storage.flush()
    }

    override fun setServerConfig(config: String) {
        writeStorage { putString(PREFERENCE_SERVER_CONFIG, config) }
    }

    override fun getServerConfig(): String? = storage.getString(PREFERENCE_SERVER_CONFIG)

    override fun setContentTriggerGaps(gaps: String) {
        writeStorage { putString(PREFERENCE_CONTENT_TRIGGER_GAPS, gaps) }
    }

    override fun getContentTriggerGaps(): String = storage.getString(PREFERENCE_CONTENT_TRIGGER_GAPS) ?: ""

    override fun getRequests(): Array<String> = timed("CountlyStore_getRequests") {
        storageReadRequestQueue().splitDroppingTrailingEmpty(DELIMITER).toTypedArray()
    }

    override fun getEvents(): Array<String> = timed("CountlyStore_getEvents") {
        storageReadEventQueue().splitDroppingTrailingEmpty(DELIMITER).toTypedArray()
    }

    override fun getEventList(): List<Event> = timed("CountlyStore_getEventList") {
        synchronized(lock) {
            val events = ArrayList<Event>()
            for (eventJson in getEvents()) {
                try {
                    Event.fromJSON(JSONObject(eventJson), L)?.let { events.add(it) }
                } catch (ignored: JSONException) {
                    // the stored text was written from JSON objects, so only damaged storage gets here
                }
            }
            // order the events from least to most recent
            events.sortBy { it.timestamp }
            events
        }
    }

    override fun getEventQueueSize(): Int = timed("CountlyStore_getEventQueueSize") { getEvents().size }

    override fun getEventsForRequestAndEmptyEventQueue(): String = timed("CountlyStore_getEventsForRequestAndEmptyEventQueue") {
        synchronized(lock) {
            val events = getEventList()
            val eventArray = JSONArray()
            for (e in events) {
                eventArray.put(e.toJSON(L))
            }
            val result = eventArray.toString()
            removeEvents(events)
            UtilsNetworking.urlEncodeString(result)
        }
    }

    override fun getRequestQueueRaw(): String = storageReadRequestQueue()

    override fun addRequest(requestStr: String, writeInSync: Boolean) {
        if (!trackingEnabled()) {
            L.w("[CountlyStore] addRequest, Tracking config is disabled, request will not be added to the request queue.")
            L.trackLogCode("w505")
            return
        }

        if (requestStr.isEmpty()) {
            L.w("[CountlyStore] addRequest, providing null or empty request string")
            return
        }
        timed("CountlyStore_addRequest") {
            synchronized(lock) {
                val requests = getRequests().toMutableList()
                L.v("[CountlyStore] addRequest, s:[$writeInSync] new q size:[${requests.size + 1}] r:[$requestStr]")
                if (requests.size >= maxRequestQueueSize) {
                    checkAndRemoveTooOldRequests(requests) // remove too old requests
                    if (requests.size >= maxRequestQueueSize) { // remove oldest if nothing is too old
                        deleteOldestRequests(requests)
                    }
                }
                requests.add(requestStr)
                storageWriteRequestQueue(Utils.joinCountlyStore(requests, DELIMITER), writeInSync)
            }
        }
    }

    /**
     * Removes the oldest requests from [requests] to make room for one more: all the overflow plus
     * one when the gradual cleaner is disabled, otherwise at most [REQUEST_REMOVAL_LOOP_LIMIT] plus one.
     */
    internal fun deleteOldestRequests(requests: MutableList<String>) = timed("CountlyStore_deleteOldestRequest") {
        if (requests.size < maxRequestQueueSize) {
            L.i("[CountlyStore] deleteOldestRequests, Request queue is already under the limit, no need to remove anything")
            return@timed
        }
        val overflow = requests.size - maxRequestQueueSize
        val requestsToRemove: Int
        if (disableGradualRequestCleaner) {
            requestsToRemove = overflow + 1
            L.w("[CountlyStore] deleteOldestRequests, the request queue is full, gradual cleaner disabled. Removing all overflow: $requestsToRemove request")
        } else {
            requestsToRemove = min(REQUEST_REMOVAL_LOOP_LIMIT, overflow) + 1 // +1 because it should open a new place for newcomer
            L.w("[CountlyStore] deleteOldestRequests, the request queue is full, will remove the oldest $requestsToRemove request")
        }
        requests.subList(0, requestsToRemove).clear()
        L.trackLogCode("w310", requestsToRemove)
    }

    /** Removes from [requestList] the requests older than the request age limit, if one is set. */
    internal fun checkAndRemoveTooOldRequests(requestList: MutableList<String>) = timed("CountlyStore_checkAndRemoveTooOldRequests") {
        if (dropAgeHours <= 0) {
            return@timed
        }
        L.i("[CountlyStore] checkAndRemoveTooOldRequests, will remove outdated requests from the queue")
        var removedRequests = 0
        val iterator = requestList.iterator()
        while (iterator.hasNext()) {
            val request = iterator.next()
            if (Utils.isRequestTooOld(request, dropAgeHours, reportedTime.clockMs(), "[CountlyStore]", L)) {
                L.v("[CountlyStore] checkAndRemoveTooOldRequests, removing:$request")
                iterator.remove()
                removedRequests++
            }
        }
        if (removedRequests > 0) {
            L.w("[CountlyStore] checkAndRemoveTooOldRequests, removed $removedRequests outdated requests")
            L.trackLogCode("w330", removedRequests)
        }
    }

    override fun removeRequest(requestStr: String) {
        if (requestStr.isEmpty()) {
            return
        }
        timed("CountlyStore_removeRequest") {
            synchronized(lock) {
                val requests = getRequests().toMutableList()
                if (requests.remove(requestStr)) {
                    storageWriteRequestQueue(Utils.joinCountlyStore(requests, DELIMITER), false)
                }
            }
        }
    }

    override fun replaceRequests(newConns: Array<String>) = timed("CountlyStore_replaceRequests") {
        replaceRequestList(newConns.asList())
    }

    override fun replaceRequestList(newConns: List<String>) = timed("CountlyStore_replaceRequestList") {
        storageWriteRequestQueue(Utils.joinCountlyStore(newConns, DELIMITER), false)
    }

    /**
     * True while storage could not read the stored request queue yet: [getRequests] gives only the requests queued
     * since, and storage writes none of them before it can read the stored ones.
     */
    internal fun requestQueueNotReadYet(): Boolean = storage.holdsUnreadValue(REQUEST_PREFERENCE)

    /**
     * Puts those of [requests] that the queue does not hold before the queued ones, in their order: requests made
     * before every queued one, as those another SDK had queued. Leaving out the ones the queue holds makes a second
     * call with the same requests change nothing.
     */
    internal fun addBeforeQueuedRequests(requests: List<String>) {
        synchronized(lock) {
            val queued = getRequests().asList()
            val missing = requests.filter { it !in queued }
            if (missing.isNotEmpty()) {
                replaceRequestList(missing + queued)
            }
        }
    }

    override fun updateRequests(update: (List<String>) -> List<String>?) = timed("CountlyStore_updateRequests") {
        synchronized(lock) {
            val requests = getRequests().asList()
            val updated = update(requests)
            if (updated != null) {
                shared.requestOnItsWay?.let { onItsWay -> onItsWay.queued = onItsWay.queued?.let { rewritten(it, requests, updated) } }
                replaceRequestList(updated)
            }
        }
    }

    /**
     * What [request], one of [before], is in [after], which an update made of them by rewriting each request in its
     * place or by leaving some out unchanged. Null when the update left it out, or [before] did not hold it.
     */
    private fun rewritten(request: String, before: List<String>, after: List<String>): String? {
        val at = before.indexOf(request)
        return when {
            at < 0 -> null
            after.size == before.size -> after[at]
            else -> request.takeIf { it in after }
        }
    }

    override fun markRequestBeingSent(requestStr: String): Boolean = synchronized(lock) {
        val queued = requestStr in getRequests()
        if (queued) {
            shared.requestOnItsWay = RequestOnItsWay(requestStr)
        }
        queued
    }

    override fun removeSentRequest(requestStr: String) {
        synchronized(lock) {
            val onItsWay = shared.requestOnItsWay
            if (onItsWay != null && onItsWay.read == requestStr) {
                shared.requestOnItsWay = null
                onItsWay.queued?.let { removeRequest(it) }
            } else {
                removeRequest(requestStr)
            }
        }
    }

    override fun recordEventToEventQueue(
        key: String,
        segmentation: MutableMap<String, Any>?,
        count: Int,
        sum: Double,
        dur: Double,
        timestamp: Long,
        hour: Int,
        dow: Int,
        eventID: String?,
        previousViewID: String?,
        currentViewId: String?,
        previousEventId: String?,
    ) {
        L.d("[CountlyStore] recordEventToEventQueue, key[$key], segmentation[$segmentation], count[$count], sum[$sum], dur[$dur], timestamp[$timestamp], hour[$hour], dow[$dow]")
        L.d("[CountlyStore] recordEventToEventQueue, eventID[$eventID], previousViewId[$previousViewID], currentViewId[$currentViewId], previousEventId[$previousEventId]")

        val event = Event()
        event.key = key
        event.segmentation = segmentation
        event.timestamp = timestamp
        event.hour = hour
        event.dow = dow
        event.count = count
        event.sum = sum
        event.dur = dur
        event.id = eventID
        event.pvid = previousViewID
        event.cvid = currentViewId
        event.peid = previousEventId

        timed("CountlyStore_recordEventToEventQueue") { addEvent(event) }
    }

    /** Adds [event] to the event queue, unless the queue already holds [MAX_EVENTS] events. */
    internal fun addEvent(event: Event) {
        if (!trackingEnabled()) {
            L.w("[CountlyStore] addEvent, Tracking config is disabled, event will not be added to the request queue.")
            L.trackLogCode("w505")
            return
        }

        timed("CountlyStore_addEvent") {
            synchronized(lock) {
                val events = getEventList().toMutableList()
                if (events.size < MAX_EVENTS) {
                    events.add(event)
                    writeEventDataToStorage(joinEvents(events))
                }
            }
        }
    }

    /**
     * Puts those of [events] that the event queue does not hold into it, as [addBeforeQueuedRequests] does with
     * requests. The queue gives its events by their time, whatever their order in it.
     */
    internal fun addBeforeQueuedEvents(events: List<Event>) {
        synchronized(lock) {
            val queued = getEventList()
            val missing = events.filter { it !in queued }
            if (missing.isNotEmpty()) {
                writeEventDataToStorage(joinEvents(missing + queued))
            }
        }
    }

    /** Replaces the stored event queue with [eventData]. */
    internal fun writeEventDataToStorage(eventData: String) {
        storageWriteEventQueue(eventData)
    }

    override fun setStarRatingPreferences(preferences: String) {
        writeStorage { putString(STAR_RATING_PREFERENCE, preferences) }
    }

    override fun getStarRatingPreferences(): String = storage.getString(STAR_RATING_PREFERENCE) ?: ""

    override fun setRemoteConfigValues(values: String) {
        writeStorage { putString(REMOTE_CONFIG_VALUES, values) }
    }

    override fun getRemoteConfigValues(): String = storage.getString(REMOTE_CONFIG_VALUES) ?: ""

    override fun setCachedAdvertisingId(advertisingId: String) {
        writeStorage { putString(CACHED_ADVERTISING_ID, advertisingId) }
    }

    override fun getCachedAdvertisingId(): String = storage.getString(CACHED_ADVERTISING_ID) ?: ""

    override fun removeEvents(eventsToRemove: List<Event>) {
        if (eventsToRemove.isEmpty()) {
            return
        }
        timed("CountlyStore_removeEvents") {
            synchronized(lock) {
                val events = getEventList().toMutableList()
                if (events.removeAll(eventsToRemove)) {
                    storageWriteEventQueue(joinEvents(events))
                }
            }
        }
    }

    /**
     * Joins the JSON text of [collection] with [DELIMITER]. An event's keys and values can hold colons in a row, so
     * every second colon of such a run is written as the JSON escape `\u003a`, which reads back as a colon: no
     * event's text then holds the delimiter. Outside strings a JSON colon never stands next to another, so only the
     * strings change.
     */
    private fun joinEvents(collection: List<Event>): String = timed("CountlyStore_joinEvents") {
        Utils.joinCountlyStore(collection.map { it.toJSON(L).toString().replace("::", ":\\u003a") }, DELIMITER)
    }

    /**
     * Keeps the push consent where the platform's push code reads it before the SDK is initialized. A store without
     * the push storage keeps none: the init of a named instance does not give back the push consent that the default
     * instance's user took away.
     */
    fun setConsentPush(consentValue: Boolean) {
        if (pushStorage == null) {
            L.d("[CountlyStore] setConsentPush, this instance does not own the shared push storage, skipping the push consent write")
            return
        }
        pushStorage.putString(CONSENT_PUSH_PREFERENCE, consentValue.toString())
    }

    /** The stored push consent: false when none is stored, and for a store without the push storage. */
    fun getConsentPush(): Boolean = pushStorage != null && getConsentPushNoInit(pushStorage)

    /**
     * The action of a notification that was tapped while the SDK was not initialized: the message's ID and the index
     * of what was tapped, each null when it is not stored. A store without the push storage has none: the action is
     * the default instance's to record.
     */
    fun getCachedPushData(): Array<String?> {
        if (pushStorage == null) {
            return arrayOfNulls(2)
        }
        return synchronized(cachedPushActionLock) {
            arrayOf(pushStorage.getString(CACHED_PUSH_ACTION_ID), pushStorage.getString(CACHED_PUSH_ACTION_INDEX))
        }
    }

    /** Forgets the action [getCachedPushData] gives. */
    fun clearCachedPushData() {
        if (pushStorage == null) {
            L.d("[CountlyStore] clearCachedPushData, this instance does not own the shared push storage, skipping")
            return
        }
        synchronized(cachedPushActionLock) {
            pushStorage.remove(CACHED_PUSH_ACTION_ID)
            pushStorage.remove(CACHED_PUSH_ACTION_INDEX)
        }
    }

    /** Removes every stored value, those of the push storage too when this store has it, and forgets the explicit storage cache. */
    fun clear() {
        synchronized(lock) {
            storage.clear()
            shared.esDirtyFlag = false
            esCache.clear()
            pushStorage?.clear()
        }
    }

    /**
     * Removes every stored value, as [clear] does, for good: this store writes nothing afterwards, so what its halted
     * instance still finishes, such as a request already on its way, leaves nothing for the next init.
     */
    fun erase() {
        synchronized(lock) {
            clear()
            erased = true
        }
    }

    /** Writes to [storage] with [write], unless [erase] emptied it. */
    private inline fun writeStorage(write: KeyValueStorage.() -> Unit) {
        synchronized(lock) {
            if (!erased) {
                storage.write()
            }
        }
    }

    /**
     * Puts [value] under [key] in the explicit storage cache, which the stores over the same storage share, unless
     * [erase] emptied the storage.
     */
    private fun writeCache(key: String, value: String) {
        synchronized(lock) {
            if (!erased) {
                esCache[key] = value
                shared.esDirtyFlag = true
            }
        }
    }

    override fun getDeviceID(): String? = storage.getString(PREFERENCE_KEY_ID_ID)

    override fun getDeviceIDType(): String? = storage.getString(PREFERENCE_KEY_ID_TYPE)

    override fun setDeviceID(id: String?) {
        writeStorage { putOrRemove(PREFERENCE_KEY_ID_ID, id) }
    }

    override fun setDeviceIDType(type: String?) {
        writeStorage { putOrRemove(PREFERENCE_KEY_ID_TYPE, type) }
    }

    override fun getDataSchemaVersion(): Int = storage.getString(STORAGE_SCHEMA_VERSION)?.toIntOrNull() ?: -1

    override fun setDataSchemaVersion(version: Int) {
        writeStorage { putString(STORAGE_SCHEMA_VERSION, version.toString()) }
    }

    /**
     * Check all used preferences to see if any one of the has set some data
     * This would be an indicator that the SDK had been started before
     */
    override fun anythingSetInStorage(): Boolean = STORED_SINCE_FIRST_RUN_KEYS.any { storage.contains(it) }

    override fun getHealthCheckCounterState(): String = storageRead(PREFERENCE_HEALTH_CHECK_STATE)

    override fun setHealthCheckCounterState(counterState: String) {
        synchronized(lock) {
            if (keptInCache(PREFERENCE_HEALTH_CHECK_STATE)) {
                L.v("[CountlyStore] Writing health check state to cache")
                writeCache(PREFERENCE_HEALTH_CHECK_STATE, counterState)
            } else {
                L.v("[CountlyStore] Writing health check state to preferences")
                writeStorage { putString(PREFERENCE_HEALTH_CHECK_STATE, counterState) }
            }
        }
    }

    /**
     * Adds one automatically detected crash to the stored count. It is written to storage in the
     * background: the synchronous save of the crash report that follows flushes it together with the
     * report, also in explicit storage mode, so reporting a crash costs one write.
     */
    override fun incrementAutomaticCrashCount() {
        synchronized(lock) {
            writeStorage { putString(PREFERENCE_HEALTH_CHECK_AUTOMATIC_CRASHES, (readAutomaticCrashCount() + 1).toString()) }
        }
    }

    override fun takeAutomaticCrashCount(): Int = synchronized(lock) {
        val count = readAutomaticCrashCount()
        if (count != 0) {
            writeStorage { remove(PREFERENCE_HEALTH_CHECK_AUTOMATIC_CRASHES) }
        }
        count
    }

    private fun readAutomaticCrashCount(): Int = storage.getString(PREFERENCE_HEALTH_CHECK_AUTOMATIC_CRASHES)?.toIntOrNull() ?: 0

    companion object {
        const val DELIMITER = ":::"
        internal const val REQUEST_PREFERENCE = "CONNECTIONS"
        private const val EVENTS_PREFERENCE = "EVENTS"
        private const val STAR_RATING_PREFERENCE = "STAR_RATING"
        private const val CACHED_ADVERTISING_ID = "ADVERTISING_ID"
        private const val REMOTE_CONFIG_VALUES = "REMOTE_CONFIG"
        private const val STORAGE_SCHEMA_VERSION = "SCHEMA_VERSION"
        internal const val PREFERENCE_KEY_ID_ID = "ly.count.android.api.DeviceId.id"
        internal const val PREFERENCE_KEY_ID_TYPE = "ly.count.android.api.DeviceId.type"
        private const val PREFERENCE_SERVER_CONFIG = "SERVER_CONFIG"
        private const val PREFERENCE_CONTENT_TRIGGER_GAPS = "CONTENT_TRIGGER_GAPS"
        private const val PREFERENCE_HEALTH_CHECK_STATE = "HEALTH_CHECK"
        private const val PREFERENCE_HEALTH_CHECK_AUTOMATIC_CRASHES = "HEALTH_CHECK_AUTOMATIC_CRASHES"

        //the keys of the push storage
        private const val CONSENT_PUSH_PREFERENCE = "ly.count.kmp.sdk.messaging.consent"
        private const val CACHED_PUSH_ACTION_ID = "PUSH_ACTION_ID"
        private const val CACHED_PUSH_ACTION_INDEX = "PUSH_ACTION_INDEX"
        private const val CACHED_PUSH_MESSAGING_PROVIDER = "PUSH_MESSAGING_PROVIDER"

        /**
         * Guards the two values of the cached push action, which the push code writes while an init on another thread
         * may read them: read half-written, the action would be forgotten without being recorded.
         */
        private val cachedPushActionLock = SynchronizedObject()

        /** The keys whose presence shows that the SDK ran before. */
        private val STORED_SINCE_FIRST_RUN_KEYS = listOf(
            REQUEST_PREFERENCE,
            EVENTS_PREFERENCE,
            STAR_RATING_PREFERENCE,
            CACHED_ADVERTISING_ID,
            REMOTE_CONFIG_VALUES,
            PREFERENCE_KEY_ID_ID,
            PREFERENCE_KEY_ID_TYPE,
            STORAGE_SCHEMA_VERSION,
            PREFERENCE_SERVER_CONFIG,
            PREFERENCE_HEALTH_CHECK_STATE,
        )

        /** The push consent the default instance stored in [pushStorage]; false when it stored none. */
        fun getConsentPushNoInit(pushStorage: KeyValueStorage): Boolean = pushStorage.getString(CONSENT_PUSH_PREFERENCE).toBoolean()

        /**
         * Keeps the action of a tapped notification in [pushStorage] until the default instance's next init records
         * it: the message's ID as [idKey] and the index of what was tapped as [indexKey].
         */
        fun cachePushData(idKey: String?, indexKey: String?, pushStorage: KeyValueStorage) {
            synchronized(cachedPushActionLock) {
                pushStorage.putOrRemove(CACHED_PUSH_ACTION_ID, idKey)
                pushStorage.putOrRemove(CACHED_PUSH_ACTION_INDEX, indexKey)
            }
        }

        /** Keeps the number of the push provider in use in [pushStorage]. */
        fun storeMessagingProvider(provider: Int, pushStorage: KeyValueStorage) {
            pushStorage.putString(CACHED_PUSH_MESSAGING_PROVIDER, provider.toString())
        }

        /** The number of the push provider stored in [pushStorage]; 0 when none is stored. */
        fun getMessagingProvider(pushStorage: KeyValueStorage): Int = pushStorage.getString(CACHED_PUSH_MESSAGING_PROVIDER)?.toIntOrNull() ?: 0

        /** One stored request queue of the requests of the stored request queue [earlier], then those of [later]. */
        internal fun joinedRequestQueues(earlier: String, later: String): String =
            Utils.joinCountlyStore(earlier.splitDroppingTrailingEmpty(DELIMITER) + later.splitDroppingTrailingEmpty(DELIMITER), DELIMITER)

        /** The maximum amount of events that can be held in the event queue. */
        private const val MAX_EVENTS = 1000

        /** The most requests a full queue drops per added request while the gradual cleaner is on. */
        private const val REQUEST_REMOVAL_LOOP_LIMIT = 100

        /**
         * The longest readable part of a storage namespace. The namespace becomes part of a file name, and file
         * names are capped at 255 bytes; the hash suffix keeps cut names apart.
         */
        private const val MAX_NAMESPACE_PREFIX_LENGTH = 100

        /**
         * Turns an instance name into a file-name-safe storage namespace: characters other than ASCII letters and
         * digits become '_', the readable part is cut at [MAX_NAMESPACE_PREFIX_LENGTH] characters, and the FNV-1a
         * hash of the whole name is appended in hex, so names that read the same after this ("a.b", "a-b") still
         * get their own storage. Null or empty gives the default instance's namespace, "".
         */
        fun sanitizeNamespace(name: String?): String {
            if (name.isNullOrEmpty()) {
                return ""
            }
            val sb = StringBuilder()
            for (c in name.take(MAX_NAMESPACE_PREFIX_LENGTH)) {
                sb.append(if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9') c else '_')
            }
            var hash = FNV_OFFSET_BASIS
            for (c in name) {
                hash = (hash xor c.code) * FNV_PRIME
            }
            return sb.append('_').append(hash.toUInt().toString(16)).toString()
        }

        private const val FNV_OFFSET_BASIS = 0x811C9DC5.toInt()
        private const val FNV_PRIME = 0x01000193
    }
}

/** Stores [value] under [key], or removes what is stored there when it is null. */
private fun KeyValueStorage.putOrRemove(key: String, value: String?) {
    if (value == null) {
        remove(key)
    } else {
        putString(key, value)
    }
}
