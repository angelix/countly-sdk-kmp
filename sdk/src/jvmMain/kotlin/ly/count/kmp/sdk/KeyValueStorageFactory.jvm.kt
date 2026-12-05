// On the JVM each SDK instance stores its state in its own properties file in the storage directory.
package ly.count.kmp.sdk

import com.russhwolf.settings.PropertiesSettings
import java.io.File

internal actual fun createKeyValueStorage(context: PlatformContext, namespace: String, L: ModuleLog): KeyValueStorage {
    val file = PropertiesFile(File(context.storageDirectory, namespace.ifEmpty { "default" } + ".properties"), L)
    return PlatformKeyValueStorage(PropertiesSettings(file.properties) { file.changed() }) { file.write() }
}
