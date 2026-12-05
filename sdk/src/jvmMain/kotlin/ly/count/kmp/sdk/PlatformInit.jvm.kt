// On the JVM the SDK keeps the storage directory and app version the app gave; a JVM app has no build type, so
// whether it runs as a production build is not known.
package ly.count.kmp.sdk

internal actual fun logProvidedContext(context: PlatformContext, L: ModuleLog) {
}

internal actual fun instanceContext(context: PlatformContext, L: ModuleLog): PlatformContext = context

internal actual fun isProductionBuild(context: PlatformContext): Boolean? = null
