// Feeds the lifecycle dispatcher from iOS: the system's notifications that the app became active, entered the
// background or will terminate, and that the device's orientation changed. The SDK can name no screens on iOS, so the
// app in the foreground is one started screen and the app in the background none.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSThread
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal object IosLifecycleBridge {
    private val installed = atomic(false)

    /** Whether the bridge reported the app in the foreground. */
    private val inForeground = atomic(false)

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
        center.addObserverForName(UIDeviceOrientationDidChangeNotification, null, null) { _ ->
            orientationOf(UIDevice.currentDevice.orientation)?.let { CountlyLifecycleDispatcher.orientationChanged(it) }
        }

        //an app that initialises the SDK late is active already, and posts no notification for it
        if (NSThread.isMainThread) {
            reportActiveApplication()
        } else {
            dispatch_async(dispatch_get_main_queue()) { reportActiveApplication() }
        }
    }

    /** An app becomes active again without entering the background in between when an alert is dismissed. */
    private fun appBecameActive() {
        if (inForeground.compareAndSet(expect = false, update = true)) {
            CountlyLifecycleDispatcher.screenStarted(null)
        }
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

    /** [orientation] as Android names it: 1 for portrait, 2 for landscape; null when the device lies flat or is unknown. */
    fun orientationOf(orientation: UIDeviceOrientation): Int? = when (orientation) {
        UIDeviceOrientation.UIDeviceOrientationPortrait, UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown -> 1
        UIDeviceOrientation.UIDeviceOrientationLandscapeLeft, UIDeviceOrientation.UIDeviceOrientationLandscapeRight -> 2
        else -> null
    }
}
