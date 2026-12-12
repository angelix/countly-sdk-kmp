// The signals that end an iOS app, as crash reporting catches them, following the Countly iOS SDK: a handler takes the
// place of each signal's action, records the signal as a fatal crash with the stack of the thread it came to, and hands
// the signal to the action it replaced, so the app ends the way it would have. The handler is Kotlin code that runs
// where only a few system calls are safe, as the iOS SDK's is Objective-C code there: a signal that comes while its
// thread is in the allocator can leave the handler waiting for what that thread holds. A stack that has run out has no
// room for the handler, and a debugger takes a signal before the app does.
@file:OptIn(ExperimentalForeignApi::class)

package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.CArrayPointer
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.toLong
import kotlinx.cinterop.value
import platform.darwin.backtrace
import platform.darwin.backtrace_symbols
import platform.posix.NSIG
import platform.posix.SA_NODEFER
import platform.posix.SA_SIGINFO
import platform.posix.SIGABRT
import platform.posix.SIGBUS
import platform.posix.SIGFPE
import platform.posix.SIGILL
import platform.posix.SIGPIPE
import platform.posix.SIGSEGV
import platform.posix.SIGTRAP
import platform.posix.SIG_BLOCK
import platform.posix.SIG_DFL
import platform.posix.SIG_IGN
import platform.posix.free
import platform.posix.memset
import platform.posix.pthread_self
import platform.posix.pthread_sigmask
import platform.posix.raise
import platform.posix.sigaction
import platform.posix.usleep

/** The signals crash reporting catches: the ones the iOS SDK catches. */
private val crashSignals = intArrayOf(SIGABRT, SIGILL, SIGSEGV, SIGFPE, SIGBUS, SIGPIPE, SIGTRAP)

/** The most stack frames the crash report of a signal carries, as in the iOS SDK. */
private const val MAX_STACK_FRAMES = 128

/** How long a signal's thread sleeps between two looks at whether another thread's crash is recorded. */
private const val RECORDING_POLL_MICROSECONDS = 10_000u

/**
 * How many times a signal's thread looks at whether another thread's crash is recorded before it goes on without the
 * report: three seconds of looks. The other thread may be waiting for what this one holds.
 */
private const val RECORDING_WAIT_POLLS = 300

private val crashSignalHandler: CPointer<CFunction<(Int) -> Unit>> = staticCFunction(::onCrashSignal)

/** Held while the actions of signals are read and replaced, and while what is kept of them changes. */
private val signalActionsLock = SynchronizedObject()

/** The action each signal had before [crashSignalHandler] took its place, by the signal's number. */
private val replacedActions: CArrayPointer<sigaction> = nativeHeap.allocArray(NSIG)

/**
 * Whether [replacedActions] keeps the action of each signal. It does from the moment the SDK's handler takes the
 * action's place until the action is put back, so also while another handler sits on top of the SDK's and hands
 * signals on to it.
 */
private val hasReplacedAction = BooleanArray(NSIG)

/** The thread that records the crash that ends the app; 0 while there is no such crash. */
private val crashRecordingThread = atomic(0L)

/** Whether the crash that ends the app is recorded. */
private val crashRecorded = atomic(false)

/** The name of [signal] as a crash report writes it. */
internal fun crashSignalName(signal: Int): String = when (signal) {
    SIGABRT -> "SIGABRT"
    SIGILL -> "SIGILL"
    SIGSEGV -> "SIGSEGV"
    SIGFPE -> "SIGFPE"
    SIGBUS -> "SIGBUS"
    SIGPIPE -> "SIGPIPE"
    SIGTRAP -> "SIGTRAP"
    else -> "SIG$signal"
}

/**
 * Marks that this thread records the crash that ends the app: an exception nothing caught, or a signal. The signal that
 * follows such a crash, as the one `abort()` sends after an uncaught exception, is then not recorded as another crash.
 * False when a crash was marked before, and then [endAutomaticCrashReport] is not this caller's to call.
 */
internal fun beginAutomaticCrashReport(): Boolean = crashRecordingThread.compareAndSet(0L, pthread_self().toLong())

/** Marks that the crash [beginAutomaticCrashReport] marked is recorded, which the signals of other threads wait for. */
internal fun endAutomaticCrashReport() {
    crashRecorded.value = true
}

/**
 * Puts the SDK's handler in place of the action of every crash signal, keeping the action it replaces. A signal the app
 * ignores stays ignored. A broken pipe the app handles is left to the app: it is often survived, and only the app's
 * handler knows whether it is. A signal whose handler was put on top of the SDK's is left as it is too: that handler
 * hands signals on to the SDK's, and the SDK's on top of it would make a loop.
 */
internal fun installCrashSignalActions() {
    synchronized(signalActionsLock) {
        //the marks of a crash belong to the handlers before, as in the iOS SDK
        crashRecordingThread.value = 0L
        crashRecorded.value = false

        memScoped {
            val current = alloc<sigaction>()
            val action = alloc<sigaction>()
            memset(action.ptr, 0, sizeOf<sigaction>().convert())
            action.__sigaction_u.__sa_handler = crashSignalHandler
            action.sa_mask = 0u
            //a fault inside the handler comes to the handler again, which ends the process: held back, as a signal is
            //while its handler runs, the system would run the fault again without end
            action.sa_flags = SA_NODEFER

            for (signal in crashSignals) {
                if (sigaction(signal, null, current.ptr) != 0 || isCrashSignalAction(current)) {
                    continue
                }
                if (!current.takesSignalInformation && current.handler == SIG_IGN) {
                    continue
                }

                val isDefault = !current.takesSignalInformation && current.handler == SIG_DFL
                if (signal == SIGPIPE && !isDefault) {
                    continue
                }
                if (hasReplacedAction[signal] && !isDefault && !isSameAction(current, replacedActions[signal])) {
                    continue
                }

                if (sigaction(signal, action.ptr, replacedActions[signal].ptr) == 0) {
                    hasReplacedAction[signal] = true
                }
            }
        }
    }
}

/**
 * Puts back the actions the SDK's handler replaced, where the SDK's is still the signal's action, and keeps those no
 * more. Where another handler was put on top, the SDK's stays under it with its replaced action kept. Returns false
 * when the SDK's handler stays under another one for any signal.
 */
internal fun uninstallCrashSignalActions(): Boolean = synchronized(signalActionsLock) {
    memScoped {
        val current = alloc<sigaction>()
        for (signal in crashSignals) {
            if (hasReplacedAction[signal] && sigaction(signal, null, current.ptr) == 0 && isCrashSignalAction(current)) {
                sigaction(signal, replacedActions[signal].ptr, null)
                hasReplacedAction[signal] = false
            }
        }
    }

    crashSignals.none { hasReplacedAction[it] }
}

private val sigaction.takesSignalInformation: Boolean get() = sa_flags and SA_SIGINFO != 0

private val sigaction.handler: CPointer<CFunction<(Int) -> Unit>>? get() = __sigaction_u.__sa_handler

/** Whether [action] runs the SDK's handler. */
private fun isCrashSignalAction(action: sigaction): Boolean = !action.takesSignalInformation && action.handler == crashSignalHandler

/** Whether two actions run the same handler. */
private fun isSameAction(action: sigaction, other: sigaction): Boolean =
    action.takesSignalInformation == other.takesSignalInformation && action.handler == other.handler

/**
 * The SDK's handler of crash signals. The first crash that ends the app is recorded once: a signal by every installed
 * handler of uncaught exceptions, as a fatal crash named after it. A signal that comes after a recorded crash, as the
 * one `abort()` sends after an uncaught exception, is not recorded, and one that comes on another thread while the
 * crash is being recorded waits until it is, a few seconds at most. Either way the catching of signals ends, and the
 * signal goes to the action it had before the SDK's, which is its action again once the handler returns.
 */
private fun onCrashSignal(signal: Int) {
    if (beginAutomaticCrashReport()) {
        recordWithInstalledHandlers(ObjectiveCException("Fatal Signal", "App terminated by ${crashSignalName(signal)}", signalStackTrace()))
        endAutomaticCrashReport()
    } else if (crashRecordingThread.value == pthread_self().toLong() && !crashRecorded.value) {
        //the recording of the crash brought this signal to its own thread: nothing is left to do but to end
        platform.posix.signal(signal, SIG_DFL)
        raise(signal)
        return
    } else {
        //another thread records the crash that ends the app, and its report is written before this signal ends the
        //process, unless that takes too long
        var polls = 0
        while (!crashRecorded.value && polls < RECORDING_WAIT_POLLS) {
            usleep(RECORDING_POLL_MICROSECONDS)
            polls++
        }
    }

    synchronized(signalActionsLock) {
        //this signal's action first: it is put back whatever sits on top of the SDK's handler
        restoreReplacedAction(signal)
        uninstallCrashSignalActions()
    }
    //reaches the action put back once this handler returns: until then the signal is held back
    holdBack(signal)
    raise(signal)
}

/** Holds [signal] back on this thread until the handler that runs returns, when the system lets it through again. */
private fun holdBack(signal: Int) {
    memScoped {
        val signals = alloc<UIntVar>()
        signals.value = 1u shl (signal - 1)
        pthread_sigmask(SIG_BLOCK, signals.ptr, null)
    }
}

/**
 * Makes the action [signal] had before the SDK's handler its action again, and keeps it no more. When none is kept,
 * the signal of another thread put the actions back already, and the action that is there stays: it may be another
 * crash reporter at work on that signal. The default action, which ends the app, takes the place of an action that
 * would bring the signal to the SDK's handler without end: the SDK's handler itself, and a handler put on top since
 * the actions were put back, which hands signals on to the SDK's.
 */
private fun restoreReplacedAction(signal: Int) {
    if (hasReplacedAction[signal] && !isCrashSignalAction(replacedActions[signal])) {
        sigaction(signal, replacedActions[signal].ptr, null)
    } else if (hasReplacedAction[signal] || !isActionPutBack(signal)) {
        platform.posix.signal(signal, SIG_DFL)
    }
    hasReplacedAction[signal] = false
}

/** Whether the action of [signal] is the default one, or the one the SDK's handler replaced and put back. */
private fun isActionPutBack(signal: Int): Boolean = memScoped {
    val current = alloc<sigaction>()
    if (sigaction(signal, null, current.ptr) != 0 || isCrashSignalAction(current)) {
        return false
    }
    val isDefault = !current.takesSignalInformation && current.handler == SIG_DFL
    isDefault || isSameAction(current, replacedActions[signal])
}

/**
 * The stack of this thread from where the signal came to it: the lines from the system's signal trampoline on, which
 * the frames of the handler come before. All the lines when the trampoline is not among them.
 */
private fun signalStackTrace(): List<String> = memScoped {
    val frames = allocArray<COpaquePointerVar>(MAX_STACK_FRAMES)
    val frameCount = backtrace(frames, MAX_STACK_FRAMES)
    val symbols = backtrace_symbols(frames, frameCount) ?: return emptyList()
    val lines = (0 until frameCount).mapNotNull { symbols[it]?.toKString() }
    free(symbols)

    val trampoline = lines.indexOfFirst { "_sigtramp" in it }
    if (trampoline >= 0) lines.drop(trampoline) else lines
}
