// JVM settings of the SDK's config: the directory the SDK keeps its files in, the app version
// the SDK reports, which the JVM cannot read by itself, and sessions that follow the app's
// onStart and onStop instead of the app beginning and ending them itself.
package ly.count.kmp.sdk

/**
 * Sets the directory the SDK keeps its files in. Each Countly instance keeps its own files there.
 * Without this, the SDK uses a directory of the app key's own under `.countly-kmp` in the user's
 * home directory.
 *
 * @param path the directory, which the SDK creates when it does not exist
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setStorageDirectory(path: String): CountlyConfig {
    platformContext = PlatformContext(path, platformContext?.applicationVersion)
    return this
}

/**
 * Sets the app version the SDK reports as `_app_version`. Without this, the SDK reports "1.0",
 * unless a metric provider or metric override gives the version.
 *
 * @param version the app's version
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setApplicationVersion(version: String): CountlyConfig {
    platformContext = PlatformContext(platformContext?.storageDirectory, version)
    return this
}

/**
 * Makes sessions follow the app: the first `onStart()` begins one and the `onStop()` that balances it ends it. Without
 * this, sessions on the JVM are manual: the app begins, updates and ends them itself, as a server with no foreground
 * does.
 *
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.disableManualSessionControl(): CountlyConfig {
    manualSessionControlEnabled = false
    return this
}
