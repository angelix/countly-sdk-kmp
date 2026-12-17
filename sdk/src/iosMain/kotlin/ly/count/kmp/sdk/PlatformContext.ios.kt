// On iOS the SDK finds its storage and device information without help from the app, which only says whether the SDK
// may read the device's disk space.
package ly.count.kmp.sdk

/** The iOS app's environment: [readsDiskSpace] says whether the SDK reads the device's disk space, for crash reports. */
internal actual class PlatformContext(val readsDiskSpace: Boolean = false)

internal actual fun defaultPlatformContext(): PlatformContext? = PlatformContext()
