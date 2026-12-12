// On Android the Application reports the activities' lifecycle. The SDK registers with it once per process: from the
// init provider before the app's first activity, or else at the first init given the Application. When the count of
// started activities is not exact, the process's lifecycle tells whether the app is in the foreground. The activities
// name the app's screens, and the app's Configuration tells its orientation.
package ly.count.kmp.sdk

import android.app.Activity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

internal actual fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean {
    val application = context.application
    if (application == null) {
        L.d("[Countly] Global activity listeners not registred due to no Application class")
        return false
    }

    //the init provider normally registered already; this covers an app that removed it from its manifest
    L.d("[Countly] Registering with the process-wide lifecycle dispatcher")
    AndroidLifecycleBridge.register(application, fromProvider = false)
    return true
}

internal actual fun appAtLeastStarted(): Boolean =
    try {
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    } catch (t: Throwable) {
        //unknown counts as not started: no screen is counted that never stops
        false
    }

internal actual class InitialScreen(val activity: Activity)

internal actual fun takeInitialScreen(config: CountlyConfig): AppScreen? {
    val initialActivity = config.initialScreen?.activity
    //cleared even when it is not used: the config would keep a finishing activity alive, and a later init must never
    //start from a destroyed one
    config.initialScreen = null

    val activity = initialActivity?.takeUnless { it.isFinishing }
        ?: AndroidLifecycleBridge.currentActivity()?.takeUnless { it.isFinishing }
    return activity?.let { appScreenOf(it) }
}

internal actual val platformNamesScreens: Boolean = true

//the lifecycle the Application reports names every activity
internal actual fun startNamingScreens() {}

internal actual fun stopNamingScreens() {}

internal actual val appStartsBeforeItsScreens: Boolean = false

internal actual val manualSessionsByDefault: Boolean = false

internal actual val backgroundWorkIsRestricted: Boolean = true

//the Configuration's orientation: an app's resources are null only where Android's classes are stubs, as in a test
internal actual fun currentOrientation(context: PlatformContext): Int? = context.context.resources?.configuration?.orientation
