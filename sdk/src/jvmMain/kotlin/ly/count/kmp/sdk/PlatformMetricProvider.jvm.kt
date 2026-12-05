// Creates the provider of device metrics on the JVM, which reads them from the JVM's system
// properties, the operating system and the file systems, with the app version the app gives.
package ly.count.kmp.sdk

internal actual fun createPlatformMetricProvider(context: PlatformContext, L: ModuleLog): MetricProvider =
    JvmMetricProvider(context.applicationVersion)
