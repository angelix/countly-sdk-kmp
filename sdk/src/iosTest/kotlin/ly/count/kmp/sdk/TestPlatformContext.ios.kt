// On iOS the platform context needs nothing from the app, so tests use a plain one.
package ly.count.kmp.sdk

internal actual fun testPlatformContext(): PlatformContext = PlatformContext()
