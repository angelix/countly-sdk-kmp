// The JVM has no official Countly SDK whose storage this SDK reads, so there is nothing to migrate from.
package ly.count.kmp.sdk

internal actual fun createOfficialSdkStorage(context: PlatformContext, L: ModuleLog): OfficialSdkStorage? = null
