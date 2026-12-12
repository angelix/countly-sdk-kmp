// The tour of screens that the iOS sample shows when it is launched with --view-tour: view controllers of the app's
// own, shown one after the other the way an app moves between its screens, so that automatic view tracking has
// screens to record. A screen is presented over the sample's, a second is pushed onto it, a page sheet comes up
// over that and goes away, and the app goes back the way it came. The title of a screen names its view.
package ly.count.kmp.sample

import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIFontTextStyleLargeTitle
import platform.UIKit.UILabel
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UINavigationController
import platform.UIKit.UIViewController
import platform.UIKit.systemBackgroundColor
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_SEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** The seconds between two steps of the tour: each screen is in view that long. */
private const val SECONDS_PER_STEP = 2

/** Shows the tour over [sampleScreen], a step every [SECONDS_PER_STEP] seconds, the first of them a step from now. */
internal fun showViewTour(sampleScreen: UIViewController) {
    val navigation = UINavigationController(rootViewController = tourScreen("Catalogue"))
    navigation.modalPresentationStyle = UIModalPresentationFullScreen
    val options = tourScreen("Options")
    options.modalPresentationStyle = UIModalPresentationPageSheet

    val steps = listOf<() -> Unit>(
        { sampleScreen.presentViewController(navigation, animated = true, completion = null) },
        { navigation.pushViewController(tourScreen("Product"), animated = true) },
        { navigation.presentViewController(options, animated = true, completion = null) },
        { options.dismissViewControllerAnimated(true, completion = null) },
        { navigation.popViewControllerAnimated(true) },
        { navigation.dismissViewControllerAnimated(true, completion = null) },
    )
    steps.forEachIndexed { index, step ->
        val nanoseconds = (index + 1) * SECONDS_PER_STEP * NSEC_PER_SEC.toLong()
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, nanoseconds), dispatch_get_main_queue(), step)
    }
}

/** A screen of the tour, with [title] for its title and in the middle of its view. */
private fun tourScreen(title: String): UIViewController {
    val screen = UIViewController(nibName = null, bundle = null)
    screen.title = title
    screen.view.backgroundColor = UIColor.systemBackgroundColor

    val label = UILabel()
    label.text = title
    label.font = UIFont.preferredFontForTextStyle(UIFontTextStyleLargeTitle)
    label.translatesAutoresizingMaskIntoConstraints = false
    screen.view.addSubview(label)
    NSLayoutConstraint.activateConstraints(
        listOf(
            label.centerXAnchor.constraintEqualToAnchor(screen.view.centerXAnchor),
            label.centerYAnchor.constraintEqualToAnchor(screen.view.centerYAnchor),
        ),
    )
    return screen
}
