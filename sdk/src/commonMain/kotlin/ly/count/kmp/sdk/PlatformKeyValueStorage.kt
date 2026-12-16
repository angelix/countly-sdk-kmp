// Key-value storage in the platform's own key-value store, reached through multiplatform-settings:
// SharedPreferences on Android, NSUserDefaults on iOS, a properties file on the JVM.
package ly.count.kmp.sdk

import com.russhwolf.settings.Settings

/**
 * Stores values in [settings]. [writeToStorage] returns once the changes made so far are written
 * where they outlive the process, with whether they were; it is how [flush] reaches the platform store.
 */
internal class PlatformKeyValueStorage(
    private val settings: Settings,
    private val writeToStorage: () -> Boolean,
) : KeyValueStorage {
    override fun getString(key: String): String? = settings.getStringOrNull(key)

    override fun putString(key: String, value: String) {
        settings.putString(key, value)
    }

    override fun remove(key: String) {
        settings.remove(key)
    }

    override fun contains(key: String): Boolean = settings.hasKey(key)

    override fun clear() {
        settings.clear()
    }

    override fun flush(): Boolean = writeToStorage()
}
