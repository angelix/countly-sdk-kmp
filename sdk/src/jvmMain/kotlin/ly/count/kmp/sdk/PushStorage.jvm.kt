// The JVM has no push, so it has no push storage.
package ly.count.kmp.sdk

internal actual fun createPushStorage(context: PlatformContext): KeyValueStorage? = null
