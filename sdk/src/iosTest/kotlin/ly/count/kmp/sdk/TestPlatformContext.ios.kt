// On iOS the platform context carries nothing, so tests use a plain one.
package ly.count.kmp.sdk

internal actual fun testPlatformContext(): PlatformContext = PlatformContext()
