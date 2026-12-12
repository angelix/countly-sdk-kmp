// Tests for the signals that end an iOS app: with crash reporting, the SDK's handler records one as a fatal crash and
// hands it to the action that was in place before, as the Countly iOS SDK does. The tests raise signals whose action
// before the SDK's is a handler of their own, which keeps the signal and lets the test process live. What a signal
// does once it reaches the system's default action, ending the process, is not run here.
@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)

package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.free
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import platform.darwin.backtrace
import platform.darwin.backtrace_symbols
import platform.Foundation.NSException
import platform.Foundation.NSGetUncaughtExceptionHandler
import platform.Foundation.NSSetUncaughtExceptionHandler
import platform.Foundation.NSUncaughtExceptionHandler
import platform.posix.NSIG
import platform.posix.SA_NODEFER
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
import platform.posix.SIG_UNBLOCK
import platform.posix.pthread_sigmask
import platform.posix.raise
import platform.posix.sigaction
import platform.posix.usleep
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ReportUnhandledExceptionHook
import kotlin.native.getUnhandledExceptionHook
import kotlin.native.setUnhandledExceptionHook
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The signals [keepingSignalHandler] received, in order. */
private val signalsKept = mutableListOf<Int>()

/** A signal handler that only keeps what it receives, so the process lives on. */
private val keepingSignalHandler: CPointer<CFunction<(Int) -> Unit>> = staticCFunction { signal: Int ->
    signalsKept += signal
}

/** The signals [handlerOnTop] received, in order. */
private val signalsKeptOnTop = mutableListOf<Int>()

/** The handler [handlerOnTop] hands each signal on to, when there is one: the one it took the place of. */
private var handlerUnderTheOneOnTop: CPointer<CFunction<(Int) -> Unit>>? = null

/**
 * Another signal handler that keeps what it receives, for a handler installed over the SDK's. It hands the signal on to
 * [handlerUnderTheOneOnTop], as a handler does that was installed over another.
 */
private val handlerOnTop: CPointer<CFunction<(Int) -> Unit>> = staticCFunction { signal: Int ->
    signalsKeptOnTop += signal
    handlerUnderTheOneOnTop?.invoke(signal)
}

/** How many signal trampolines the stack of [stackCountingHandler] held each time it ran. */
private val trampolinesSeen = mutableListOf<Int>()

/**
 * A signal handler that keeps how many signal trampolines its stack holds: one when the signal came to it by itself,
 * more when it was run from inside another signal's handler.
 */
private val stackCountingHandler: CPointer<CFunction<(Int) -> Unit>> = staticCFunction { _: Int ->
    memScoped {
        val frames = allocArray<COpaquePointerVar>(128)
        val frameCount = backtrace(frames, 128)
        val symbols = backtrace_symbols(frames, frameCount)
        trampolinesSeen += (0 until frameCount).count { symbols?.get(it)?.toKString()?.contains("_sigtramp") == true }
        platform.posix.free(symbols)
    }
}

/** Whether the crash filter that waits for [crashFilterMayReturn] was called. */
private val crashFilterEntered = atomic(false)

/** Whether the crash filter that holds a crash report up may return. */
private val crashFilterMayReturn = atomic(false)

/** An Objective-C handler of uncaught exceptions that does nothing, so the process lives on. */
private val quietObjectiveCHandler: CPointer<NSUncaughtExceptionHandler> = staticCFunction { _: NSException? -> }

class CrashSignalsIosTest {
    /** The signals crash reporting catches. */
    private val crashSignals = listOf(SIGABRT, SIGILL, SIGSEGV, SIGFPE, SIGBUS, SIGPIPE, SIGTRAP)

    /** The action of every signal as it was before the test. */
    private val actionsBefore = nativeHeap.allocArray<sigaction>(NSIG)

    private var hookBefore: ReportUnhandledExceptionHook? = null
    private var objectiveCHandlerBefore: CPointer<NSUncaughtExceptionHandler>? = null

    @BeforeTest
    fun saveTheActions() {
        for (signal in crashSignals) {
            sigaction(signal, null, actionsBefore[signal].ptr)
        }
        hookBefore = getUnhandledExceptionHook()
        objectiveCHandlerBefore = NSGetUncaughtExceptionHandler()
        signalsKept.clear()
        signalsKeptOnTop.clear()
        trampolinesSeen.clear()
        handlerUnderTheOneOnTop = null
        crashFilterEntered.value = false
        crashFilterMayReturn.value = false
    }

    @AfterTest
    fun restoreTheActions() {
        for (signal in crashSignals) {
            sigaction(signal, actionsBefore[signal].ptr, null)
        }
        nativeHeap.free(actionsBefore)
        setUnhandledExceptionHook(hookBefore)
        NSSetUncaughtExceptionHandler(objectiveCHandlerBefore)
        signalsKept.clear()
        signalsKeptOnTop.clear()
        handlerUnderTheOneOnTop = null
    }

    /** A config that enables the reporting of crashes nothing caught. */
    private fun TestScope.crashConfig(): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.crashes.enableCrashReporting()
        return config
    }

    /** The handler that is the action of [signal] now. */
    private fun handlerOf(signal: Int): CPointer<CFunction<(Int) -> Unit>>? = memScoped {
        val action = alloc<sigaction>()
        sigaction(signal, null, action.ptr)
        action.__sigaction_u.__sa_handler
    }

    /** Makes [handler] the action of [signal], as an app or another library does. */
    private fun setHandler(signal: Int, handler: CPointer<CFunction<(Int) -> Unit>>?) {
        memScoped {
            val action = alloc<sigaction>()
            action.__sigaction_u.__sa_handler = handler
            action.sa_mask = 0u
            action.sa_flags = 0
            sigaction(signal, action.ptr, null)
        }
    }

    /** The flags of the action of [signal] now. */
    private fun flagsOf(signal: Int): Int = memScoped {
        val action = alloc<sigaction>()
        sigaction(signal, null, action.ptr)
        action.sa_flags
    }

    /** Holds [signal] back on this thread, with [how] `SIG_BLOCK`, or lets it through again, with `SIG_UNBLOCK`. */
    private fun changeSignalMask(how: Int, signal: Int) {
        memScoped {
            val signals = alloc<UIntVar>()
            signals.value = 1u shl (signal - 1)
            pthread_sigmask(how, signals.ptr, null)
        }
    }

    /** Waits until [condition] holds, [seconds] at most. Whether it held in the end. */
    private fun waitFor(seconds: Int, condition: () -> Boolean): Boolean {
        repeat(seconds * 100) {
            if (condition()) {
                return true
            }
            usleep(10_000u)
        }
        return condition()
    }

    /** The handler of each crash signal now. */
    private fun handlers(): Map<Int, CPointer<CFunction<(Int) -> Unit>>?> = crashSignals.associateWith { handlerOf(it) }

    /** The crash reports in [countly]'s request queue, in order. */
    private fun crashReports(countly: Countly): List<JSONObject> =
        TestUtils.getCurrentRQ(countly).mapNotNull { it["crash"] }.map { JSONObject(it) }

    @Test
    fun signal_isRecordedAsAFatalCrash_andHandedToTheActionBefore() = runCountlyTest {
        setHandler(SIGSEGV, keepingSignalHandler)
        val countly = Countly().init(crashConfig())

        try {
            raise(SIGSEGV)

            val report = crashReports(countly).single()
            val lines = report.getString("_error").split("\n")
            assertEquals("Fatal Signal: App terminated by SIGSEGV", lines[0])
            assertTrue(lines[1].contains("_sigtramp"), "the trace starts where the signal arrived: [${lines[1]}]")
            assertTrue(lines.any { it.contains("raise") }, "the trace holds the frames under the signal: $lines")
            assertFalse(report.getBoolean("_nonfatal"))
            assertTrue(report.getJSONObject("_binary_images").has("test.kexe"))
            assertEquals(listOf(SIGSEGV), signalsKept)
        } finally {
            countly.halt()
        }
    }

    /** A signal ends crash reporting, as it ends the app: each action the SDK replaced is back for what comes after. */
    @Test
    fun afterARecordedSignal_theActionsTheSdkReplacedAreBack() = runCountlyTest {
        setHandler(SIGSEGV, keepingSignalHandler)
        val before = handlers()
        val countly = Countly().init(crashConfig())

        try {
            assertNotEquals(before, handlers())

            raise(SIGSEGV)

            assertEquals(before, handlers())
        } finally {
            countly.halt()
        }
    }

    @Test
    fun eachSignal_isRecordedByItsName() = runCountlyTest {
        val names = mapOf(SIGABRT to "SIGABRT", SIGILL to "SIGILL", SIGFPE to "SIGFPE", SIGBUS to "SIGBUS", SIGTRAP to "SIGTRAP")
        for ((signal, name) in names) {
            setHandler(signal, keepingSignalHandler)
            val countly = Countly().init(crashConfig())

            try {
                raise(signal)

                assertEquals("Fatal Signal: App terminated by $name", crashReports(countly).single().getString("_error").substringBefore('\n'))
            } finally {
                countly.halt()
            }
        }
        assertEquals(names.keys.toList(), signalsKept)
    }

    @Test
    fun crashSignalName_namesEachSignalCrashReportingCatches() {
        assertEquals(
            listOf("SIGABRT", "SIGILL", "SIGSEGV", "SIGFPE", "SIGBUS", "SIGPIPE", "SIGTRAP"),
            crashSignals.map { crashSignalName(it) },
        )
    }

    @Test
    fun signalTheAppIgnores_staysIgnored() = runCountlyTest {
        setHandler(SIGTRAP, SIG_IGN)
        val countly = Countly().init(crashConfig())

        try {
            assertEquals(SIG_IGN, handlerOf(SIGTRAP))

            raise(SIGTRAP)

            assertEquals(emptyList(), crashReports(countly))
        } finally {
            countly.halt()
        }
    }

    /** A broken pipe is often survived, and only the app's own handler knows whether it is. */
    @Test
    fun brokenPipeTheAppHandles_isLeftToTheApp() = runCountlyTest {
        setHandler(SIGPIPE, keepingSignalHandler)
        val countly = Countly().init(crashConfig())

        try {
            assertEquals(keepingSignalHandler, handlerOf(SIGPIPE))

            raise(SIGPIPE)

            assertEquals(listOf(SIGPIPE), signalsKept)
            assertEquals(emptyList(), crashReports(countly))
        } finally {
            countly.halt()
        }
    }

    @Test
    fun brokenPipeTheAppDoesNotHandle_isCaughtUntilHalt() = runCountlyTest {
        setHandler(SIGPIPE, SIG_DFL)
        val countly = Countly().init(crashConfig())

        assertNotEquals(SIG_DFL, handlerOf(SIGPIPE))

        countly.halt()

        assertEquals(SIG_DFL, handlerOf(SIGPIPE))
    }

    @Test
    fun halt_putsBackTheActionsTheSdkReplaced() = runCountlyTest {
        setHandler(SIGBUS, keepingSignalHandler)
        val before = handlers()
        val countly = Countly().init(crashConfig())

        assertNotEquals(keepingSignalHandler, handlerOf(SIGBUS))

        countly.halt()

        assertEquals(before, handlers())
    }

    /**
     * A handler installed over the SDK's hands signals on to it, so halt can not take the SDK's out from under it, and
     * the next init must not put the SDK's on top of it: the two would hand a signal to each other without end. The
     * SDK's handler stays where it is and reports to the instances there are.
     */
    @Test
    fun handlerInstalledOverTheSdks_staysThroughHaltAndTheNextInit() = runCountlyTest {
        setHandler(SIGBUS, keepingSignalHandler)
        val first = Countly().init(crashConfig())
        val sdkHandler = handlerOf(SIGBUS)!!
        setHandler(SIGBUS, handlerOnTop)

        first.halt()

        assertEquals(handlerOnTop, handlerOf(SIGBUS))

        val second = Countly().init(crashConfig())

        try {
            assertEquals(handlerOnTop, handlerOf(SIGBUS))

            //the handler on top hands the signal on to the one it replaced, the SDK's
            handlerUnderTheOneOnTop = sdkHandler
            raise(SIGBUS)

            assertEquals("Fatal Signal: App terminated by SIGBUS", crashReports(second).single().getString("_error").substringBefore('\n'))
            assertEquals(listOf(SIGBUS), signalsKept)
            assertEquals(listOf(SIGBUS), signalsKeptOnTop)
        } finally {
            second.halt()
        }
    }

    /** A Kotlin exception nothing caught ends the process with SIGABRT, which is the same crash and not another. */
    @Test
    fun signalAfterAnUncaughtKotlinException_isNotRecordedAgain() = runCountlyTest {
        setUnhandledExceptionHook { }
        setHandler(SIGABRT, keepingSignalHandler)
        val countly = Countly().init(crashConfig())

        try {
            getUnhandledExceptionHook()!!.invoke(IllegalStateException("A failure"))
            raise(SIGABRT)

            assertEquals(1, crashReports(countly).size)
            assertEquals(listOf(SIGABRT), signalsKept)
        } finally {
            countly.halt()
        }
    }

    /** An Objective-C exception nothing caught ends the process with SIGABRT too. */
    @Test
    fun signalAfterAnUncaughtObjectiveCException_isNotRecordedAgain() = runCountlyTest {
        NSSetUncaughtExceptionHandler(quietObjectiveCHandler)
        setHandler(SIGABRT, keepingSignalHandler)
        val countly = Countly().init(crashConfig())

        try {
            NSGetUncaughtExceptionHandler()!!.invoke(NSException(name = "NSRangeException", reason = "index out of range", userInfo = null))
            raise(SIGABRT)

            assertEquals(1, crashReports(countly).size)
            assertEquals(listOf(SIGABRT), signalsKept)
        } finally {
            countly.halt()
        }
    }

    @Test
    fun withoutCrashReporting_noActionIsReplaced() = runCountlyTest {
        val before = handlers()

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertEquals(before, handlers())
        countly.halt()
    }

    @Test
    fun signal_isRecordedByEveryInstanceWithCrashReporting_andHandedOnOnce() = runCountlyTest {
        setHandler(SIGFPE, keepingSignalHandler)
        val first = Countly().init(crashConfig())
        val second = Countly().init(crashConfig())

        try {
            raise(SIGFPE)

            for (countly in listOf(first, second)) {
                assertEquals("Fatal Signal: App terminated by SIGFPE", crashReports(countly).single().getString("_error").substringBefore('\n'))
            }
            assertEquals(listOf(SIGFPE), signalsKept)
        } finally {
            first.halt()
            second.halt()
        }
    }

    /**
     * A fault inside the SDK's handler has to come to the handler again, which then ends the process. The system holds
     * a signal back while its handler runs unless the action says otherwise, and runs a held-back fault again without
     * end.
     */
    @Test
    fun sdksAction_letsItsSignalThroughWhileItsHandlerRuns() = runCountlyTest {
        val before = handlers()
        val countly = Countly().init(crashConfig())

        try {
            val taken = crashSignals.filter { handlerOf(it) != before[it] }
            assertTrue(SIGSEGV in taken)
            for (signal in taken) {
                assertTrue(flagsOf(signal) and SA_NODEFER != 0, "${crashSignalName(signal)} is held back while the SDK's handler runs")
            }
        } finally {
            countly.halt()
        }
    }

    /** The action before gets the signal once the SDK's handler has returned, as it would without the SDK, not from inside it. */
    @Test
    fun signal_reachesTheActionBefore_afterTheSdksHandlerReturned() = runCountlyTest {
        setHandler(SIGSEGV, stackCountingHandler)
        val countly = Countly().init(crashConfig())

        try {
            raise(SIGSEGV)

            assertEquals(listOf(1), trampolinesSeen)
        } finally {
            countly.halt()
        }
    }

    /**
     * The signal of a second thread comes to the SDK's handler after the first thread's signal was recorded and the
     * actions were put back. It goes to the action that was put back, which may be another crash reporter at work on
     * the first signal, and does not take that action away.
     */
    @Test
    fun signalThatComesAgain_afterItsActionWasPutBack_leavesThatAction() = runCountlyTest {
        setHandler(SIGSEGV, keepingSignalHandler)
        val countly = Countly().init(crashConfig())
        val sdkHandler = handlerOf(SIGSEGV)!!

        try {
            raise(SIGSEGV)
            assertEquals(listOf(SIGSEGV), signalsKept)

            //held back, so that the signal the handler raises waits until the action was looked at
            changeSignalMask(SIG_BLOCK, SIGSEGV)
            try {
                sdkHandler(SIGSEGV)

                assertEquals(keepingSignalHandler, handlerOf(SIGSEGV))
            } finally {
                setHandler(SIGSEGV, keepingSignalHandler)
                changeSignalMask(SIG_UNBLOCK, SIGSEGV)
            }
            assertEquals(listOf(SIGSEGV, SIGSEGV), signalsKept)
            assertEquals(1, crashReports(countly).size)
        } finally {
            countly.halt()
        }
    }

    /**
     * A handler put on top after the SDK handed the signal over brings it to the SDK's handler again. The default
     * action then takes its place and ends the app: left in place, it would send the signal round without end.
     */
    @Test
    fun signalBroughtBackByAHandlerPutOnTopSince_meetsTheDefaultAction() = runCountlyTest {
        setHandler(SIGSEGV, keepingSignalHandler)
        val countly = Countly().init(crashConfig())
        val sdkHandler = handlerOf(SIGSEGV)!!

        try {
            raise(SIGSEGV)
            setHandler(SIGSEGV, handlerOnTop)

            //held back, so that the signal the handler raises does not end the test's process
            changeSignalMask(SIG_BLOCK, SIGSEGV)
            try {
                sdkHandler(SIGSEGV)

                assertEquals(SIG_DFL, handlerOf(SIGSEGV))
            } finally {
                setHandler(SIGSEGV, keepingSignalHandler)
                changeSignalMask(SIG_UNBLOCK, SIGSEGV)
            }
            assertEquals(listOf(SIGSEGV, SIGSEGV), signalsKept)
        } finally {
            countly.halt()
        }
    }

    /**
     * The signal of a second thread waits for the first thread's crash report, but not without end: the first thread
     * may be waiting for what the second one holds, and the app would hang where it would have ended. After a few
     * seconds the second thread's signal goes to the action before.
     */
    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun signalOfASecondThread_waitsOnlySoLongForTheFirstThreadsReport() = runCountlyTest {
        setHandler(SIGSEGV, keepingSignalHandler)
        val config = crashConfig()
        config.crashes.setGlobalCrashFilterCallback {
            crashFilterEntered.value = true
            while (!crashFilterMayReturn.value) {
                usleep(10_000u)
            }
            false
        }
        val countly = Countly().init(config)
        val firstThread = newSingleThreadContext("first crashing thread")
        val secondThread = newSingleThreadContext("second crashing thread")

        try {
            CoroutineScope(firstThread).launch { raise(SIGSEGV) }
            assertTrue(waitFor(5) { crashFilterEntered.value }, "the first thread's crash is being recorded")

            CoroutineScope(secondThread).launch { raise(SIGSEGV) }

            assertTrue(waitFor(8) { signalsKept.size == 1 }, "the second thread's signal went to the action before while the first thread's report hung")
        } finally {
            crashFilterMayReturn.value = true
            //both threads leave the SDK's handler before the test ends
            waitFor(8) { signalsKept.size == 2 }
            firstThread.close()
            secondThread.close()
            countly.halt()
        }
        assertEquals(listOf(SIGSEGV, SIGSEGV), signalsKept)
    }
}
