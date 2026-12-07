// On Android the push storage is a SharedPreferences file of its own, apart from the files the SDK instances keep
// their state in.
package ly.count.kmp.sdk

internal actual fun createPushStorage(context: PlatformContext): KeyValueStorage? = sharedPreferencesStorage(context.context, PUSH_STORAGE_NAME)
