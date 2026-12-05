// Recording an event from inside the SDK, for modules that record events of their own.
package ly.count.kmp.sdk

/** Records events for the SDK's own modules. */
internal interface EventProvider {
    fun recordEventInternal(
        key: String?,
        segmentation: Map<String, Any?>?,
        count: Int,
        sum: Double,
        dur: Double,
        instant: UtilsTime.Instant?,
        eventIdOverride: String?,
    )
}
