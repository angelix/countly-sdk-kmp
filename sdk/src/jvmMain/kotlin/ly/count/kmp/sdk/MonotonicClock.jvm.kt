// Monotonic time on the JVM, from System.nanoTime.
package ly.count.kmp.sdk

internal actual fun elapsedRealtimeNanos(): Long = System.nanoTime()
