// Time for the SDK: millisecond timestamps that do not repeat recent ones, instants carrying the
// local hour and day of week, monotonic time for durations, and the device's offset from UTC. Every
// reading goes through a replaceable wall clock and monotonic clock, so tests can control time.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile
import kotlin.time.Clock

internal object UtilsTime {
    const val ONE_SECOND_IN_MS: Long = 1000

    /** The wall clock every timestamp is read from. */
    @Volatile
    internal var clock: Clock = Clock.System

    /** The clock every duration is measured with. */
    @Volatile
    internal var monotonicClock: MonotonicClock = MonotonicClock { elapsedRealtimeNanos() }

    /** A moment, with the hour and day of week it falls on in the device's time zone. */
    internal class Instant(
        val timestampMs: Long,
        val hour: Int,
        /** 0 for Sunday, 1 for Monday, up to 6 for Saturday. */
        val dow: Int,
    ) {
        companion object {
            /**
             * The instant of [timestampMs], with its hour and day of week in the zone named
             * [zoneId], or in the device's time zone when it is null.
             */
            fun get(timestampMs: Long, zoneId: String? = null): Instant {
                if (timestampMs < 0L) {
                    throw IllegalArgumentException("timestampInMillis must be greater than or equal to zero")
                }
                return Instant(timestampMs, hourOfDay(timestampMs, zoneId), dayOfWeek(timestampMs, zoneId))
            }
        }
    }

    /** The instant of the current moment, at a unique timestamp. */
    fun getCurrentInstant(): Instant = Instant.get(currentTimestampMs())

    /**
     * The current time in milliseconds. It differs from the last ten values returned, even when the
     * clock has not moved since the previous call.
     */
    fun currentTimestampMs(): Long = timeGenerator.uniqueTimestamp(clock.now().toEpochMilliseconds())

    /** Monotonic time in nanoseconds, for measuring how long an operation takes. */
    fun getNanoTime(): Long = monotonicClock.elapsedNanos()

    /**
     * Monotonic time in milliseconds, on a clock that a change of the device clock does not move.
     * Only the difference between two values is meaningful, so durations are measured with it
     * while timestamps stay on [currentTimestampMs].
     */
    fun monotonicTimeMs(): Long = monotonicClock.elapsedNanos() / 1_000_000L

    /** Whole seconds of [monotonicTimeMs], for durations reported in seconds. */
    fun monotonicTimeSeconds(): Long = monotonicTimeMs() / 1000L

    /** The current time in whole seconds. */
    fun currentTimestampSeconds(): Int = (clock.now().toEpochMilliseconds() / 1000L).toInt()

    /**
     * The offset from UTC in minutes at [timestampMs] in the zone named [zoneId], or in the device's
     * time zone when it is null.
     */
    fun timezoneOffsetMinutes(
        timestampMs: Long = clock.now().toEpochMilliseconds(),
        zoneId: String? = null,
    ): Int = utcOffsetMinutes(timestampMs, zoneId)

    /**
     * Hands out millisecond timestamps that differ from the last ten it handed out, by moving a
     * repeated value forward a millisecond at a time. When the clock goes back behind every
     * remembered value, it starts over from the clock's value.
     */
    internal class TimeUniquesEnsurer : SynchronizedObject() {
        private val lastTsMs = ArrayList<Long>(10)

        fun uniqueTimestamp(clockMs: Long): Long = synchronized(this) {
            var ms = clockMs

            // change time back case
            if (lastTsMs.size > 2 && ms < lastTsMs.min()) {
                lastTsMs.clear()
                lastTsMs.add(ms)
                return ms
            }

            // usual case
            while (lastTsMs.contains(ms)) {
                ms += 1
            }
            while (lastTsMs.size >= 10) {
                lastTsMs.removeAt(0)
            }
            lastTsMs.add(ms)
            ms
        }
    }

    private val timeGenerator = TimeUniquesEnsurer()
}
