// Creates the provider of device metrics on this platform. It measures none of them, so each metric
// comes from the app's metric provider or from the SDK's own defaults.
package ly.count.kmp.sdk

internal actual fun createPlatformMetricProvider(context: PlatformContext, L: ModuleLog): MetricProvider = object : MetricProvider {}
