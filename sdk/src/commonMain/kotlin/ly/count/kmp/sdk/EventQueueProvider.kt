// The event queue as the event-recording modules see it.
package ly.count.kmp.sdk

/** Adds recorded events to the event queue. */
internal interface EventQueueProvider {
    /**
     * Adds an event to the event queue. [timestamp] is in milliseconds, [hour] and [dow] are the
     * local hour and day of week it happened on. [sum] is sent as given; a NaN or infinite sum is
     * left out of the event's JSON together with its duration.
     */
    fun recordEventToEventQueue(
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
    )
}
