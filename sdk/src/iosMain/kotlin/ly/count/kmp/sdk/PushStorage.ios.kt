// On iOS the push storage is an NSUserDefaults suite of its own, apart from the suites the SDK instances keep their
// state in.
package ly.count.kmp.sdk

internal actual fun createPushStorage(context: PlatformContext): KeyValueStorage? = userDefaultsStorage(PUSH_STORAGE_NAME)
