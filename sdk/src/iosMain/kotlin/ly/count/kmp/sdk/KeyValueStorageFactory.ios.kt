// On iOS each SDK instance stores its state in its own NSUserDefaults suite, except its request queue, which can grow
// past the 4 MB NSUserDefaults holds on devices: that is kept in a file in the app's Application Support directory, in a
// directory named after the suite, as the Countly iOS SDK keeps its queue in a file. The SDK opens one file object per
// file in a process, as NSUserDefaults shares a suite, so the storages over one suite share one queue. The device ID and
// its type have copies in files next to the queue's, which an init before the device's first unlock can read.
package ly.count.kmp.sdk

import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSLibraryDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile

/** The NSUserDefaults suite of the default instance; other instances add ".<namespace>". */
internal const val USER_DEFAULTS_SUITE = "ly.count.kmp.sdk"

private val openValueFilesLock = SynchronizedObject()

/** The value files opened in this process, by path. */
private val openValueFiles = HashMap<String, ValueFile>()

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage {
    val suiteName = storageLocation(context, namespace, appKey)
    val directory = userDirectory(NSApplicationSupportDirectory) + "/" + suiteName
    val requestQueue = openValueFile("$directory/request_queue") { ValueFile(it, L, joined = CountlyStore::joinedRequestQueues) }
    val values = StorageWithCopies(
        userDefaultsStorage(suiteName),
        mapOf(
            CountlyStore.PREFERENCE_KEY_ID_ID to openCopy("$directory/device_id", L),
            CountlyStore.PREFERENCE_KEY_ID_TYPE to openCopy("$directory/device_id_type", L),
        ),
        storageIsReadable = { suiteIsReadable(suiteName) },
    )
    return StorageWithValueFiles(values, mapOf(CountlyStore.REQUEST_PREFERENCE to requestQueue))
}

/** The one file object of this process over [path], which [open] makes when there is none yet. */
private fun openValueFile(path: String, open: (String) -> ValueFile): ValueFile =
    synchronized(openValueFilesLock) { openValueFiles.getOrPut(path) { open(path) } }

/** The file of a value's copy, which the app may read before the device's first unlock too. */
private fun openCopy(path: String, L: ModuleLog): ValueFile =
    openValueFile(path) { ValueFile(it, L, readableBeforeFirstUnlock = true) { _, setMeanwhile -> setMeanwhile } }

/**
 * False when the suite [suiteName] holds values the app may not read yet, as before the first unlock after the device
 * restarted. NSUserDefaults gives nothing then, as for a suite without values, so this reads the suite's file itself.
 */
private fun suiteIsReadable(suiteName: String): Boolean {
    val path = userDirectory(NSLibraryDirectory) + "/Preferences/$suiteName.plist"
    return !NSFileManager.defaultManager.fileExistsAtPath(path) || NSData.dataWithContentsOfFile(path) != null
}

/** The storage kept in the NSUserDefaults suite [suiteName]. */
internal fun userDefaultsStorage(suiteName: String): KeyValueStorage {
    val defaults = NSUserDefaults(suiteName = suiteName)
    return PlatformKeyValueStorage(NSUserDefaultsSettings(defaults)) { defaults.synchronize() }
}

/** The name of the storage's NSUserDefaults suite. */
internal actual fun storageLocation(context: PlatformContext, namespace: String, appKey: String): String =
    if (namespace.isEmpty()) USER_DEFAULTS_SUITE else "$USER_DEFAULTS_SUITE.$namespace"

private fun userDirectory(directory: ULong): String =
    NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String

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
