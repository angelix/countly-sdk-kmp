// The iOS sample's entry point: the view controller the SwiftUI app shows, holding the shared screen. On
// the app's first screen it applies the launch options in the process arguments, as the desktop app does.
// The SDK follows the app's lifecycle by itself on iOS, so the configuration needs nothing more, except for a
// launch with the view tour: the SDK then records each view controller that appears as a view, and the tour's
// screens are shown over the sample's.
package ly.count.kmp.sample

import androidx.compose.ui.window.ComposeUIViewController
import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.coroutines.MainScope
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

private val launchOptions by lazy { parseLaunchOptions(NSProcessInfo.processInfo.arguments.map { it.toString() }) }

//one controller and store for the app's life, however often the view controller is made
private val store by lazy { SettingsStore(NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults)) }
private val controller by lazy {
    SampleController(MainScope()) { config ->
        if (launchOptions.viewTour) {
            config.enableAutomaticViewTracking()
        }
    }.also { it.launch(launchOptions, store) }
}

/** Whether the tour of screens was shown: once in the app's life, however often the view controller is made. */
private var viewTourShown = false

/** The view controller showing the sample screen, and over it the tour of screens when the launch asked for it. */
fun MainViewController(): UIViewController {
    val sampleScreen = ComposeUIViewController { SampleApp(controller, store) }
    if (launchOptions.viewTour && !viewTourShown) {
        viewTourShown = true
        showViewTour(sampleScreen)
    }
    return sampleScreen
}
