// Writes the SDK's log lines to the unified log through NSLog.
package ly.count.kmp.sdk

import platform.Foundation.NSLog

internal actual object PlatformLog {
    actual fun write(tag: String, level: ModuleLog.LogLevel, message: String, throwable: Throwable?) {
        val line = consoleLine(tag, level, message)
        val text = if (throwable == null) line else line + "\n" + throwable.stackTraceToString()
        // The text is the format itself, with `%` escaped, so it never goes through C varargs.
        NSLog(text.replace("%", "%%"))
    }
}
