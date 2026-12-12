// The JVM has no app lifecycle of its own: the app reports coming to and leaving the foreground with onStart and
// onStop, and a shutdown hook writes the SDK's state to its files when the JVM exits. A JVM app has neither screens
// the SDK can name nor an orientation.
package ly.count.kmp.sdk

internal actual fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean {
    JvmShutdownHook.install(L)
    return false
}

internal actual fun appAtLeastStarted(): Boolean = false

/** The JVM has no screens of its own; nothing creates one. */
internal actual class InitialScreen

internal actual fun takeInitialScreen(config: CountlyConfig): AppScreen? = null

internal actual val platformNamesScreens: Boolean = false

//there are no screens to name
internal actual fun startNamingScreens() {}

internal actual fun stopNamingScreens() {}

internal actual val appStartsBeforeItsScreens: Boolean = false

internal actual val manualSessionsByDefault: Boolean = true

internal actual val backgroundWorkIsRestricted: Boolean = false

/** A JVM app has no orientation. */
internal actual fun currentOrientation(context: PlatformContext): Int? = null
