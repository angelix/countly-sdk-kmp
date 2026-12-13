// The time an SDK instance reports to the server: the process's clock, moved back by the instance's timestamp
// offset. Every time an instance sends is read here, so that none of them carries the unmoved time.
package ly.count.kmp.sdk

import kotlin.concurrent.Volatile

/**
 * Time as one SDK instance reports it. The clock and the sequence of unique timestamps belong to the process
 * ([UtilsTime]); each instance moves what it reads back by its own [offsetMs].
 */
internal class ReportedTime {
    /** How far back the instance moves the times it reports, in milliseconds. */
    @Volatile
    var offsetMs: Long = 0L

    /** Makes [offsetMs] the instance's offset. A negative value is ignored, with a warning that begins with [logPrefix]. */
    fun takeOffset(offsetMs: Long, L: ModuleLog, logPrefix: String) {
        if (offsetMs < 0) {
            L.w("$logPrefix The timestamp offset [$offsetMs] is negative and is ignored")
            return
        }
        this.offsetMs = offsetMs
    }

    /** [wallMs], a reading of the clock, as the instance reports it. A moved time before the epoch reads as zero. */
    fun shifted(wallMs: Long): Long = maxOf(0L, wallMs - offsetMs)

    /** The current time for stamping an event or a request, see [UtilsTime.currentTimestampMs]. */
    fun currentTimestampMs(): Long = shifted(UtilsTime.currentTimestampMs())

    /** The instant of the current moment, at a unique timestamp, with the hour and day of week of the moved time. */
    fun getCurrentInstant(): UtilsTime.Instant = UtilsTime.Instant.get(currentTimestampMs())

    /** The clock's reading, which draws no timestamp, see [UtilsTime.wallClockMs]. */
    fun clockMs(): Long = shifted(UtilsTime.wallClockMs())
}
