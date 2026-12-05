// Records the lines the SDK logs, so a test can check what was logged and at which level. Installed as a
// log listener, on a ModuleLog or through CountlyConfig.setLogListener.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

internal class LogRecorder : ModuleLog.LogCallback {
    private val lock = SynchronizedObject()
    private val recorded = mutableListOf<Pair<ModuleLog.LogLevel, String>>()

    /** Every line logged so far, in order. */
    val lines: List<Pair<ModuleLog.LogLevel, String>>
        get() = synchronized(lock) { recorded.toList() }

    override fun LogHappened(logMessage: String, logLevel: ModuleLog.LogLevel) {
        synchronized(lock) { recorded += logLevel to logMessage }
    }

    /** True when [message] was logged at [level]. */
    fun has(level: ModuleLog.LogLevel, message: String): Boolean = (level to message) in lines

    /** The messages logged at [level], in order. */
    fun messages(level: ModuleLog.LogLevel): List<String> = lines.filter { it.first == level }.map { it.second }
}
