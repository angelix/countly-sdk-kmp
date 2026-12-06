// The callbacks waiting for the answers to a module's requests. The teardown cancels the scope an answer arrives on,
// so a callback still waiting at halt would never be called: halt tells each of them instead, and a request made after
// halt is answered at once.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * The callbacks waiting for the answers to a module's requests, guarded by [lock], which the module shares when what
 * it keeps beside them must see [halted] change at the same moment.
 */
internal class WaitingCallbacks(private val lock: SynchronizedObject = SynchronizedObject()) {
    private val waiting = mutableListOf<WaitingCallback>()

    /** Set by [halt]; an owner sharing [lock] reads it under that lock. */
    var halted: Boolean = false
        private set

    /**
     * A callback waiting for the answer to a request, told once: with the answer, by whoever [take]s it first, or by
     * halt, through [onHalt], when the instance stops before the answer arrives.
     */
    inner class WaitingCallback(val onHalt: () -> Unit) {
        /** Takes the callback off the waiting ones; false when halt has told it already. */
        fun take(): Boolean = synchronized(lock) { waiting.remove(this) }
    }

    /**
     * Notes that a callback waits for the answer to the request about to be made. When the instance is halted, that
     * answer would never arrive: [onHalt] is called at once and the result is null.
     */
    fun await(onHalt: () -> Unit): WaitingCallback? {
        val callback = WaitingCallback(onHalt)
        val isHalted = synchronized(lock) {
            if (!halted) {
                waiting += callback
            }
            halted
        }
        if (isHalted) {
            onHalt()
            return null
        }
        return callback
    }

    /** Marks the halt and tells every waiting callback, handing a callback that fails to [onFailure]. */
    fun halt(onFailure: (Exception) -> Unit) {
        //under the lock, so whatever the owner does under it finishes first and everything after sees the flag
        val unanswered = synchronized(lock) {
            halted = true
            waiting.toList().also { waiting.clear() }
        }

        //their answers never arrive, as the teardown cancels the scope they would arrive on
        for (callback in unanswered) {
            try {
                callback.onHalt()
            } catch (ex: Exception) {
                onFailure(ex)
            }
        }
    }
}
