// On the JVM each SDK instance stores its state in its own properties file in the storage directory. The SDK
// opens one storage per file in a process, as Android keeps one SharedPreferences per name.
package ly.count.kmp.sdk

import com.russhwolf.settings.PropertiesSettings
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import java.io.File

private val openStoragesLock = SynchronizedObject()

/** The storages opened in this process, by the canonical path of their file. */
private val openStorages = HashMap<String, KeyValueStorage>()

/**
 * The storage kept in [namespace]'s file. Every call for the same file gives the same storage, so two instances, or
 * a stopped instance's queue that is still sending and the next init, never write their own copies over each other.
 */
internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage {
    val file = File(storageLocation(context, namespace, appKey))
    return synchronized(openStoragesLock) {
        openStorages.getOrPut(file.path) { openPropertiesStorage(file, L) }
    }
}

/** The canonical path of the storage's file. */
internal actual fun storageLocation(context: PlatformContext, namespace: String, appKey: String): String =
    storageFile(context, namespace, appKey).canonicalPath

/** Returns once every storage opened in this process has written every change so far to its file. */
internal fun flushOpenStorages() {
    val storages = synchronized(openStoragesLock) { openStorages.values.toList() }
    for (storage in storages) {
        storage.flush()
    }
}

/**
 * The file that keeps [namespace]'s state: `default.properties` for the default instance, `<namespace>.properties`
 * otherwise, in the directory the app chose or else in [appKey]'s default directory.
 */
internal fun storageFile(context: PlatformContext, namespace: String, appKey: String): File =
    File(context.storageDirectory ?: defaultStorageDirectory(appKey), namespace.ifEmpty { "default" } + ".properties")

/** A storage over [file], read from it now; each call gives a storage of its own. */
internal fun openPropertiesStorage(file: File, L: ModuleLog): KeyValueStorage {
    val propertiesFile = PropertiesFile(file, L)
    return PlatformKeyValueStorage(PropertiesSettings(propertiesFile.properties) { propertiesFile.changed() }) { propertiesFile.write() }
}
