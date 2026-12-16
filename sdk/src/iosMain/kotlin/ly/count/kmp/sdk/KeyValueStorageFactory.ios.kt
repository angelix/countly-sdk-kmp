// On iOS each SDK instance stores its state in its own NSUserDefaults suite, except its request queue, which can grow
// past the 4 MB NSUserDefaults holds on devices: that is kept in a file in the app's Application Support directory, in a
// directory named after the suite, as the Countly iOS SDK keeps its queue in a file. The SDK opens one file object per
// file in a process, as NSUserDefaults shares a suite, so the storages over one suite share one queue.
package ly.count.kmp.sdk

import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/** The NSUserDefaults suite of the default instance; other instances add ".<namespace>". */
internal const val USER_DEFAULTS_SUITE = "ly.count.kmp.sdk"

private val openValueFilesLock = SynchronizedObject()

/** The value files opened in this process, by path. */
private val openValueFiles = HashMap<String, ValueFile>()

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage {
    val suiteName = storageLocation(context, namespace, appKey)
    val requestQueuePath = applicationSupportDirectory() + "/" + suiteName + "/request_queue"
    val requestQueue = synchronized(openValueFilesLock) { openValueFiles.getOrPut(requestQueuePath) { ValueFile(requestQueuePath, L, CountlyStore::joinedRequestQueues) } }
    return StorageWithValueFiles(
        userDefaultsStorage(suiteName),
        mapOf(CountlyStore.REQUEST_PREFERENCE to requestQueue),
    )
}

/** The storage kept in the NSUserDefaults suite [suiteName]. */
internal fun userDefaultsStorage(suiteName: String): KeyValueStorage {
    val defaults = NSUserDefaults(suiteName = suiteName)
    return PlatformKeyValueStorage(NSUserDefaultsSettings(defaults)) { defaults.synchronize() }
}

/** The name of the storage's NSUserDefaults suite. */
internal actual fun storageLocation(context: PlatformContext, namespace: String, appKey: String): String =
    if (namespace.isEmpty()) USER_DEFAULTS_SUITE else "$USER_DEFAULTS_SUITE.$namespace"

private fun applicationSupportDirectory(): String =
    NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String

/** Keeps the value of each key of [files] in its file, and every other value in [others]. */
internal class StorageWithValueFiles(
    private val others: KeyValueStorage,
    private val files: Map<String, ValueFile>,
) : KeyValueStorage {
    override fun getString(key: String): String? {
        val file = files[key] ?: return others.getString(key)
        return file.get()
    }

    override fun putString(key: String, value: String) {
        val file = files[key]
        if (file == null) {
            others.putString(key, value)
        } else {
            file.set(value)
        }
    }

    override fun remove(key: String) {
        val file = files[key]
        if (file == null) {
            others.remove(key)
        } else {
            file.set(null)
        }
    }

    override fun contains(key: String): Boolean {
        val file = files[key] ?: return others.contains(key)
        return file.get() != null
    }

    override fun clear() {
        others.clear()
        files.values.forEach { it.set(null) }
    }

    override fun flush(): Boolean {
        val othersWritten = others.flush()
        //each file is written, also after one that could not be
        return files.values.map { it.write() }.all { it } && othersWritten
    }

    override fun holdsUnreadValue(key: String): Boolean = files[key]?.notReadYet() ?: false
}
