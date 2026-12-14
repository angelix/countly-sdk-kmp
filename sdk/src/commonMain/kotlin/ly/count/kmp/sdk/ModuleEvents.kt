// Recording events: the custom events the app records, timed events, and the internal events the SDK's own features
// record through the event provider. Each event gets its ID, the view IDs, the consent and filter checks, the internal
// limits and visibility before it joins the event queue, and some internal events send the queue at once.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized

/** The events module of an SDK instance; the app reaches it through [Events]. */
public class ModuleEvents internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    /** The timed events of this instance that are running, by key. */
    internal val timedEvents: MutableMap<String, Event> = HashMap()

    //used for tracking recorded custom event ID's. This is not updated when internal events are recorded
    internal var previousEventId: String = ""
    internal var previousEventName: String = ""
    internal var eventQueueProvider: EventQueueProvider = config.eventQueueProvider!!
    internal var safeEventIDGenerator: SafeIDGenerator = config.safeEventIDGenerator!!
    private val viewNameRecordingEnabled: Boolean = config.experimental.viewNameRecordingEnabled
    private val visibilityTracking: Boolean = config.experimental.visibilityTrackingEnabled

    //interface for SDK users
    internal val eventsInterface: Events

    init {
        L.v("[ModuleEvents] Initialising")

        //the SDK's other modules record their events through it
        eventProvider = object : EventProvider {
            override fun recordEventInternal(
                key: String?,
                segmentation: Map<String, Any?>?,
                count: Int,
                sum: Double,
                dur: Double,
                instant: UtilsTime.Instant?,
                eventIdOverride: String?,
            ) = this@ModuleEvents.recordEventInternal(key, segmentation, count, sum, dur, instant, eventIdOverride)
        }
        config.eventProvider = eventProvider

        eventsInterface = Events()
    }

    /**
     * Every event flush goes through here. The request queue module is reached through _cly and teardown nulls that
     * field, so a flush on a dying instance skips - leaving the event in the queue for the next init to pick up -
     * instead of throwing. Snapshotted on each call rather than once per event, because the field can go null between
     * a check and a use.
     */
    private fun sendEventsIfNeededWhenPossible(sendEvents: Boolean) {
        val requestQueueModule = _cly.moduleRequestQueue
        if (requestQueueModule != null) {
            requestQueueModule.sendEventsIfNeeded(sendEvents)
        } else {
            L.w("[ModuleEvents] sendEventsIfNeededWhenPossible, the request queue module is gone, leaving the events queued")
        }
    }

    /** True when any consent the internal event [key], one of [InternalEvents.consents], is recorded under is given. */
    private fun internalEventConsentGiven(key: String): Boolean =
        InternalEvents.consents.getValue(key).any { consentProvider.getConsent(it) }

    /**
     * Records the event [key] with the values given, at [instant] or now when it is null, under [eventIdOverride] or a
     * generated ID when it is null or empty. The caller's [segmentation] is not changed.
     */
    internal fun recordEventInternal(
        key: String?,
        segmentation: Map<String, Any?>?,
        count: Int,
        sum: Double,
        dur: Double,
        instant: UtilsTime.Instant?,
        eventIdOverride: String?,
    ) {
        val pccTsStartRecordEventInternal = if (pcc != null) UtilsTime.getNanoTime() else 0L

        L.v("[ModuleEvents] calling 'recordEventInternal'")
        if (key.isNullOrEmpty()) {
            L.w("[ModuleEvents] recordEventInternal, Valid Countly event key is required. Event will be ignored.")
            healthTracker.recordLogCode("w701", "events")
            return
        }
        var eventCount = count
        if (eventCount < 1) {
            L.w("[ModuleEvents] recordEventInternal, event count should be greater than zero. Key:[$key] count:[$eventCount]")
            healthTracker.recordLogCode("w750", "events")
            eventCount = 1
        }
        var eventDur = dur
        if (eventDur < 0) {
            L.w("[ModuleEvents] recordEventInternal, event duration can not be negative, it is ignored. Key:[$key] dur:[$eventDur]")
            healthTracker.recordLogCode("w750", "events")
            eventDur = 0.0
        }

        //the segmentation is logged once the filters and consent have decided what is recorded, see recordEventToEventQueue
        L.d("[ModuleEvents] recordEventInternal, key:[$key] eventIdOverride:[$eventIdOverride] segmentation entries:[${segmentation?.size ?: 0}] count:[$eventCount] sum:[$sum] dur:[$eventDur] instant:[$instant]")

        //the caller's map stays as it was: the event is recorded from a copy
        var eventSegmentation: MutableMap<String, Any?>? = segmentation?.let { LinkedHashMap(it) }
        if (eventSegmentation != null) {
            UtilsInternalLimits.removeUnsupportedDataTypes(eventSegmentation, L)
        }

        //record the current event timestamps
        //if a past event is recorded, instant value will not be null
        val eventInstant = instant ?: _cly.reportedTime.getCurrentInstant()

        val eventId = when {
            eventIdOverride == null -> safeEventIDGenerator.GenerateValue() // if eventIdOverride not provided generate an event ID
            eventIdOverride.isEmpty() -> {
                L.w("[ModuleEvents] provided event ID override value is empty. Will generate a new one.")
                safeEventIDGenerator.GenerateValue()
            }
            else -> eventIdOverride // if eventIdOverride is provided use it the event ID
        }

        //Sibling modules are reached through _cly and teardown nulls those fields. Read once into a local -
        //reading the field twice could return null after the check - and skip only the step that needs the
        //missing module: the event itself is still recorded to the event queue.
        val viewsModule = _cly.moduleViews
        val userProfileModule = _cly.moduleUserProfile

        //a view event carries the previous view's ID, any other event the current view's
        val isViewEvent = key == InternalEvents.viewEventKey
        val pvid = if (isViewEvent) viewIdProvider.getPreviousViewId() else null // Previous View ID
        val cvid = if (isViewEvent) null else viewIdProvider.getCurrentViewId() // Current View ID

        pcc?.TrackCounterTimeNs("ModuleEvents_recordEventInternalGenID", UtilsTime.getNanoTime() - pccTsStartRecordEventInternal)

        //before each event is recorded, check if user profile data needs to be saved
        if (userProfileModule != null) {
            userProfileModule.saveInternal()
        } else {
            L.w("[ModuleEvents] recordEventInternal, the user profile module is gone, not saving pending profile changes")
        }

        if (visibilityTracking) {
            val visibilitySegmentation = eventSegmentation ?: LinkedHashMap<String, Any?>().also { eventSegmentation = it }

            if (isViewEvent && !visibilitySegmentation.containsKey("visit")) {
                L.d("[ModuleEvents] recordEventInternal, visibility key will not be added to the end view event")
            } else {
                val appInBackground = deviceInfo.isInBackground()
                val state = if (appInBackground == "true") 0 else 1 // 0 in background, 1 in foreground
                L.d("[ModuleEvents] recordEventInternal, Adding visibility tracking to segmentation app in background:[$appInBackground] cly_v:[$state]")

                visibilitySegmentation[VISIBILITY_KEY] = state
            }
        }

        /** Adds the event to the event queue under [eventKey], with the [previousEventId] of the custom event before it. */
        fun recordToEventQueue(eventKey: String, recordedSegmentation: MutableMap<String, Any?>?, previousEventId: String?) {
            //removeUnsupportedDataTypes and the internal limits took every null value out, and the SDK adds none
            @Suppress("UNCHECKED_CAST")
            eventQueueProvider.recordEventToEventQueue(
                eventKey,
                recordedSegmentation as MutableMap<String, Any>?,
                eventCount,
                sum,
                eventDur,
                eventInstant.timestampMs,
                eventInstant.hour,
                eventInstant.dow,
                eventId,
                pvid,
                cvid,
                previousEventId,
            )
        }

        when (key) {
            InternalEvents.viewEventKey -> if (internalEventConsentGiven(key)) {
                val viewSegmentation = eventSegmentation ?: LinkedHashMap()
                if (viewNameRecordingEnabled) {
                    viewSegmentation[PREVIOUS_VIEW_NAME_KEY] = viewsModule?.previousViewName ?: ""
                }
                recordToEventQueue(key, viewSegmentation, null)
                sendEventsIfNeededWhenPossible(false)
            }
            in InternalEvents.consents -> if (internalEventConsentGiven(key)) {
                recordToEventQueue(key, eventSegmentation, null)
                sendEventsIfNeededWhenPossible(key in eventKeysSentAtOnce)
            }
            else -> {
                if (!configProvider.getCustomEventTrackingEnabled()) {
                    L.d("[ModuleEvents] recordEventInternal, Custom event tracking is disabled. Event [$key] will not be recorded.")
                    return
                }
                if (consentProvider.getConsent(Countly.CountlyFeatureNames.events)) {
                    //apply custom event listing filter
                    if (!UtilsListingFilters.applyEventFilter(key, configProvider)) {
                        L.w("[ModuleEvents] recordEventInternal, Event key [$key] was filtered out by event filter list. Event will not be recorded.")
                        return
                    }

                    val customSegmentation = eventSegmentation ?: LinkedHashMap()

                    // apply segmentation listing filters
                    UtilsListingFilters.applySegmentationFilter(customSegmentation, configProvider, L)

                    // then apply specific event segmentation listing filters if any
                    UtilsListingFilters.applyEventSegmentationFilter(key, customSegmentation, configProvider, L)

                    val keyTruncated = UtilsInternalLimits.truncateKeyLength(key, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleEvents] recordEventInternal")

                    UtilsInternalLimits.applySdkInternalLimitsToSegmentation(customSegmentation, _cly.sdkInternalLimits, L, "[ModuleEvents] recordEventInternal")

                    if (viewNameRecordingEnabled) {
                        customSegmentation[CURRENT_VIEW_NAME_KEY] = viewsModule?.currentViewName ?: ""
                        customSegmentation[PREVIOUS_EVENT_NAME_KEY] = previousEventName
                    }

                    recordToEventQueue(keyTruncated, customSegmentation, previousEventId)
                    previousEventId = eventId
                    previousEventName = keyTruncated
                    sendEventsIfNeededWhenPossible(false)
                }
            }
        }

        pcc?.TrackCounterTimeNs("ModuleEvents_recordEventInternal", UtilsTime.getNanoTime() - pccTsStartRecordEventInternal)
    }

    internal fun startEventInternal(key: String): Boolean {
        if (key.isEmpty()) {
            L.w("[ModuleEvents] Can't start event with a null or empty key")
            healthTracker.recordLogCode("w700", "events")
            return false
        }
        if (timedEvents.containsKey(key)) {
            L.w("[ModuleEvents] startEventInternal, a timed event with this key is already running, the call is ignored. Key:[$key]")
            healthTracker.recordLogCode("w722", "events")
            return false
        }
        L.d("[ModuleEvents] Starting event: [$key]")
        val instant = _cly.reportedTime.getCurrentInstant()
        val timedEvent = Event(key, instant.timestampMs, instant.hour, instant.dow)
        timedEvent.monotonicStartMs = UtilsTime.monotonicTimeMs()
        timedEvents[key] = timedEvent
        return true
    }

    internal fun endEventInternal(key: String, segmentation: Map<String, Any?>?, count: Int, sum: Double): Boolean {
        L.d("[ModuleEvents] Ending event: [$key]")

        if (key.isEmpty()) {
            L.w("[ModuleEvents] Can't end event with a null or empty key")
            healthTracker.recordLogCode("w700", "events")
            return false
        }

        val event = timedEvents.remove(key)

        if (event == null) {
            L.w("[ModuleEvents] endEventInternal, no timed event with this key is running, the call is ignored. Key:[$key]")
            healthTracker.recordLogCode("w720", "events")
            return false
        }

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.events)) {
            return true
        }

        var eventCount = count
        if (eventCount < 1) {
            L.w("[ModuleEvents] endEventInternal, event count should be greater than zero, key [$key], count:[$eventCount]. Count will be reset to '1'.")
            healthTracker.recordLogCode("w750", "events")
            eventCount = 1
        }
        L.d("[ModuleEvents] Ending event: [$key]")

        //measured on the monotonic clock, so a change of the device clock does not change it
        val duration = (UtilsTime.monotonicTimeMs() - event.monotonicStartMs) / 1000.0
        val instant = UtilsTime.Instant(event.timestamp, event.hour, event.dow)

        eventProvider.recordEventInternal(key, segmentation, eventCount, sum, duration, instant, null)
        return true
    }

    internal fun cancelEventInternal(key: String): Boolean {
        if (key.isEmpty()) {
            L.w("[ModuleEvents] Can't cancel event with a null or empty key")
            healthTracker.recordLogCode("w700", "events")
            return false
        }

        if (timedEvents.remove(key) == null) {
            L.w("[ModuleEvents] cancelEventInternal, no timed event with this key is running, the call is ignored. Key:[$key]")
            healthTracker.recordLogCode("w721", "events")
            return false
        }

        return true
    }

    override fun initFinished(config: CountlyConfig) {
        checkCachedPushData()
    }

    /**
     * Records the action of a notification that was tapped while the SDK was not initialized, and forgets it. Only
     * Android's push code keeps one: there a tap can start the app's process without its init.
     */
    private fun checkCachedPushData() {
        val store = _cly.countlyStore ?: return
        L.d("[ModuleEvents] Starting cache call")

        val (messageId, buttonIndex) = store.getCachedPushData()

        if (messageId != null && buttonIndex != null) {
            //found valid data cached, record it
            L.d("[ModuleEvents] Found cached push event, recording it")
            recordPushAction(messageId, buttonIndex, InternalEvents.pushActionPlatformAndroid)
        }

        if (messageId != null || buttonIndex != null) {
            //if something was recorded, clear it
            store.clearCachedPushData()
        }
    }

    /** Records that [buttonIndex] of the push message [messageId] was acted on, on [platform]. */
    internal fun recordPushAction(messageId: String, buttonIndex: Any, platform: String) {
        val segmentation = mapOf(
            InternalEvents.pushActionPlatformKey to platform,
            InternalEvents.pushActionIdKey to messageId,
            InternalEvents.pushActionIndexKey to buttonIndex,
        )
        recordEventInternal(InternalEvents.pushActionEventKey, segmentation, 1, 0.0, 0.0, null, null)
    }

    /**
     * Cancels the timed events that are running and forgets the custom event recorded last, so that no event
     * recorded after this reports time from before it or names an event before it.
     */
    internal fun cancelTimedEventsAndForgetThePreviousEvent() {
        if (timedEvents.isNotEmpty()) {
            L.w("[ModuleEvents] cancelTimedEventsAndForgetThePreviousEvent, cancelling the timed events that are running: [${timedEvents.size}]")
            timedEvents.clear()
        }
        previousEventId = ""
        previousEventName = ""
    }

    override fun halt() {
        timedEvents.clear()
    }

    /** Records the app's events: custom events, past events and timed events. */
    public inner class Events internal constructor() {
        /**
         * Records the event [key] that happened at [timestamp], a unix timestamp in milliseconds. Use this to record
         * events that you tracked and stored yourself. The timestamp is a time of the device's clock: with a timestamp
         * offset set, it is sent moved back by the offset, as the SDK's own times are.
         *
         * @param segmentation the segmentation to record with it, or null for none
         */
        public fun recordPastEvent(key: String, segmentation: Map<String, Any?>?, timestamp: Long) {
            synchronized(_cly.lock) {
                recordPastEvent(key, segmentation, 1, 0.0, 0.0, timestamp)
            }
        }

        /**
         * Records the event [key] that happened at [timestamp], a unix timestamp in milliseconds. Use this to record
         * events that you tracked and stored yourself. The timestamp is a time of the device's clock: with a timestamp
         * offset set, it is sent moved back by the offset, as the SDK's own times are.
         *
         * @param segmentation the segmentation to record with it, or null for none
         * @param count how many of these events have occurred
         * @param sum the sum to record with it
         * @param dur the duration of the event, in seconds
         */
        public fun recordPastEvent(key: String, segmentation: Map<String, Any?>?, count: Int, sum: Double, dur: Double, timestamp: Long) {
            synchronized(_cly.lock) {
                L.i("[Events] Calling recordPastEvent: [$key]")
                if (!isLiveHandle("[Events] recordPastEvent")) {
                    return
                }
                healthTracker.recordUsage("events", "record")

                var eventTimestamp = timestamp
                if (eventTimestamp <= 0) {
                    L.w("[Events] recordPastEvent, provided timestamp has to be greater that zero. Replacing that timestamp with the current time")
                    healthTracker.recordLogCode("w750", "events")
                    eventTimestamp = _cly.reportedTime.currentTimestampMs()
                } else {
                    //a time of the device's clock, which the instance reports as it reports its own readings
                    eventTimestamp = _cly.reportedTime.shifted(eventTimestamp)
                }

                val instant = UtilsTime.Instant.get(eventTimestamp)
                recordEventInternal(key, segmentation, count, sum, dur, instant, null)
            }
        }

        /**
         * Starts the timed event [key], which must not be empty.
         *
         * @return true if no event with this key was running and the event started, false otherwise
         */
        public fun startEvent(key: String): Boolean = synchronized(_cly.lock) {
            L.i("[Events] Calling startEvent: [$key]")
            if (!isLiveHandle("[Events] startEvent")) {
                return@synchronized false
            }
            healthTracker.recordUsage("events", "start")

            startEventInternal(key)
        }

        /**
         * Ends the timed event [key] and records it, with its duration.
         *
         * @return true if an event with this key was running, false otherwise
         */
        public fun endEvent(key: String): Boolean = synchronized(_cly.lock) {
            endEvent(key, null, 1, 0.0)
        }

        /**
         * Ends the timed event [key] and records it, with its duration.
         *
         * @param segmentation the segmentation to record with it, or null for none
         * @param count the count to record with it, more than zero
         * @param sum the sum to record with it
         * @return true if an event with this key was running, false otherwise
         */
        public fun endEvent(key: String, segmentation: Map<String, Any?>?, count: Int, sum: Double): Boolean = synchronized(_cly.lock) {
            L.i("[Events] Calling endEvent: [$key]")
            if (!isLiveHandle("[Events] endEvent")) {
                return@synchronized false
            }
            healthTracker.recordUsage("events", "end")

            endEventInternal(key, segmentation, count, sum)
        }

        /**
         * Cancels the timed event [key] without recording it.
         *
         * @return true if an event with this key was running, false otherwise
         */
        public fun cancelEvent(key: String): Boolean = synchronized(_cly.lock) {
            L.i("[Events] Calling cancelEvent: [$key]")
            if (!isLiveHandle("[Events] cancelEvent")) {
                return@synchronized false
            }
            healthTracker.recordUsage("events", "cancel")

            cancelEventInternal(key)
        }

        /** Records the custom event [key], which must not be empty, with no segmentation, a count of one and a sum of zero. */
        public fun recordEvent(key: String) {
            synchronized(_cly.lock) {
                recordEvent(key, null, 1, 0.0)
            }
        }

        /** Records the custom event [key] with no segmentation, the [count] given, more than zero, and a sum of zero. */
        public fun recordEvent(key: String, count: Int) {
            synchronized(_cly.lock) {
                recordEvent(key, null, count, 0.0)
            }
        }

        /** Records the custom event [key] with no segmentation, and the [count], more than zero, and [sum] given. */
        public fun recordEvent(key: String, count: Int, sum: Double) {
            synchronized(_cly.lock) {
                recordEvent(key, null, count, sum)
            }
        }

        /**
         * Records the custom event [key] with the [segmentation] given, a count of one and a sum of zero.
         *
         * @param segmentation the segmentation to record with it, or null for none. Allowed values are String, Int,
         * Long, Double, Float and Boolean, and arrays and lists of them
         */
        public fun recordEvent(key: String, segmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                recordEvent(key, segmentation, 1, 0.0)
            }
        }

        /**
         * Records the custom event [key] with the [segmentation] and [count] given, and a sum of zero.
         *
         * @param segmentation the segmentation to record with it, or null for none. Allowed values are String, Int,
         * Long, Double, Float and Boolean, and arrays and lists of them
         * @param count the count to record with it, more than zero
         */
        public fun recordEvent(key: String, segmentation: Map<String, Any?>?, count: Int) {
            synchronized(_cly.lock) {
                recordEvent(key, segmentation, count, 0.0)
            }
        }

        /**
         * Records the custom event [key] with the values given.
         *
         * @param segmentation the segmentation to record with it, or null for none. Allowed values are String, Int,
         * Long, Double, Float and Boolean, and arrays and lists of them
         * @param count the count to record with it, more than zero
         * @param sum the sum to record with it
         */
        public fun recordEvent(key: String, segmentation: Map<String, Any?>?, count: Int, sum: Double) {
            synchronized(_cly.lock) {
                recordEvent(key, segmentation, count, sum, 0.0)
            }
        }

        /**
         * Records the custom event [key] with the values given.
         *
         * @param segmentation the segmentation to record with it, or null for none. Allowed values are String, Int,
         * Long, Double, Float and Boolean, and arrays and lists of them
         * @param count the count to record with it, more than zero
         * @param sum the sum to record with it
         * @param dur the duration of the event, in seconds
         */
        public fun recordEvent(key: String, segmentation: Map<String, Any?>?, count: Int, sum: Double, dur: Double) {
            synchronized(_cly.lock) {
                L.i("[Events] Calling recordEvent: [$key]")
                if (!isLiveHandle("[Events] recordEvent")) {
                    return
                }
                healthTracker.recordUsage("events", "record")

                //the caller's map stays as it was: the limit is applied to a copy
                val limitedSegmentation = segmentation?.let { LinkedHashMap(it) }
                if (limitedSegmentation != null) {
                    UtilsInternalLimits.truncateSegmentationValues(limitedSegmentation, _cly.sdkInternalLimits.maxSegmentationValues!!, "[Events] recordEvent,", L)
                }

                eventProvider.recordEventInternal(key, limitedSegmentation, count, sum, dur, null, null)
            }
        }
    }

    internal companion object {
        const val VISIBILITY_KEY = "cly_v"
        const val PREVIOUS_EVENT_NAME_KEY = "cly_pen"
        const val PREVIOUS_VIEW_NAME_KEY = "cly_pvn"
        const val CURRENT_VIEW_NAME_KEY = "cly_cvn"

        /** The internal events that send the event queue as soon as they are recorded: feedback answers and push actions. */
        val eventKeysSentAtOnce: Set<String> = setOf(InternalEvents.npsEventKey, InternalEvents.surveyEventKey, InternalEvents.pushActionEventKey)
    }
}
