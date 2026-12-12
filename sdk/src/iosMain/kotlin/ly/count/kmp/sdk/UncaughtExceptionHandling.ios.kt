// On iOS, a Kotlin exception nothing caught reaches the Kotlin/Native hook of unhandled exceptions, and an Objective-C
// exception nothing caught reaches Foundation's handler of uncaught exceptions. Crash reporting puts its handler in both
// places, each on top of the one in place, and catches the signals that end the app while it has a handler there. The
// stacks of other threads can not be read.
@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)

package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.invoke
import kotlinx.cinterop.staticCFunction
import platform.Foundation.NSException
import platform.Foundation.NSGetUncaughtExceptionHandler
import platform.Foundation.NSSetUncaughtExceptionHandler
import platform.Foundation.NSUncaughtExceptionHandler
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ReportUnhandledExceptionHook
import kotlin.native.getUnhandledExceptionHook
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException

/** Held while the hook and the Foundation handler are read and replaced, and while [objectiveCHandlers] changes. */
private val handlersLock = SynchronizedObject()

/** The installed handlers the Foundation handler calls, oldest first. */
private val objectiveCHandlers = mutableListOf<IosUncaughtExceptionHandler>()

/** The Foundation handler that was in place before [onUncaughtObjectiveCException] was put there. */
private var previousObjectiveCHandler: CPointer<NSUncaughtExceptionHandler>? = null

/**
 * Whether [onUncaughtObjectiveCException] is in Foundation's chain of handlers. Once there, it is not put there again
 * until it is taken out: a handler the app put on top of it hands exceptions on to it, and putting it on top again would
 * make a loop.
 */
private var objectiveCHandlerInChain = false

private val objectiveCHandler: CPointer<NSUncaughtExceptionHandler> = staticCFunction(::onUncaughtObjectiveCException)

internal actual fun installUncaughtExceptionHandler(onUncaught: (Throwable) -> Unit): InstalledUncaughtExceptionHandler =
    synchronized(handlersLock) {
        val handler = IosUncaughtExceptionHandler(onUncaught, getUnhandledExceptionHook())
        setUnhandledExceptionHook(handler.hook)

        objectiveCHandlers.add(handler)
        if (!objectiveCHandlerInChain) {
            previousObjectiveCHandler = NSGetUncaughtExceptionHandler()
            NSSetUncaughtExceptionHandler(objectiveCHandler)
            objectiveCHandlerInChain = true
        }
        if (objectiveCHandlers.size == 1) {
            installCrashSignalActions()
        }

        handler
    }

internal actual val maxStackTraceLineLengthDefault: Int = Int.MAX_VALUE

internal actual fun crashStackTrace(throwable: Throwable): String =
    if (throwable is ObjectiveCException) {
        (listOf(throwable.message) + throwable.callStackSymbols).joinToString("\n")
    } else {
        throwable.stackTraceToString()
    }

internal actual fun allThreadsStackTraces(maxThreadCount: Int, maxLinesPerThread: Int): String = ""

/**
 * An Objective-C exception nothing caught, as a crash report carries it: its name and reason, and its call stack. A
 * signal that ends the app is reported as one, named "Fatal Signal", as the iOS SDK reports it.
 */
internal class ObjectiveCException(name: String, reason: String?, val callStackSymbols: List<String>) :
    Throwable(if (reason == null) name else "$name: $reason") {
    override val message: String get() = super.message!!
}

/**
 * Foundation's handler of uncaught exceptions is a C function, which holds no state, so this one function serves every
 * installed handler: it calls each one's action, the latest installed first, and then hands the exception to the
 * Foundation handler that was in place before it.
 */
private fun onUncaughtObjectiveCException(exception: NSException?) {
    val previous = synchronized(handlersLock) { previousObjectiveCHandler }
    val throwable = ObjectiveCException(
        exception?.name ?: "NSException",
        exception?.reason,
        exception?.callStackSymbols?.map { it.toString() } ?: emptyList(),
    )

    val isFirstCrash = beginAutomaticCrashReport()
    recordWithInstalledHandlers(throwable)
    if (isFirstCrash) {
        endAutomaticCrashReport()
    }

    previous?.invoke(exception)
}

/** Calls the action of every installed handler with [crash], the latest installed first. */
internal fun recordWithInstalledHandlers(crash: ObjectiveCException) {
    val handlers = synchronized(handlersLock) { objectiveCHandlers.toList() }
    for (handler in handlers.asReversed()) {
        handler.onObjectiveCException(crash)
    }
}

/**
 * The handler of one install: [hook] sits in the Kotlin/Native chain on top of [previousHook], and the Foundation
 * handler calls its action. It holds its action only until it is uninstalled, so a hook that another one was put on top
 * of does not keep the SDK instance alive.
 */
private class IosUncaughtExceptionHandler(
    onUncaught: (Throwable) -> Unit,
    private val previousHook: ReportUnhandledExceptionHook?,
) : InstalledUncaughtExceptionHandler {
    @Volatile
    private var onUncaught: ((Throwable) -> Unit)? = onUncaught

    /** Calls the action, then the hook before it; with none, ends the process the way Kotlin/Native does. */
    val hook: ReportUnhandledExceptionHook = { throwable ->
        val isFirstCrash = beginAutomaticCrashReport()
        this.onUncaught?.invoke(throwable)
        if (isFirstCrash) {
            endAutomaticCrashReport()
        }
        if (previousHook != null) {
            previousHook.invoke(throwable)
        } else {
            terminateWithUnhandledException(throwable)
        }
    }

    fun onObjectiveCException(throwable: ObjectiveCException) {
        onUncaught?.invoke(throwable)
    }

    override fun uninstall(): Boolean = synchronized(handlersLock) {
        onUncaught = null

        val hookRestored = getUnhandledExceptionHook() === hook
        if (hookRestored) {
            setUnhandledExceptionHook(previousHook)
        }

        objectiveCHandlers.remove(this)
        var objectiveCHandlerRestored = true
        if (objectiveCHandlers.isEmpty() && objectiveCHandlerInChain) {
            objectiveCHandlerRestored = NSGetUncaughtExceptionHandler() == objectiveCHandler
            if (objectiveCHandlerRestored) {
                NSSetUncaughtExceptionHandler(previousObjectiveCHandler)
                previousObjectiveCHandler = null
                objectiveCHandlerInChain = false
            }
        }
        val signalActionsRestored = objectiveCHandlers.isNotEmpty() || uninstallCrashSignalActions()

        hookRestored && objectiveCHandlerRestored && signalActionsRestored
    }
}
