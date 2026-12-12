// Hears every view controller of the app appear and disappear: replaces UIViewController's viewDidAppear: and
// viewDidDisappear: through the Objective-C runtime, as the Countly iOS SDK does, with functions that run the method
// they replace and then, while someone listens, report the controller. A controller's own override calls up to
// them, as UIKit asks of it. The replacement stays for the life of the process.
@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.invoke
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import platform.CoreFoundation.CFRetain
import platform.Foundation.CFBridgingRelease
import platform.UIKit.UIViewController
import platform.objc.class_getInstanceMethod
import platform.objc.method_getImplementation
import platform.objc.method_setImplementation
import platform.objc.sel_registerName
import kotlin.concurrent.Volatile

/** The C function behind viewDidAppear: and viewDidDisappear: the controller, the selector, and whether it is animated. */
private typealias AppearanceMethod = CFunction<(COpaquePointer?, COpaquePointer?, Boolean) -> Unit>

internal object ViewControllerAppearances {
    private val replaced = atomic(false)

    @Volatile
    private var listening: () -> Boolean = { false }

    @Volatile
    private var appeared: (UIViewController) -> Unit = {}

    @Volatile
    private var disappeared: (UIViewController) -> Unit = {}

    /** The methods that were replaced, which the replacements run first. */
    @Volatile
    private var viewDidAppear: CPointer<AppearanceMethod>? = null

    @Volatile
    private var viewDidDisappear: CPointer<AppearanceMethod>? = null

    /**
     * Has [appeared] and [disappeared] hear of every view controller while [listening], on the main thread, where
     * UIKit calls the methods, and after the replaced method ran. While not [listening], a replacement only runs the
     * method it replaced, and the controller is not touched. Replaces the two methods once per process; later calls
     * change nothing.
     */
    fun observe(listening: () -> Boolean, appeared: (UIViewController) -> Unit, disappeared: (UIViewController) -> Unit) {
        if (!replaced.compareAndSet(expect = false, update = true)) {
            return
        }
        this.listening = listening
        this.appeared = appeared
        this.disappeared = disappeared

        val didAppear = class_getInstanceMethod(UIViewController, sel_registerName("viewDidAppear:"))
        val didDisappear = class_getInstanceMethod(UIViewController, sel_registerName("viewDidDisappear:"))
        //each replaced method is held before its replacement is in place, which may run at once on the main thread
        viewDidAppear = method_getImplementation(didAppear)?.reinterpret()
        viewDidDisappear = method_getImplementation(didDisappear)?.reinterpret()
        method_setImplementation(
            didAppear,
            staticCFunction { self: COpaquePointer?, command: COpaquePointer?, animated: Boolean ->
                ViewControllerAppearances.didAppear(self, command, animated)
            }.reinterpret(),
        )
        method_setImplementation(
            didDisappear,
            staticCFunction { self: COpaquePointer?, command: COpaquePointer?, animated: Boolean ->
                ViewControllerAppearances.didDisappear(self, command, animated)
            }.reinterpret(),
        )
    }

    private fun didAppear(self: COpaquePointer?, command: COpaquePointer?, animated: Boolean) {
        viewDidAppear?.invoke(self, command, animated)
        if (listening()) {
            controllerOf(self)?.let(appeared)
        }
    }

    private fun didDisappear(self: COpaquePointer?, command: COpaquePointer?, animated: Boolean) {
        viewDidDisappear?.invoke(self, command, animated)
        if (listening()) {
            controllerOf(self)?.let(disappeared)
        }
    }

    /** The view controller a method was called on, from the pointer the Objective-C runtime hands the method. */
    private fun controllerOf(self: COpaquePointer?): UIViewController? =
        self?.let { CFBridgingRelease(CFRetain(it)) as? UIViewController }
}
