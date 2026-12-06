// Opens the platform's key-value storage for one SDK instance.
package ly.count.kmp.sdk

/**
 * The storage for the SDK instance whose storage namespace is [namespace]: empty for the default
 * instance, otherwise a file-name-safe name, so that each instance keeps separate state. [appKey] keeps apart the
 * storage of different apps where they share a place to keep it: on the JVM, when the app chooses no directory.
 */
internal expect fun createKeyValueStorage(context: PlatformContext, namespace: String, appKey: String, L: ModuleLog): KeyValueStorage

/**
 * Where [createKeyValueStorage] keeps the state of the storage it gives for the same arguments: two calls name the
 * same location exactly when their storages hold the same state.
 */
internal expect fun storageLocation(context: PlatformContext, namespace: String, appKey: String): String
