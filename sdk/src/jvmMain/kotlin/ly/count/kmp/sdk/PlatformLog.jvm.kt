// Writes the SDK's log lines to standard output, and warnings and errors to standard error.
package ly.count.kmp.sdk

internal actual object PlatformLog {
    actual fun write(tag: String, level: ModuleLog.LogLevel, message: String, throwable: Throwable?) {
        val stream = if (level >= ModuleLog.LogLevel.Warning) System.err else System.out
        stream.println(consoleLine(tag, level, message))
        throwable?.printStackTrace(stream)
    }
}
