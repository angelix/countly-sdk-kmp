// On Android the system reports when it started the app's process as a time since boot, which the wall clock gives as
// a timestamp.
package ly.count.kmp.sdk

import android.os.Process
import android.os.SystemClock
import kotlin.time.Clock

/**
 * The process start, worked out once: the two clocks are read a moment apart, so working it out again can give a time
 * a millisecond off.
 */
private val processStart: Long by lazy {
    wallTimeOfTimeSinceBoot(Process.getStartElapsedRealtime(), SystemClock.elapsedRealtime(), Clock.System.now().toEpochMilliseconds())
}

internal actual fun processStartTimestampMs(): Long? = processStart

internal actual fun appLaunchMeasuredFromProcessStart(): Boolean = true

/** The wall time of [sinceBootMs], a time since boot, when it is [nowSinceBootMs] since boot and [nowMs] on the wall clock. */
internal fun wallTimeOfTimeSinceBoot(sinceBootMs: Long, nowSinceBootMs: Long, nowMs: Long): Long = nowMs - (nowSinceBootMs - sinceBootMs)
