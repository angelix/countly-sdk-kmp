// Opens the platform's key-value storage for one SDK instance.
package ly.count.kmp.sdk

/**
 * The storage for the SDK instance whose storage namespace is [namespace]: empty for the default
 * instance, otherwise a file-name-safe name, so that each instance keeps separate state.
 */
internal expect fun createKeyValueStorage(context: PlatformContext, namespace: String, L: ModuleLog): KeyValueStorage
