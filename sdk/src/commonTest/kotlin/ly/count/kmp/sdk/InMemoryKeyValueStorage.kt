// Key-value storage that lives only in memory, for tests that need storage but not persistence. It
// counts flushes so tests can check when a caller asked for its writes to reach storage.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

internal class InMemoryKeyValueStorage : KeyValueStorage {
    private val lock = SynchronizedObject()
    private val values = LinkedHashMap<String, String>()
    private var flushes = 0

    /** How many times [flush] was called. */
    val flushCount: Int get() = synchronized(lock) { flushes }

    override fun getString(key: String): String? = synchronized(lock) { values[key] }

    override fun putString(key: String, value: String) {
        synchronized(lock) { values[key] = value }
    }

    override fun remove(key: String) {
        synchronized(lock) { values.remove(key) }
    }

    override fun contains(key: String): Boolean = synchronized(lock) { values.containsKey(key) }

    override fun clear() {
        synchronized(lock) { values.clear() }
    }

    override fun flush() {
        synchronized(lock) { flushes++ }
    }
}
