// Monotonic time on iOS: CLOCK_MONOTONIC, which on Apple platforms counts from boot and keeps
// counting while the device sleeps.
package ly.count.kmp.sdk

import kotlinx.cinterop.convert
import platform.posix.CLOCK_MONOTONIC
import platform.posix.clock_gettime_nsec_np

internal actual fun elapsedRealtimeNanos(): Long = clock_gettime_nsec_np(CLOCK_MONOTONIC.convert()).toLong()
