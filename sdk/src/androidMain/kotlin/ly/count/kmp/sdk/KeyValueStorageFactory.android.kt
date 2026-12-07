// On Android each SDK instance stores its state in its own SharedPreferences file.
package ly.count.kmp.sdk

import android.content.Context
import com.russhwolf.settings.SharedPreferencesSettings

/** The SharedPreferences file of the default instance; other instances add "_<namespace>". */
internal const val PREFERENCES_FILE = "COUNTLY_KMP_STORE"

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage =
    sharedPreferencesStorage(context.context, storageLocation(context, namespace, appKey))

/** The storage kept in the SharedPreferences file [name]. */
internal fun sharedPreferencesStorage(context: Context, name: String): KeyValueStorage {
    val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    // Changes are applied in the background; an empty commit waits for the writes they queued.
    return PlatformKeyValueStorage(SharedPreferencesSettings(preferences)) { preferences.edit().commit() }
}

/** The name of the storage's SharedPreferences file. */
internal actual fun storageLocation(context: PlatformContext, namespace: String, appKey: String): String =
    if (namespace.isEmpty()) PREFERENCES_FILE else PREFERENCES_FILE + "_" + namespace
