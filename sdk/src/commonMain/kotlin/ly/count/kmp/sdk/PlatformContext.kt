// What the SDK needs from the host platform to keep its state: an Android Context, a storage
// directory on the JVM, nothing on iOS.
package ly.count.kmp.sdk

internal expect class PlatformContext
