// Automatic view tracking on iOS: while an instance tracks views automatically, reports each view controller that
// appears to the lifecycle bridge as the screen in front, for which the views module records a view. While none
// does, no controller is looked at. As the Countly iOS SDK does, it leaves out the controllers
// that SDK always leaves out, starts from the screen in front when the tracking starts, and brings back the
// controller that presented a page sheet when the sheet goes away, which UIKit does not report.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import platform.Foundation.NSMapTable
import platform.UIKit.UIApplication
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UINavigationController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal object IosAutomaticViews {
    /** How many instances track views automatically. */
    private val trackingInstances = atomic(0)

    /** Has this object hear of the controllers that appear and disappear while an instance tracks; a test counts the calls. */
    internal var replaceMethods: () -> Unit = {
        ViewControllerAppearances.observe({ trackingInstances.value > 0 }, ::controllerAppeared, ::controllerDisappeared)
    }

    /** Reads the controller the app shows on top, on the main thread; a test names its own. */
    internal var frontControllerReader: () -> UIViewController? = { topOf(keyWindowRootController()) }

    /**
     * The controller that presented each page sheet in view, by the sheet. It keeps neither alive, and is read and
     * written on the main thread only.
     */
    private val presenters = NSMapTable.weakToWeakObjectsMapTable()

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
            frontControllerReader()?.let { report(it) }
        }
    }

    /**
     * Reports [controller], which appeared. Since iOS 13 a page sheet that is dismissed does not make its presenter
     * appear, and when the sheet disappears it no longer knows its presenter, so the presenter is held from here.
     */
    fun controllerAppeared(controller: UIViewController) {
        report(controller)

        if (controller.modalPresentationStyle == UIModalPresentationPageSheet && controller.isBeingPresented()) {
            val presenter = controller.presentingViewController
            val shown = (presenter as? UINavigationController)?.topViewController ?: presenter
            if (shown != null) {
                presenters.setObject(shown, forKey = controller)
            }
        }
    }

    /** Reports the controller that presented [controller] when it is a page sheet that disappeared. */
    fun controllerDisappeared(controller: UIViewController) {
        val presenter = presenters.objectForKey(controller) as? UIViewController ?: return
        presenters.removeObjectForKey(controller)
        report(presenter)
    }

    /** Reports [controller] as the screen in front, unless it is one the iOS SDK always leaves out. */
    private fun report(controller: UIViewController) {
        val screen = screenOf(controller)
        if (!screen.excludedByDefault) {
            IosLifecycleBridge.screenAppeared(screen)
        }
    }

    /**
     * The controller shown on top of [root]: through the controllers presented over it, the top of a navigation
     * controller and the selected tab of a tab bar controller.
     */
    fun topOf(root: UIViewController?): UIViewController? {
        var top = root
        while (true) {
            val current = top ?: return null
            top = current.presentedViewController
                ?: (current as? UINavigationController)?.topViewController
                ?: (current as? UITabBarController)?.selectedViewController
                ?: return current
        }
    }

    /**
     * The root controller of the app's key window: the key window of a scene that is active in the foreground, else
     * any key window, else the first window of an active scene; null when the app has none, as early in launch.
     */
    private fun keyWindowRootController(): UIViewController? {
        //a process that UIKit did not start as an app, such as a test, has no application
        val application: UIApplication? = UIApplication.sharedApplication
        val scenes = application?.connectedScenes.orEmpty().filterIsInstance<UIWindowScene>()
        val active = scenes.filter { it.activationState == UISceneActivationStateForegroundActive }
        val window = keyWindowOf(active) ?: keyWindowOf(scenes) ?: active.firstNotNullOfOrNull { it.windows.firstOrNull() as? UIWindow }
        return window?.rootViewController
    }

    private fun keyWindowOf(scenes: List<UIWindowScene>): UIWindow? =
        scenes.flatMap { it.windows }.filterIsInstance<UIWindow>().firstOrNull { it.keyWindow }
}
