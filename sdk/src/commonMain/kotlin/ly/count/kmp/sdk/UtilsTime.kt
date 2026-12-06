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

    /** The wall clock every timestamp is read from. Another clock starts a sequence of timestamps of its own. */
    @Volatile
    internal var clock: Clock = Clock.System
        set(value) {
            field = value
            timeGenerator = TimeUniquesEnsurer()
        }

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
     * The current time in milliseconds, for stamping an event or a request. It is later than the value
     * returned before, even when the clock has not moved since the previous call, unless the clock went back.
     */
    fun currentTimestampMs(): Long = timeGenerator.uniqueTimestamp(::wallClockMs)

    /**
     * The clock's reading in milliseconds, for telling how long ago something was. It draws no timestamp, so
     * however often it is read, it moves the timestamps of events and requests no further ahead of the clock.
     */
    fun wallClockMs(): Long = clock.now().toEpochMilliseconds()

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
    fun currentTimestampSeconds(): Int = (wallClockMs() / 1000L).toInt()

    /**
     * The offset from UTC in minutes at [timestampMs] in the zone named [zoneId], or in the device's
     * time zone when it is null.
     */
    fun timezoneOffsetMinutes(
        timestampMs: Long = wallClockMs(),
        zoneId: String? = null,
    ): Int = utcOffsetMinutes(timestampMs, zoneId)

    /**
     * Hands out millisecond timestamps, each a millisecond after the one before when the clock has
     * not moved past it, so a burst within one millisecond keeps its order. When the clock reads less
     * than it did at the previous call, it went back, and the timestamps follow it from its value.
     * The clock is read under the lock a timestamp is drawn under, so the readings are drawn in the order
     * they were taken, and a thread held up with its reading is not taken for the clock going back.
     */
    internal class TimeUniquesEnsurer : SynchronizedObject() {
        //the clock's previous reading, and the previous timestamp, which a burst moves ahead of it
        private var lastClockMs = Long.MIN_VALUE
        private var lastTsMs = Long.MIN_VALUE

        fun uniqueTimestamp(readClockMs: () -> Long): Long = synchronized(this) {
            val clockMs = readClockMs()
            // change time back case
            val ms = if (clockMs < lastClockMs) clockMs else maxOf(clockMs, lastTsMs + 1)
            lastClockMs = clockMs
            lastTsMs = ms
            ms
        }
    }

    @Volatile
    private var timeGenerator = TimeUniquesEnsurer()
}
