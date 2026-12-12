// On the JVM and Android, an exception no thread caught reaches the process's default handler of uncaught exceptions.
// Crash reporting puts its handler there, on top of the one in place, and reads every thread's stack.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile

/**
 * Held while the default handler is read and replaced, so two instances putting their handlers in place at once can
 * not both wrap the same handler, which would drop the first one out of the chain.
 */
private val defaultHandlerLock = SynchronizedObject()

internal actual fun installUncaughtExceptionHandler(onUncaught: (Throwable) -> Unit): InstalledUncaughtExceptionHandler =
    synchronized(defaultHandlerLock) {
        val handler = ChainedUncaughtExceptionHandler(onUncaught, Thread.getDefaultUncaughtExceptionHandler())
        Thread.setDefaultUncaughtExceptionHandler(handler)
        handler
    }

internal actual val maxStackTraceLineLengthDefault: Int = 200

internal actual fun crashStackTrace(throwable: Throwable): String = throwable.stackTraceToString()

internal actual fun crashSymbolicationFields(stackTrace: String): Map<String, Any> = emptyMap()

internal actual fun allThreadsStackTraces(maxThreadCount: Int, maxLinesPerThread: Int): String {
    val text = StringBuilder()
    var threadCount = 0

    for ((thread, frames) in Thread.getAllStackTraces()) {
        if (threadCount >= maxThreadCount) {
            break
        }

        text.append("\nThread ").append(thread.name).append('\n')
        for (i in 0 until minOf(frames.size, maxLinesPerThread)) {
            text.append(frames[i]).append('\n')
        }
        threadCount++
    }

    return text.toString()
}

/**
 * A handler in the default handler's chain, on top of [previous]. It holds its action only until it is uninstalled: a
 * handler that another one was put on top of stays in the chain for the life of the process, and must not keep the SDK
 * instance alive. The handler before it, which every exception is handed on to, it holds for good.
 */
private class ChainedUncaughtExceptionHandler(
    onUncaught: (Throwable) -> Unit,
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler, InstalledUncaughtExceptionHandler {
    @Volatile
    private var onUncaught: ((Throwable) -> Unit)? = onUncaught

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        onUncaught?.invoke(throwable)

        if (previous != null) {
            previous.uncaughtException(thread, throwable)
        } else {
            //what the JVM prints when no handler is set
            System.err.print("Exception in thread \"" + thread.name + "\" ")
            throwable.printStackTrace(System.err)
        }
    }

    override fun uninstall(): Boolean = synchronized(defaultHandlerLock) {
        onUncaught = null
        if (Thread.getDefaultUncaughtExceptionHandler() === this) {
            Thread.setDefaultUncaughtExceptionHandler(previous)
            true
        } else {
            false
        }
    }
}
