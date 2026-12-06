// The interrupt of a thread that waits for a coroutine: on the JVM and Android another thread can interrupt the wait,
// which ends it with an error and clears the thread's interrupt flag. The logger's wait for a delivery, the SDK's one
// such wait, ends as when its time is up, and the thread keeps its interrupt.
package ly.count.kmp.sdk

/**
 * Whether [error] is the interrupt that ended the calling thread's wait, in which case the thread's interrupt flag is
 * set again for the thread's own code to see. False for any other error, and where threads are not interrupted.
 */
internal expect fun restoreInterrupt(error: Throwable): Boolean
