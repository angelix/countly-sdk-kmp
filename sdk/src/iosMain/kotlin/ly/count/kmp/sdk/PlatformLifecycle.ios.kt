// On iOS the system's notifications report the app's lifecycle to every instance, from the first init on. The count
// of started screens is then always exact, and there are no screens to name.
package ly.count.kmp.sdk

internal actual fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean {
    IosLifecycleBridge.install()
    return true
}

//the count of started screens is exact on iOS, so this is never asked
internal actual fun appAtLeastStarted(): Boolean = false

/** iOS has no screens the SDK can name; nothing creates one. */
internal actual class InitialScreen

internal actual fun takeInitialScreen(config: CountlyConfig): AppScreen? = null
