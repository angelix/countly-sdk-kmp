// On iOS nothing interrupts a waiting thread, so no error is an interrupt.
package ly.count.kmp.sdk

internal actual fun restoreInterrupt(error: Throwable): Boolean = false
