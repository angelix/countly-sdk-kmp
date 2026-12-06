// The iOS sample's entry point: the view controller the SwiftUI app shows, holding the shared screen.
// The SDK follows the app's lifecycle by itself on iOS, so the configuration needs nothing more.
package ly.count.kmp.sample

import androidx.compose.ui.window.ComposeUIViewController
import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.coroutines.MainScope
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

//one controller and store for the app's life, however often the view controller is made
private val controller by lazy { SampleController(MainScope()) {} }
private val store by lazy { SettingsStore(NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults)) }

/** The view controller showing the sample screen. */
fun MainViewController(): UIViewController = ComposeUIViewController { SampleApp(controller, store) }
