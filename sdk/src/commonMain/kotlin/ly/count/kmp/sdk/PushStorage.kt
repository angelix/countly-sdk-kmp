// The push storage: what the platform's push code and the default SDK instance both read and write, because the push
// code needs it in a process where the SDK is not initialized: the push consent, the push provider, and the action of
// a tapped notification. Each platform that has push keeps it in a place of its own, apart from the instances' state.
package ly.count.kmp.sdk

/** The name of the push storage: of its SharedPreferences file on Android, of its NSUserDefaults suite on iOS. */
internal const val PUSH_STORAGE_NAME = "ly.count.kmp.sdk.messaging"

/**
 * The storage the platform's push code shares with the default SDK instance, for what it needs before the SDK is
 * initialized. Null where the platform has no push.
 */
internal expect fun createPushStorage(context: PlatformContext): KeyValueStorage?
