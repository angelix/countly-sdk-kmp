// Creates the provider that measures device metrics on the current platform.
package ly.count.kmp.sdk

/** Returns the provider that measures this platform's device metrics, reading what it needs from [context]. */
internal expect fun createPlatformMetricProvider(context: PlatformContext): MetricProvider
