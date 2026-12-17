// Creates the provider of device metrics on iOS, which reads them as the Countly iOS SDK does.
package ly.count.kmp.sdk

internal actual fun createPlatformMetricProvider(context: PlatformContext, L: ModuleLog): MetricProvider =
    IosMetricProvider(context.readsDiskSpace)
