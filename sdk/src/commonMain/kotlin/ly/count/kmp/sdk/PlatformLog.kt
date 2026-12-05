// Writes the SDK's log lines to the platform console: logcat on Android, the unified log on iOS and
// standard output or error on the JVM. ModuleLog decides which lines are written.
package ly.count.kmp.sdk

internal expect object PlatformLog {
    /** Writes [message] at [level] under [tag], followed by the stack trace of [throwable] when there is one. */
    fun write(tag: String, level: ModuleLog.LogLevel, message: String, throwable: Throwable?)
}

/** The console text of a log line, in logcat's `I/Countly: message` form. */
internal fun consoleLine(tag: String, level: ModuleLog.LogLevel, message: String): String =
    "${level.name.first()}/$tag: $message"
