// Feeds the lifecycle dispatcher from iOS: the system's notifications that the app became active, entered the
// background or will terminate, and that the device turned. The app in the foreground is one started screen and the
// app in the background none. The started screen is the view controller that appeared last, when automatic view
// tracking reports the controllers, and a controller that appears while the app is in the foreground is a screen
// that resumed. The app's orientation is the interface orientation of its window scene, read as the app becomes
// active and half a second after the device turns, as the Countly iOS SDK reads it.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSThread
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.UIKit.UIInterfaceOrientation
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIInterfaceOrientationUnknown
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import kotlin.concurrent.Volatile

internal object IosLifecycleBridge {
    private val installed = atomic(false)

    /** Whether the bridge reported the app in the foreground. */
    private val inForeground = atomic(false)

    /**
     * The view controller that appeared last, as a screen; null before automatic view tracking reported one. The app
     * starts from it when it becomes active.
     */
    @Volatile
    internal var screenInFront: IosScreen? = null

    /** The interface orientation last read, as Android names it; null before a read, or when none could be read. */
    @Volatile
    internal var interfaceOrientation: Int? = null

    /** Reads the interface orientation on the main thread; a test reads its own. */
    internal var interfaceOrientationReader: () -> Int? = ::readInterfaceOrientation

    /** Counts the turns of the device, so that only the read after the last turn reports an orientation. */
    private val turns = atomic(0)

    /**
     * Starts observing the notifications, once per process, and reports the app in the foreground when it is active
     * already. The notifications arrive on the main thread, where UIKit is read.
     */
    fun install() {
        if (!installed.compareAndSet(expect = false, update = true)) {
            return
        }

        //nothing was reported before the observers, so the count of started screens is exact from here
        CountlyLifecycleDispatcher.restartCount(exact = true)

        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, null) { _ -> appBecameActive() }
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, null) { _ -> appEnteredBackground() }
        center.addObserverForName(UIApplicationWillTerminateNotification, null, null) { _ -> Countly.saveAllForExit() }
        center.addObserverForName(UIDeviceOrientationDidChangeNotification, null, null) { _ -> deviceTurned() }

        //an app that initialises the SDK late is active already, and posts no notification for it
        if (NSThread.isMainThread) {
            reportActiveApplication()
        } else {
            dispatch_async(dispatch_get_main_queue()) { reportActiveApplication() }
        }
    }

    /**
     * An app becomes active again without entering the background in between when an alert is dismissed. The
     * orientation is read before the screen starts, so that the session that begins with it has the orientation.
     */
    private fun appBecameActive() {
        if (inForeground.compareAndSet(expect = false, update = true)) {
            interfaceOrientation = interfaceOrientationReader()
            CountlyLifecycleDispatcher.screenStarted(screenInFront)
        }
    }

    /**
     * A view controller appeared: [screen] is the screen in front from here on, and a screen that resumed while the
     * app is in the foreground. One that appears before the app is active, as at launch, or in the background starts
     * with the app.
     */
    fun screenAppeared(screen: IosScreen) {
        screenInFront = screen
        if (inForeground.value) {
            CountlyLifecycleDispatcher.screenResumed(screen)
        }
    }

    /**
     * The interface turns with the device after an animation, and read before it ends, its orientation is the one it
     * turns from. The orientation is read half a second later, and a later turn replaces a read still pending.
     */
    private fun deviceTurned() {
        val turn = turns.incrementAndGet()
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, ORIENTATION_READ_DELAY_NS), dispatch_get_main_queue()) {
            if (turn == turns.value) {
                reportTurnedOrientation()
            }
        }
    }

    /** Reports the orientation the interface turned to; a turn in the background is not the app's. */
    private fun reportTurnedOrientation() {
        if (!inForeground.value) {
            return
        }
        val orientation = interfaceOrientationReader() ?: return
        interfaceOrientation = orientation
        CountlyLifecycleDispatcher.orientationChanged(orientation)
    }

    private fun appEnteredBackground() {
        if (inForeground.compareAndSet(expect = true, update = false)) {
            CountlyLifecycleDispatcher.screenStopped(null)
        }
    }

    private fun reportActiveApplication() {
        //a process that UIKit did not start as an app, such as a test, has no application
        val application: UIApplication? = UIApplication.sharedApplication
        if (application != null && application.applicationState == UIApplicationState.UIApplicationStateActive) {
            appBecameActive()
        }
    }

    /** The app's interface orientation as Android names it; null when it can not be read, as without an application. */
    fun readInterfaceOrientation(): Int? {
        //a process that UIKit did not start as an app, such as a test, has no application
        val application: UIApplication? = UIApplication.sharedApplication
        return application?.let { orientationOf(interfaceOrientationOf(it)) }
    }

    /**
     * The interface orientation of the app's window scene: the scene of its key window, else the first scene that
     * knows its orientation, as early in launch no window is key yet. An app that uses the scene lifecycle reports no
     * orientation through the status bar, so the status bar is only asked when no window scene knows one.
     */
    private fun interfaceOrientationOf(application: UIApplication): UIInterfaceOrientation {
        val windowScenes = application.connectedScenes.filterIsInstance<UIWindowScene>()
        val activeScenes = windowScenes.filter { it.activationState == UISceneActivationStateForegroundActive }
        val keyWindowScene = activeScenes.firstOrNull { it.hasKeyWindow() }
            ?: windowScenes.firstOrNull { it.hasKeyWindow() }
            ?: activeScenes.firstOrNull { it.windows.isNotEmpty() }
        val keyWindowOrientation = keyWindowScene?.interfaceOrientation
        if (keyWindowOrientation != null && keyWindowOrientation != UIInterfaceOrientationUnknown) {
            return keyWindowOrientation
        }

        windowScenes.firstOrNull { it.interfaceOrientation != UIInterfaceOrientationUnknown }?.let {
            return it.interfaceOrientation
        }

        @Suppress("DEPRECATION")
        return application.statusBarOrientation
    }

    private fun UIWindowScene.hasKeyWindow(): Boolean = windows.any { (it as UIWindow).keyWindow }

    /** [orientation] as Android names it: portrait or landscape; null when it is unknown. */
    fun orientationOf(orientation: UIInterfaceOrientation): Int? = when (orientation) {
        UIInterfaceOrientationPortrait, UIInterfaceOrientationPortraitUpsideDown -> ModuleViews.ORIENTATION_PORTRAIT
        UIInterfaceOrientationLandscapeLeft, UIInterfaceOrientationLandscapeRight -> ModuleViews.ORIENTATION_LANDSCAPE
        else -> null
    }

    /** How long after the device turns its interface orientation is read: the time the turn's animation takes. */
    private const val ORIENTATION_READ_DELAY_NS = 500_000_000L
}
