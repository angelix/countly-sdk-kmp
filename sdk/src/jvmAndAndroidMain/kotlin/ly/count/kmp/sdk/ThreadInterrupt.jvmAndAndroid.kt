// The interrupt of a waiting thread on the JVM and Android, an InterruptedException that left the thread's interrupt
// flag cleared.
package ly.count.kmp.sdk

internal actual fun restoreInterrupt(error: Throwable): Boolean {
    if (error !is InterruptedException) {
        return false
    }
    Thread.currentThread().interrupt()
    return true
}
