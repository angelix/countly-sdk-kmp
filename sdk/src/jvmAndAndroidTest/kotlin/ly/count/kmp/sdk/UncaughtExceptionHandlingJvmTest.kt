// Tests for the handler of uncaught exceptions on the JVM and Android. The handler records an uncaught exception as a
// fatal crash, written to storage before the handler that was in place before it gets the exception, and no failure of
// its own stops that hand-over; with no handler before it, the exception gets the JVM's own report. Without the crashes
// consent, crash reporting or automatic crash reporting, it only hands exceptions on. Halt takes the handler out of
// the chain where it can. Recording all threads adds the other threads' stack traces. Ported from the uncaught
// exception cases of the Countly Android SDK's ModuleCrashTests, ModuleConfigurationTests and MultiInstanceTests. Like
// those, the tests call the handler directly rather than crash the test process.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class UncaughtExceptionHandlingJvmTest {
    private val originalHandler: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()

    @AfterTest
    fun restoreTheDefaultHandler() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler)
    }

    /** A config on [storage] that enables the reporting of uncaught exceptions. */
    private fun TestScope.crashConfig(storage: KeyValueStorage = InMemoryKeyValueStorage()): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.storageOverride = storage
        config.crashes.enableCrashReporting()
        return config
    }

    /** The handler of uncaught exceptions in place now. */
    private fun currentHandler(): Thread.UncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()!!

    /**
     * An uncaught exception is recorded as a fatal crash and written to storage, with the count of automatic crashes
     * the next start reports, before the previous handler, which is what ends the process, gets the exception. The
     * crash is not swallowed: the previous handler gets it.
     */
    @Test
    fun fatalCrash_isPersistedBeforeDelegatingToPreviousHandler() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        var delegated: Throwable? = null
        var persistedAtDelegation: CountlyStore? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            delegated = throwable
            persistedAtDelegation = CountlyStore(storage.persisted(), ModuleLog())
        }
        val countly = Countly().init(crashConfig(storage))

        try {
            val exception = Exception("Fatal message")
            currentHandler().uncaughtException(Thread.currentThread(), exception)

            assertSame(exception, delegated)
            val persisted = persistedAtDelegation!!
            assertTrue(persisted.getRequests().single().contains("&crash="))
            assertEquals(1, persisted.takeAutomaticCrashCount())
            ModuleCrashTests.validateCrash(countly, ModuleCrashTests.extractStackTrace(exception), "", true, emptyMap(), 0, emptyMap(), emptyList())

            //the health check counts nothing more once an uncaught exception was recorded
            countly.crashes().addCrashBreadcrumb("after the crash")
            assertEquals(0, TestUtils.usage(countly, "crashes", "log"))
        } finally {
            countly.halt()
        }
    }

    /**
     * Once the crashes consent is taken back, the handler stays in place but records nothing, not even the count of
     * automatic crashes: it only hands exceptions on.
     */
    @Test
    fun crashesConsentRemoved_theHandlerOnlyHandsExceptionsOn() = runCountlyTest {
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> delegated = throwable }
        val config = crashConfig().setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.crashes))
        val countly = Countly().init(config)

        try {
            assertTrue(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
            countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.crashes))

            val exception = Exception("Fatal message")
            currentHandler().uncaughtException(Thread.currentThread(), exception)

            assertSame(exception, delegated)
            assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
            assertEquals(0, countly.countlyStore!!.takeAutomaticCrashCount())
        } finally {
            countly.halt()
        }
    }

    /**
     * Once the server turns automatic crash reporting off, the handler stays in place but records nothing: it only hands
     * exceptions on.
     */
    @Test
    fun automaticCrashReportingTurnedOffByTheServer_theHandlerOnlyHandsExceptionsOn() = runCountlyTest {
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> delegated = throwable }
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().automaticCrashReporting(false).build())
        val config = TestUtils.createBaseConfig(testScheduler, server)
        config.crashes.enableCrashReporting()
        val countly = Countly().init(config)

        try {
            assertTrue(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
            runCurrent()
            assertFalse(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())

            val exception = Exception("Fatal message")
            currentHandler().uncaughtException(Thread.currentThread(), exception)

            assertSame(exception, delegated)
            assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        } finally {
            countly.halt()
        }
    }

    /** Once the server turns crash reporting off, as for recorded exceptions, the handler only hands exceptions on. */
    @Test
    fun crashReportingTurnedOffByTheServer_theHandlerOnlyHandsExceptionsOn() = runCountlyTest {
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> delegated = throwable }
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().crashReporting(false).build())
        val config = TestUtils.createBaseConfig(testScheduler, server)
        config.crashes.enableCrashReporting()
        val countly = Countly().init(config)

        try {
            assertTrue(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
            runCurrent()
            assertFalse(countly.moduleConfiguration!!.getCrashReportingEnabled())

            val exception = Exception("Fatal message")
            currentHandler().uncaughtException(Thread.currentThread(), exception)

            assertSame(exception, delegated)
            assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        } finally {
            countly.halt()
        }
    }

    /**
     * With no handler in place before the instance's, an uncaught exception, once recorded, still gets the report the
     * JVM itself prints on the standard error stream, as it would without the SDK.
     */
    @Test
    fun withoutAPreviousHandler_theExceptionIsPrintedAsTheJvmPrintsIt() = runCountlyTest {
        Thread.setDefaultUncaughtExceptionHandler(null)
        val countly = Countly().init(crashConfig())
        val standardError = System.err
        val printed = ByteArrayOutputStream()

        try {
            val exception = Exception("Fatal message")
            System.setErr(PrintStream(printed, true))
            currentHandler().uncaughtException(Thread.currentThread(), exception)
            System.setErr(standardError)

            assertEquals("Exception in thread \"${Thread.currentThread().name}\" " + exception.stackTraceToString(), printed.toString())
            assertEquals(1, TestUtils.getCurrentRQ(countly, "crash=").size)
        } finally {
            System.setErr(standardError)
            countly.halt()
        }
    }

    /**
     * While the settings turn crash reporting off, no handler is put in place, even when the config asks for one: an
     * exception a thread does not catch goes to the app's own handler, once, and no crash is recorded.
     */
    @Test
    fun crashReporting_UnhandledCrashesWhenDisabled() = runCountlyTest {
        val unhandledException = RuntimeException("Simulated unhandled exception")
        val threadThrows = Thread { throw unhandledException }
        val received = mutableListOf<Pair<Thread, Throwable>>()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable -> synchronized(received) { received.add(thread to throwable) } }
        val config = crashConfig().setSDKBehaviorSettings(ServerConfigBuilder().tracking(true).networking(true).crashReporting(false).build())
        val countly = Countly().init(config)

        try {
            assertTrue(countly.moduleConfiguration!!.getNetworkingEnabled())
            assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
            assertFalse(countly.moduleConfiguration!!.getCrashReportingEnabled())

            threadThrows.start()
            threadThrows.join()

            assertEquals(listOf<Pair<Thread, Throwable>>(threadThrows to unhandledException), synchronized(received) { received.toList() })
            countly.crashes().recordHandledException(Exception())
            assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        } finally {
            countly.halt()
        }
    }

    /** Halt puts back the handler that was in place before the instance's, when the instance's is still the current one. */
    @Test
    fun halt_restoresThePreviousHandler() = runCountlyTest {
        val previous = Thread.UncaughtExceptionHandler { _, _ -> }
        Thread.setDefaultUncaughtExceptionHandler(previous)
        val countly = Countly().init(crashConfig())

        try {
            assertNotSame(previous, Thread.getDefaultUncaughtExceptionHandler())
        } finally {
            countly.halt()
        }

        assertSame(previous, Thread.getDefaultUncaughtExceptionHandler())
    }

    /**
     * Once the app puts its own handler on top, the instance's handler can not be taken out of the middle of the chain.
     * Halt leaves the app's handler in place, and the instance's handler stops recording but still hands exceptions on.
     */
    @Test
    fun haltingInstance_keepsAForeignCrashHandlerAndStopsRecording() = runCountlyTest {
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> delegated = throwable }
        val countly = Countly().init(crashConfig())
        val moduleCrash = countly.moduleCrash!!
        assertTrue(moduleCrash.unhandledCrashHandlerInstalled)
        val countlyHandler = currentHandler()
        val foreign = Thread.UncaughtExceptionHandler { thread, throwable -> countlyHandler.uncaughtException(thread, throwable) }
        Thread.setDefaultUncaughtExceptionHandler(foreign)

        countly.halt()

        assertSame(foreign, Thread.getDefaultUncaughtExceptionHandler())
        assertFalse(moduleCrash.unhandledCrashHandlerInstalled)
        //halt drops the instance's log listener, so the one that would see a recording comes after it
        val log = LogRecorder()
        countly.L.SetListener(log)
        val exception = Exception("after halt")
        foreign.uncaughtException(Thread.currentThread(), exception)
        assertSame(exception, delegated)
        assertFalse(log.has(ModuleLog.LogLevel.Debug, "[ModuleCrash] Uncaught crash handler triggered"))
    }

    /**
     * A crash filter that throws while an uncaught exception is recorded does not stop the hand-over to the previous
     * handler: the failure is logged as an error and the exception goes on down the chain.
     */
    @Test
    fun throwingCrashFilter_doesNotSwallowDownstreamHandlers() = runCountlyTest {
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> delegated = throwable }
        val log = LogRecorder()
        val config = crashConfig().setLogListener(log)
        config.crashes.setGlobalCrashFilterCallback { throw IllegalStateException("filter deliberately failing") }
        val countly = Countly().init(config)

        try {
            val exception = RuntimeException("boom")
            currentHandler().uncaughtException(Thread.currentThread(), exception)

            assertSame(exception, delegated)
            assertEquals(
                listOf("[ModuleCrash] uncaughtException, failed to record the crash, delegating anyway [java.lang.IllegalStateException: filter deliberately failing]"),
                log.messages(ModuleLog.LogLevel.Error),
            )
            assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        } finally {
            countly.halt()
        }
    }

    /**
     * Recording all threads adds a section for each thread after the crash's own stack trace, up to the thread count
     * limit, each with no more frames than the lines-per-thread limit.
     */
    @Test
    fun recordAllThreads_addsTheStackTracesOfTheOtherThreads() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.crashes.enableRecordAllThreadsWithCrash()
        config.sdkInternalLimits.setMaxStackTraceLinesPerThread(2)
        val countly = Countly().init(config)
        countly.sdkInternalLimits.maxStackTraceThreadCount = 2
        val exception = exceptionWithAShortStackTrace()

        countly.crashes().recordHandledException(exception)

        val error = ModuleCrashTests.crashOf(countly).getString("_error")
        val ownTrace = ModuleCrashTests.extractStackTrace(exception)
        assertTrue(error.startsWith("$ownTrace\n\nThread "), error)
        val threads = error.removePrefix("$ownTrace\n").split("\nThread ").drop(1)
        assertEquals(2, threads.size, error)
        for (thread in threads) {
            assertTrue(thread.trimEnd('\n').split("\n").size in 1..3, "a thread's name and at most two frames: $thread")
        }
        countly.halt()
    }

    /** An exception made on a thread of its own, so its stack trace stays far below the length a crash report keeps. */
    private fun exceptionWithAShortStackTrace(): Exception {
        var exception: Exception? = null
        val thread = Thread { exception = Exception("Some message") }
        thread.start()
        thread.join()
        return exception!!
    }
}
