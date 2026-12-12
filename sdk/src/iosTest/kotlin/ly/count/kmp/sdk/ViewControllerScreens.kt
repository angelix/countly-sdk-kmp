// What the iOS tests ask about a view controller they hold: the screen the SDK's Objective-C code makes of it, and
// the name its view is recorded under. The SDK's own Kotlin code is handed no view controller, so these are the
// tests' way to the names.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.uikit.CLYScreenOf
import platform.UIKit.UIViewController

/** [controller] as the screen the SDK makes of it when it appears. */
internal fun screenOf(controller: UIViewController): IosScreen {
    lateinit var screen: IosScreen
    CLYScreenOf(controller) { viewName, classNames -> screen = iosScreen(viewName, classNames) }
    return screen
}

/** The name the view of [controller] is recorded under. */
internal fun viewNameOf(controller: UIViewController): String = screenOf(controller).name
