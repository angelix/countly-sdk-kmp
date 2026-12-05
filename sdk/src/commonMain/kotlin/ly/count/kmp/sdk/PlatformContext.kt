// What the SDK needs from the host platform to keep its state: an Android Context, a storage
// directory on the JVM, nothing on iOS. Also the context a config starts with on each platform.
package ly.count.kmp.sdk

internal expect class PlatformContext

/**
 * The platform context a new config starts with: none on Android, where the app gives its Context,
 * and one that needs no settings on iOS and the JVM.
 */
internal expect fun defaultPlatformContext(): PlatformContext?
