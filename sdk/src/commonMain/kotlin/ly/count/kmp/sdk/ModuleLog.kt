// The SDK's logger. Each line goes to the platform console when console logging is enabled, to the
// developer's log listener when one is set, and to the flow of log messages for its collectors.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.concurrent.Volatile

/**
 * The SDK's logger. Every Countly instance owns one, so console output and listeners follow that
 * instance's configuration.
 */
public class ModuleLog {
    /** Receives every line the SDK logs. */
    public fun interface LogCallback {
        /** Called for each logged line, with its text and level. */
        public fun LogHappened(logMessage: String, logLevel: LogLevel)
    }

    /** How severe a log line is, from the most detailed to the most severe. */
    public enum class LogLevel { Verbose, Debug, Info, Warning, Error }

    @Volatile
    internal var logListener: LogCallback? = null

    @Volatile
    private var consoleLoggingEnabled: Boolean = false

    @Volatile
    internal var tag: String = "Countly"

    private val messageFlow = MutableSharedFlow<LogMessage>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Every line the SDK logs, for as long as it is collected. */
    internal val messages: SharedFlow<LogMessage> = messageFlow.asSharedFlow()

    private val pendingLogCodesLock = SynchronizedObject()

    /** Receives warnings, errors and log codes once the health check exists. */
    @Volatile
    private var healthTracker: HealthTracker? = null

    /** Health check log codes recorded before the health check exists, with how often each was recorded. */
    private val pendingLogCodeCounts = LinkedHashMap<String, Int>()

    /** Warnings logged before the health check exists. */
    private var pendingWarnings = 0

    /** Errors logged before the health check exists. */
    private var pendingErrors = 0

    internal fun SetListener(logListener: LogCallback?) {
        this.logListener = logListener
    }

    internal fun setLoggingEnabled(loggingEnabled: Boolean) {
        consoleLoggingEnabled = loggingEnabled
    }

    /** Logs [msg] at [LogLevel.Verbose]. */
    public fun v(msg: String) {
        if (!logEnabled()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Verbose, msg, null)
        informListener(msg, null, LogLevel.Verbose)
    }

    /** Logs [msg] at [LogLevel.Debug]. */
    public fun d(msg: String) {
        if (!logEnabled()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Debug, msg, null)
        informListener(msg, null, LogLevel.Debug)
    }

    /** Logs [msg] at [LogLevel.Info]. */
    public fun i(msg: String) {
        if (!logEnabled()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Info, msg, null)
        informListener(msg, null, LogLevel.Info)
    }

    /**
     * Logs [msg] at [LogLevel.Warning] and counts it for the health check, also when nothing receives
     * log lines. The throwable [t] is accepted but not written.
     */
    public fun w(msg: String, t: Throwable? = null) {
        trackWarning()
        if (!logEnabled()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Warning, msg, null)
        informListener(msg, null, LogLevel.Warning)
    }

    /**
     * Logs [msg] at [LogLevel.Error], followed by the stack trace of [t] when there is one, and counts
     * it for the health check, also when nothing receives log lines.
     */
    public fun e(msg: String, t: Throwable? = null) {
        trackError()
        if (!logEnabled()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Error, msg, t)
        informListener(msg, t, LogLevel.Error)
    }

    /**
     * True when anything receives log lines: console logging, a log listener, or a collector of the
     * SDK's log messages. Use it to skip building expensive log text that nobody would see.
     */
    public fun logEnabled(): Boolean =
        logListener != null || consoleLoggingEnabled || messageFlow.subscriptionCount.value > 0

    /**
     * Records that the condition behind a health check log code happened [count] times. A code
     * recorded before the health check exists, for example by a call made before init or by init
     * itself, is kept and handed over by [setHealthChecker].
     */
    internal fun trackLogCode(code: String, count: Int = 1) {
        trackerOrHold { pendingLogCodeCounts[code] = (pendingLogCodeCounts[code] ?: 0) + count }?.recordLogCode(code, count)
    }

    private fun trackWarning() {
        trackerOrHold { pendingWarnings++ }?.logWarning()
    }

    private fun trackError() {
        trackerOrHold { pendingErrors++ }?.logError()
    }

    /** Returns the health tracker, or runs [hold] to keep a count for it when there is none yet. */
    private inline fun trackerOrHold(hold: () -> Unit): HealthTracker? = synchronized(pendingLogCodesLock) {
        healthTracker.also { if (it == null) hold() }
    }

    /** The log codes recorded and not yet taken by the health check, with how often each was recorded. */
    internal fun pendingLogCodes(): Map<String, Int> = synchronized(pendingLogCodesLock) { pendingLogCodeCounts.toMap() }

    /**
     * Sends warnings, errors and log codes to [healthTracker] from now on, and hands it those counted
     * before. With null, counts are kept again until a tracker is set.
     */
    internal fun setHealthChecker(healthTracker: HealthTracker?) {
        var warnings = 0
        var errors = 0
        var codes = emptyMap<String, Int>()
        synchronized(pendingLogCodesLock) {
            this.healthTracker = healthTracker
            if (healthTracker != null) {
                warnings = pendingWarnings
                errors = pendingErrors
                codes = pendingLogCodeCounts.toMap()
                pendingWarnings = 0
                pendingErrors = 0
                pendingLogCodeCounts.clear()
            }
        }
        v("[ModuleLog] Setting healthTracker W:$warnings E:$errors")
        if (healthTracker == null) {
            return
        }
        repeat(errors) { healthTracker.logError() }
        repeat(warnings) { healthTracker.logWarning() }
        for ((code, count) in codes) {
            healthTracker.recordLogCode(code, count)
        }
    }

    private fun informListener(msg: String, t: Throwable?, level: LogLevel) {
        try {
            val line = if (t == null) msg else msg + t.stackTraceToString()
            messageFlow.tryEmit(LogMessage(level, line))
            logListener?.LogHappened(line, level)
        } catch (ex: Exception) {
            PlatformLog.write(tag, LogLevel.Error, "[ModuleLog] Failed to inform listener [$ex]", null)
        }
    }
}
