// On iOS the SDK finds its storage and device information without help from the app.
package ly.count.kmp.sdk

internal actual class PlatformContext

internal actual fun defaultPlatformContext(): PlatformContext? = PlatformContext()
