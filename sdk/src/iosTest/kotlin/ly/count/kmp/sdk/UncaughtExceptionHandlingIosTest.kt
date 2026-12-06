// Tests for the handling of uncaught exceptions on iOS. A Kotlin exception reaches the Kotlin/Native hook of unhandled
// exceptions, and an Objective-C exception reaches the Foundation handler of uncaught exceptions. Each records the
// exception as a fatal crash and then hands it to the hook or handler that was in place before. Halt puts that one
// back. The tests call the hook and the handler directly rather than crash the test process.
@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)

package ly.count.kmp.sdk

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.invoke
import kotlinx.cinterop.staticCFunction
import kotlinx.coroutines.test.TestScope
import platform.Foundation.NSException
import platform.Foundation.NSGetUncaughtExceptionHandler
import platform.Foundation.NSSetUncaughtExceptionHandler
import platform.Foundation.NSUncaughtExceptionHandler
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ReportUnhandledExceptionHook
import kotlin.native.getUnhandledExceptionHook
import kotlin.native.setUnhandledExceptionHook
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** The Objective-C exceptions [recordingObjectiveCHandler] received, in order. */
private val objectiveCExceptionsReceived = mutableListOf<NSException?>()

/** A Foundation handler of uncaught exceptions that only keeps what it receives. */
private val recordingObjectiveCHandler: CPointer<NSUncaughtExceptionHandler> = staticCFunction { exception: NSException? ->
    objectiveCExceptionsReceived.add(exception)
    Unit
}

class UncaughtExceptionHandlingIosTest {
    private var originalHook: ReportUnhandledExceptionHook? = null
    private var originalObjectiveCHandler: CPointer<NSUncaughtExceptionHandler>? = null

    @BeforeTest
    fun saveTheHandlers() {
        originalHook = getUnhandledExceptionHook()
        originalObjectiveCHandler = NSGetUncaughtExceptionHandler()
        objectiveCExceptionsReceived.clear()
    }

    @AfterTest
    fun restoreTheHandlers() {
        setUnhandledExceptionHook(originalHook)
        NSSetUncaughtExceptionHandler(originalObjectiveCHandler)
        objectiveCExceptionsReceived.clear()
    }

    /** A config that enables the reporting of uncaught exceptions. */
    private fun TestScope.crashConfig(): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.crashes.enableCrashReporting()
        return config
    }

    /**
     * A Kotlin exception nothing caught is recorded as a fatal crash, and then the hook that was in place before gets
     * it. Halt puts that hook back.
     */
    @Test
    fun kotlinException_isRecordedAndHandedToThePreviousHook() = runCountlyTest {
        val received = mutableListOf<Throwable>()
        val previousHook: ReportUnhandledExceptionHook = { received.add(it) }
        setUnhandledExceptionHook(previousHook)
        val countly = Countly().init(crashConfig())

        try {
            val exception = IllegalStateException("Fatal message")
            getUnhandledExceptionHook()!!.invoke(exception)

            assertEquals(listOf<Throwable>(exception), received)
            ModuleCrashTests.validateCrash(countly, ModuleCrashTests.extractStackTrace(exception), "", true, emptyMap(), 0, emptyMap(), emptyList())
        } finally {
            countly.halt()
        }

        assertSame(previousHook, getUnhandledExceptionHook())
    }

    /**
     * An Objective-C exception nothing caught is recorded as a fatal crash with its name, reason and call stack, and then
     * the handler that was in place before gets it. Halt puts that handler back.
     */
    @Test
    fun objectiveCException_isRecordedAndHandedToThePreviousHandler() = runCountlyTest {
        NSSetUncaughtExceptionHandler(recordingObjectiveCHandler)
        val countly = Countly().init(crashConfig())

        try {
            assertNotEquals(recordingObjectiveCHandler, NSGetUncaughtExceptionHandler())
            val exception = NSException(name = "NSInvalidArgumentException", reason = "test reason", userInfo = null)
            NSGetUncaughtExceptionHandler()!!.invoke(exception)

            assertEquals(listOf<NSException?>(exception), objectiveCExceptionsReceived)
            ModuleCrashTests.validateCrash(countly, "NSInvalidArgumentException: test reason", "", true, emptyMap(), 0, emptyMap(), emptyList())
        } finally {
            countly.halt()
        }

        assertEquals(recordingObjectiveCHandler, NSGetUncaughtExceptionHandler())
    }

    /**
     * Every instance with crash reporting records an Objective-C exception, which the previous handler then gets once.
     * The handler stays while an instance still has crash reporting, and once both instances halt, the previous handler
     * is back in place.
     */
    @Test
    fun objectiveCException_isRecordedByEveryInstanceAndHandedOnOnce() = runCountlyTest {
        NSSetUncaughtExceptionHandler(recordingObjectiveCHandler)
        val first = Countly().init(crashConfig())
        val second = Countly().init(crashConfig())

        try {
            val exception = NSException(name = "NSRangeException", reason = "index out of range", userInfo = null)
            NSGetUncaughtExceptionHandler()!!.invoke(exception)

            assertEquals(listOf<NSException?>(exception), objectiveCExceptionsReceived)
            ModuleCrashTests.validateCrash(first, "NSRangeException: index out of range", "", true, emptyMap(), 0, emptyMap(), emptyList())
            ModuleCrashTests.validateCrash(second, "NSRangeException: index out of range", "", true, emptyMap(), 0, emptyMap(), emptyList())

            second.halt()
            assertNotEquals(recordingObjectiveCHandler, NSGetUncaughtExceptionHandler(), "the first instance still records")
        } finally {
            if (second.isInitialized()) {
                second.halt()
            }
            first.halt()
        }

        assertEquals(recordingObjectiveCHandler, NSGetUncaughtExceptionHandler())
    }
}
