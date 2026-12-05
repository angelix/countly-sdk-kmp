// The JVM has no app lifecycle of its own: the app reports coming to and leaving the foreground with onStart and
// onStop, and a shutdown hook writes the SDK's state to its files when the JVM exits.
package ly.count.kmp.sdk

internal actual fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean {
    JvmShutdownHook.install()
    return false
}

internal actual fun appAtLeastStarted(): Boolean = false

/** The JVM has no screens of its own; nothing creates one. */
internal actual class InitialScreen

internal actual fun takeInitialScreen(config: CountlyConfig): AppScreen? = null
