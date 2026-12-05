// Monotonic time on Android: the time since boot, including deep sleep.
package ly.count.kmp.sdk

import android.os.SystemClock

internal actual fun elapsedRealtimeNanos(): Long = SystemClock.elapsedRealtimeNanos()
