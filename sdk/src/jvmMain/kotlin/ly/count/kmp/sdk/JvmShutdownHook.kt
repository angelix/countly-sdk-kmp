// The shutdown hook the SDK registers with the JVM on its first init. When the JVM exits it writes what every
// instance holds only in memory, and every change still on its way to a file, to the SDK's files. It sends nothing.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic

internal object JvmShutdownHook {
    private val installed = atomic(false)

    /** The thread the JVM runs at exit. */
    val thread: Thread = Thread(::run, "Countly shutdown")

    /** Registers [thread] with the JVM; only the first call does. */
    fun install() {
        if (installed.compareAndSet(expect = false, update = true)) {
            Runtime.getRuntime().addShutdownHook(thread)
        }
    }

    /** Writes the state of every instance to its storage, then waits until every storage file holds its changes. */
    fun run() {
        Countly.saveAllForExit()
        //the files of stopped instances too: their last changes may still be on their way
        flushOpenStorages()
    }
}
