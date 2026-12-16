// Key-value storage that lives only in memory, for tests that need storage but not persistence. It
// counts flushes so tests can check when a caller asked for its writes to reach storage, and keeps what
// the last flush wrote, as a platform store that writes on flush would hold it after the process ends.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

internal class InMemoryKeyValueStorage : KeyValueStorage {
    private val lock = SynchronizedObject()
    private val values = LinkedHashMap<String, String>()
    private var flushes = 0
    private val flushedValues = LinkedHashMap<String, String>()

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

    override fun flush(): Boolean {
        synchronized(lock) {
            flushes++
            flushedValues.clear()
            flushedValues.putAll(values)
        }
        return true
    }

    /** A storage holding the values of the last [flush]: what a process started after this one ended would read. */
    fun persisted(): InMemoryKeyValueStorage {
        val persisted = InMemoryKeyValueStorage()
        synchronized(lock) { persisted.values.putAll(flushedValues) }
        return persisted
    }
}
