// On iOS the system's notifications report the app's lifecycle to every instance, from the first init on. The count
// of started screens is then always exact. The view controllers that appear name the app's screens, while a views
// module asks for them. The app's orientation is the interface orientation the notifications had the bridge read.
package ly.count.kmp.sdk

internal actual fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean {
    IosLifecycleBridge.install()
    return true
}

//the count of started screens is exact on iOS, so this is never asked
internal actual fun appAtLeastStarted(): Boolean = false

/** An app names no initial screen on iOS; nothing creates one. */
internal actual class InitialScreen

internal actual fun takeInitialScreen(config: CountlyConfig): AppScreen? = null

internal actual val platformNamesScreens: Boolean = true

internal actual fun startNamingScreens() = IosAutomaticViews.start()

internal actual fun stopNamingScreens() = IosAutomaticViews.stop()

internal actual val appStartsBeforeItsScreens: Boolean = true

internal actual val manualSessionsByDefault: Boolean = false

internal actual val backgroundWorkIsRestricted: Boolean = true

/** The interface orientation the bridge last read, as the app became active or after the device turned. */
internal actual fun currentOrientation(context: PlatformContext): Int? = IosLifecycleBridge.interfaceOrientation
