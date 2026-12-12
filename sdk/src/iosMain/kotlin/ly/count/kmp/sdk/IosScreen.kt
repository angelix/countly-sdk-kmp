// An iOS view controller as a screen of the app, for automatic view tracking: the name its view is recorded under,
// and the names of its class and of the classes above it, which decide whether it is left out. The order of the
// names is the Countly iOS SDK's, and the system's controllers that are always left out are that SDK's list and the
// controllers of the keyboard it lacks. A screen holds no reference to its view controller.
@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSStringFromClass
import platform.UIKit.UILabel
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.objc.class_getSuperclass

/**
 * A view controller that appeared. [name] is the name of its view, and [classNames] are the names of its class and
 * of every class above it.
 */
internal class IosScreen(name: String, private val classNames: List<String>) : AppScreen(name, name) {
    /** Whether this is one of the controllers that are always left out: a container, an alert, a keyboard. */
    val excludedByDefault: Boolean
        get() = defaultViewTrackingExclusions.any { isExcludedBy(it) }

    /** A controller starts no view while a view of its name is the one that was started last. */
    override fun sameScreenAs(other: AppScreen): Boolean = other.name == name

    /** An exclusion names the view, the controller's class, or a class the controller is a kind of. */
    override fun isExcludedBy(exclusion: String): Boolean = name == exclusion || exclusion in classNames
}

/** [controller] as a screen. */
internal fun screenOf(controller: UIViewController): IosScreen = IosScreen(viewNameOf(controller), classNamesOf(controller))

/**
 * The name of [controller]'s view, the first that is there of: the name the controller gives itself, its title, the
 * text of a label that is its navigation item's title view, its navigation item's title, the name of its class.
 */
internal fun viewNameOf(controller: UIViewController): String =
    ownNameOf(controller)
        ?: controller.title
        ?: (controller.navigationItem.titleView as? UILabel)?.text
        ?: controller.navigationItem.title
        ?: classNamesOf(controller).first()

/** The selector a view controller answers to name its own view, a method without arguments that returns a string. */
private val ownNameSelector = NSSelectorFromString("countlyAutoViewTrackingName")

/** The name [controller] gives its view by answering [ownNameSelector]; null when it has no such method. */
private fun ownNameOf(controller: UIViewController): String? =
    if (controller.respondsToSelector(ownNameSelector)) controller.performSelector(ownNameSelector) as? String else null

/** The names of [controller]'s class and of each class above it, its own first. */
private fun classNamesOf(controller: UIViewController): List<String> =
    generateSequence(controller.`class`()) { class_getSuperclass(it) }.map { NSStringFromClass(it) }.toList()

/** The view controllers the Countly iOS SDK never records a view for, by class name. */
internal val iosSdkViewTrackingExclusions: List<String> = listOf(
    "CLYInternalViewController",
    "CountlyWebViewController",
    "UINavigationController",
    "UIAlertController",
    "UIPageViewController",
    "UITabBarController",
    "UIReferenceLibraryViewController",
    "UISplitViewController",
    "UIInputViewController",
    "UISearchController",
    "UISearchContainerViewController",
    "UIApplicationRotationFollowingController",
    "MFMailComposeInternalViewController",
    "MFMailComposePlaceholderViewController",
    "UIInputWindowController",
    "_UIFallbackPresentationViewController",
    "UIActivityViewController",
    "UIActivityGroupViewController",
    "_UIActivityGroupListViewController",
    "_UIActivityViewControllerContentController",
    "UIKeyboardCandidateRowViewController",
    "UIKeyboardCandidateGridCollectionViewController",
    "UIPrintMoreOptionsTableViewController",
    "UIPrintPanelTableViewController",
    "UIPrintPanelViewController",
    "UIPrintPaperViewController",
    "UIPrintPreviewViewController",
    "UIPrintRangeViewController",
    "UIDocumentMenuViewController",
    "UIDocumentPickerViewController",
    "UIDocumentPickerExtensionViewController",
    "UIInterfaceActionGroupViewController",
    "UISystemInputViewController",
    "UIRecentsInputViewController",
    "UICompatibilityInputViewController",
    "UIInputViewAnimationControllerViewController",
    "UISnapshotModalViewController",
    "UIMultiColumnViewController",
    "UIKeyCommandDiscoverabilityHUDViewController",
)

/**
 * The controllers of the system's keyboard that the iOS SDK's list lacks, by class name. They appear as a text field
 * takes the focus and as it gives it up, the last of them on iOS 27 and not on iOS 18: recorded, they would end the
 * view of the app's screen.
 */
internal val keyboardViewTrackingExclusions: List<String> = listOf(
    "_UICursorAccessoryViewController",
    "UISystemKeyboardDockController",
    "UIPredictionViewController",
    "_UISceneHostingViewController",
)

/** The view controllers no view is ever recorded for, by class name. */
internal val defaultViewTrackingExclusions: List<String> = iosSdkViewTrackingExclusions + keyboardViewTrackingExclusions
