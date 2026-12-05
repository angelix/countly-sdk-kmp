// Performance counters: how long, in total, each timed piece of SDK work took. Benchmarks set a
// collector to measure the SDK and print the totals.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Adds up values per counter key. Values are seconds when they come from [TrackCounterTimeNs].
 * [warn] receives a warning for a negative value; by default it goes to the platform log.
 */
internal class PerformanceCounterCollector(
    private val warn: (String) -> Unit = { PlatformLog.write("Countly", ModuleLog.LogLevel.Warning, it, null) },
) {
    private val lock = SynchronizedObject()
    private val perfCounter = HashMap<String, Double>()

    fun Clear() {
        synchronized(lock) { perfCounter.clear() }
    }

    /** Adds [valueNs] nanoseconds, as seconds, to the counter [key]. */
    fun TrackCounterTimeNs(key: String, valueNs: Long) {
        TrackCounter(key, valueNs / 1_000_000_000.0)
    }

    /** Adds [value] to the counter [key]. A negative value is added too, with a warning. */
    fun TrackCounter(key: String, value: Double) {
        if (value < 0) {
            warn("Problem, we should only log positive values")
        }
        synchronized(lock) {
            perfCounter[key] = (perfCounter[key] ?: 0.0) + value
        }
    }

    /** Every counter as a "key - value" line, the value with six decimals, the lines sorted. */
    fun ReturnResults(): String {
        val entries = synchronized(lock) {
            perfCounter.map { (key, value) -> key + " - " + sixDecimals(value) + "\n" }
        }
        return entries.sorted().joinToString("")
    }

    /** [value] rounded to six decimals, all six written out. */
    private fun sixDecimals(value: Double): String {
        val millionths = (abs(value) * 1_000_000).roundToLong()
        val sign = if (value < 0 && millionths != 0L) "-" else ""
        return sign + (millionths / 1_000_000) + "." + (millionths % 1_000_000).toString().padStart(6, '0')
    }
}
