// Creates the provider of device metrics on Android, which reads them from the app's Context.
package ly.count.kmp.sdk

internal actual fun createPlatformMetricProvider(context: PlatformContext, L: ModuleLog): MetricProvider =
    AndroidMetricProvider(context.context, L)
