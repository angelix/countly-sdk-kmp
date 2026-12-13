// Automatic view tracking on iOS: while an instance tracks views automatically, reports each view controller that
// appears to the lifecycle bridge as the screen in front, for which the views module records a view. While none
// does, no controller is looked at. As the Countly iOS SDK does, it leaves out the controllers
// that SDK always leaves out, starts from the screen in front when the tracking starts, and brings back the
// controller that presented a page sheet when the sheet goes away, which UIKit does not report. The controllers
// themselves stay in Objective-C, in viewControllers.def, which tells this object the screen of each.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import ly.count.kmp.sdk.internal.uikit.CLYObserveViewControllers
import ly.count.kmp.sdk.internal.uikit.CLYScreenInFront
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal object IosAutomaticViews {
    /** How many instances track views automatically. */
    private val trackingInstances = atomic(0)

    /** Has this object hear the screen of each controller that appears while an instance tracks; a test counts the calls. */
    internal var replaceMethods: () -> Unit = {
        CLYObserveViewControllers({ trackingInstances.value > 0 }) { viewName, classNames -> report(iosScreen(viewName, classNames)) }
    }

    /** Reads the screen of the controller the app shows on top, called on the main thread; a test names its own. */
    internal var frontScreenReader: () -> IosScreen? = {
        var front: IosScreen? = null
        CLYScreenInFront { viewName, classNames -> front = iosScreen(viewName, classNames) }
        front
    }

    /**
     * Starts reporting the controllers that appear, for one more instance that tracks views automatically, and
     * reports the screen in front, which appeared before. The report comes in a turn of the main queue of its own:
     * an instance asks while it initialises, and its session begins before the view of its first screen starts. The
     * methods are replaced once per process.
     */
    fun start() {
        trackingInstances.incrementAndGet()
        replaceMethods()
        dispatch_async(dispatch_get_main_queue()) { reportScreenInFront() }
    }

    /**
     * An instance that called [start] tracks views no longer. After the last one, no controller that appears is
     * heard of, so the screen in front is forgotten.
     */
    fun stop() {
        if (trackingInstances.decrementAndGet() == 0) {
            IosLifecycleBridge.screenInFront = null
        }
    }

    /**
     * Reports the screen in front for the instance that started tracking: the one the controllers that appeared
     * made known, whose view the instances that tracked before run already, else the controller on top. The
     * instance may have stopped since.
     */
    private fun reportScreenInFront() {
        if (trackingInstances.value == 0) {
            return
        }
        val known = IosLifecycleBridge.screenInFront
        if (known != null) {
            IosLifecycleBridge.screenAppeared(known)
        } else {
            frontScreenReader()?.let { report(it) }
        }
    }

    /** Reports [screen] as the screen in front, unless it is one the iOS SDK always leaves out. */
    private fun report(screen: IosScreen) {
        if (!screen.excludedByDefault) {
            IosLifecycleBridge.screenAppeared(screen)
        }
    }
}
