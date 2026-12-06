// The shutdown hook the SDK registers with the JVM on its first init. When the JVM exits it writes what every
// instance holds only in memory, and every change still on its way to a file, to the SDK's files. It sends nothing.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic

internal object JvmShutdownHook {
    /**
     * How long the exit waits for the SDK's files to be written. A write held up longer, as by a lock of the SDK that
     * the thread calling exit holds, is given up, so the JVM still exits.
     */
    private const val WRITE_TIMEOUT_MS = 3_000L

    private val installed = atomic(false)

    /** The thread the JVM runs at exit. */
    val thread: Thread = Thread(::run, "Countly shutdown")

    /** Registers [thread] with the JVM; only the first call does. A JVM already shutting down takes none, as [L] logs. */
    fun install(L: ModuleLog) {
        if (installed.compareAndSet(expect = false, update = true)) {
            try {
                Runtime.getRuntime().addShutdownHook(thread)
            } catch (e: IllegalStateException) {
                L.w("[JvmShutdownHook] install, the JVM is shutting down, so what the SDK holds only in memory is not written to its files at exit")
            }
        }
    }

    /**
     * Writes the state of every instance to its storage and waits until every storage file holds its changes, for at
     * most [WRITE_TIMEOUT_MS]. The writing runs on a thread of its own, which the JVM does not wait for after that.
     */
    fun run() {
        val writer = Thread(::write, "Countly shutdown writer")
        writer.isDaemon = true
        writer.start()
        writer.join(WRITE_TIMEOUT_MS)
    }

    private fun write() {
        Countly.saveAllForExit()
        //the files of stopped instances too: their last changes may still be on their way
        flushOpenStorages()
    }
}
