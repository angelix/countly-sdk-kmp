// On iOS each SDK instance stores its state in its own NSUserDefaults suite.
package ly.count.kmp.sdk

import com.russhwolf.settings.NSUserDefaultsSettings
import platform.Foundation.NSUserDefaults

/** The NSUserDefaults suite of the default instance; other instances add ".<namespace>". */
internal const val USER_DEFAULTS_SUITE = "ly.count.kmp.sdk"

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage {
    val suiteName = if (namespace.isEmpty()) USER_DEFAULTS_SUITE else "$USER_DEFAULTS_SUITE.$namespace"
    val defaults = NSUserDefaults(suiteName = suiteName)
    return PlatformKeyValueStorage(NSUserDefaultsSettings(defaults)) { defaults.synchronize() }
}
