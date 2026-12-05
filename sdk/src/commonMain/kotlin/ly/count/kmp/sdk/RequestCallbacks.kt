// The callbacks waiting for queued requests, by the callback ID each request carries. The threads that
// queue requests add to it while the processor that sends them reads and removes from it.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/** The callbacks of queued requests by callback ID, safe to use from any thread. */
internal class RequestCallbacks {
    private val lock = SynchronizedObject()
    private val callbacks = HashMap<String, InternalRequestCallback>()

    operator fun get(callbackId: String): InternalRequestCallback? = synchronized(lock) { callbacks[callbackId] }

    operator fun set(callbackId: String, callback: InternalRequestCallback) {
        synchronized(lock) { callbacks[callbackId] = callback }
    }

    /** Removes the callback of [callbackId]; a request without a callback ID has none to remove. */
    fun remove(callbackId: String?): InternalRequestCallback? = synchronized(lock) { callbacks.remove(callbackId) }
}
