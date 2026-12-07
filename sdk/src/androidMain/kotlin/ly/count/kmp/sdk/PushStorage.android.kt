// On Android the push storage is a SharedPreferences file of its own, apart from the files the SDK instances keep
// their state in.
package ly.count.kmp.sdk

import android.content.Context

internal actual fun createPushStorage(context: PlatformContext): KeyValueStorage? = pushStorage(context.context)

/** The push storage of the app [context] belongs to, for the push code that runs where the SDK is not initialized. */
internal fun pushStorage(context: Context): KeyValueStorage = sharedPreferencesStorage(context, PUSH_STORAGE_NAME)
