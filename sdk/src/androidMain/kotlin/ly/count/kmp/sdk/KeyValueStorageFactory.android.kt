// On Android each SDK instance stores its state in its own SharedPreferences file.
package ly.count.kmp.sdk

import android.content.Context
import com.russhwolf.settings.SharedPreferencesSettings

/** The SharedPreferences file of the default instance; other instances add "_<namespace>". */
internal const val PREFERENCES_FILE = "COUNTLY_KMP_STORE"

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage {
    val fileName = if (namespace.isEmpty()) PREFERENCES_FILE else PREFERENCES_FILE + "_" + namespace
    val preferences = context.context.getSharedPreferences(fileName, Context.MODE_PRIVATE)
    // Changes are applied in the background; an empty commit waits for the writes they queued.
    return PlatformKeyValueStorage(SharedPreferencesSettings(preferences)) { preferences.edit().commit() }
}
