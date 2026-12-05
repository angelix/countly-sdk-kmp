// The clock the SDK measures durations with. It only moves forward and keeps counting while the
// device sleeps, so changes of the device clock never stretch or shrink a measured duration.
package ly.count.kmp.sdk

/** A source of monotonic time. Only the difference between two readings is meaningful. */
internal fun interface MonotonicClock {
    /** Nanoseconds since a fixed point in the past, counting time the device spent asleep. */
    fun elapsedNanos(): Long
}

/**
 * Nanoseconds since the device started, including time asleep. On the JVM, which has no such
 * clock, it is the JVM's monotonic time.
 */
internal expect fun elapsedRealtimeNanos(): Long
