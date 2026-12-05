// A flag with a value of its own on each thread. The logger marks the threads that send its gathered lines with one,
// so that what those threads log meanwhile is not gathered.
package ly.count.kmp.sdk

/**
 * A flag whose value is the calling thread's own: each thread reads what it set itself, and false until it has.
 * Coroutines resume on other threads, so a flag set by one is cleared before it suspends.
 */
internal expect class ThreadFlag() {
    /** The value the calling thread set, false when it set none. */
    fun get(): Boolean

    /** Sets the value of the calling thread to [value]. */
    fun set(value: Boolean)
}
