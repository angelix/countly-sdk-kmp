// The iOS sample's entry point: the view controller the SwiftUI app shows, holding the shared screen. On
// the app's first screen it applies the launch options in the process arguments, as the desktop app does.
// The SDK follows the app's lifecycle by itself on iOS, so the configuration needs nothing more.
package ly.count.kmp.sample

import androidx.compose.ui.window.ComposeUIViewController
import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.coroutines.MainScope
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

//one controller and store for the app's life, however often the view controller is made
private val store by lazy { SettingsStore(NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults)) }
private val controller by lazy {
    SampleController(MainScope()) {}.also { controller ->
        val arguments = NSProcessInfo.processInfo.arguments.map { it.toString() }
        controller.launch(parseLaunchOptions(arguments), store)
    }
}

/** The view controller showing the sample screen. */
fun MainViewController(): UIViewController = ComposeUIViewController { SampleApp(controller, store) }
