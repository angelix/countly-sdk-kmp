// Writes the SDK's log lines to logcat.
package ly.count.kmp.sdk

import android.util.Log

internal actual object PlatformLog {
    actual fun write(tag: String, level: ModuleLog.LogLevel, message: String, throwable: Throwable?) {
        when (level) {
            ModuleLog.LogLevel.Verbose -> Log.v(tag, message, throwable)
            ModuleLog.LogLevel.Debug -> Log.d(tag, message, throwable)
            ModuleLog.LogLevel.Info -> Log.i(tag, message, throwable)
            ModuleLog.LogLevel.Warning -> Log.w(tag, message, throwable)
            ModuleLog.LogLevel.Error -> Log.e(tag, message, throwable)
        }
    }
}
