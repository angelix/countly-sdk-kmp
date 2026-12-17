// The iOS storage's copies of the values the SDK must know at any init: the device ID and its type. Before the first
// unlock after the device restarted, NSUserDefaults gives no value and does not say that it could not read them, so an
// init would generate a new device ID in place of the stored one. Each copy is in a file of its own that the app may
// read and write then.
package ly.count.kmp.sdk

/**
 * Keeps every value in [storage], and the value of each key of [copies] in its file too, which then counts. A value
 * [storage] holds without a copy gets one when it is read. While [storageIsReadable] is false a key without a copy gets
 * none: [storage] may hold a value for it that is not known yet, which the copy would replace for good.
 */
internal class StorageWithCopies(
    private val storage: KeyValueStorage,
    private val copies: Map<String, ValueFile>,
    private val storageIsReadable: () -> Boolean,
) : KeyValueStorage by storage {
    override fun getString(key: String): String? {
        val copy = copies[key] ?: return storage.getString(key)
        return copy.get() ?: storage.getString(key)?.also { copy.setAndWrite(it) }
    }

    override fun putString(key: String, value: String) {
        val copy = copies[key]
        if (copy != null && (copy.get() != null || storageIsReadable())) {
            copy.setAndWrite(value)
        }
        storage.putString(key, value)
    }

    override fun remove(key: String) {
        copies[key]?.setAndWrite(null)
        storage.remove(key)
    }

    override fun contains(key: String): Boolean = copies[key]?.get() != null || storage.contains(key)

    override fun clear() {
        copies.values.forEach { it.setAndWrite(null) }
        storage.clear()
    }

    /** Writes the copy at once: one written later than [storage] could be lost with the process, and an earlier copy count. */
    private fun ValueFile.setAndWrite(value: String?) {
        set(value)
        write()
    }
}
