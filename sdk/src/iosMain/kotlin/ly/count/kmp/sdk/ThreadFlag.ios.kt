// The thread flag on iOS: each thread holds the set of flags it set, in a thread local object.
package ly.count.kmp.sdk

import kotlin.native.concurrent.ThreadLocal

internal actual class ThreadFlag actual constructor() {
    actual fun get(): Boolean = this in FlagsSetOnThisThread.flags

    actual fun set(value: Boolean) {
        if (value) {
            FlagsSetOnThisThread.flags.add(this)
        } else {
            FlagsSetOnThisThread.flags.remove(this)
        }
    }
}

/** The flags the current thread set to true; every thread has its own. */
@ThreadLocal
private object FlagsSetOnThisThread {
    val flags = HashSet<ThreadFlag>()
}
