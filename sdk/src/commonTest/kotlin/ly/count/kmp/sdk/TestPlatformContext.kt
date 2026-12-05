// The platform context tests initialise the SDK with. Each platform gives one that needs no device
// resources, since the tests replace storage, metrics and the HTTP engine.
package ly.count.kmp.sdk

internal expect fun testPlatformContext(): PlatformContext
