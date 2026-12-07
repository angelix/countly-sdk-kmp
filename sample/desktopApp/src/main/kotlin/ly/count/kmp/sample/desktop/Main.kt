// The sample's desktop app: a window with the shared screen. The SDK stores into ~/.countly-kmp-sample;
// sessions are manual on the JVM unless "sessions follow the window" is on, which reports the window's
// focus to the SDK as the app coming to and leaving the foreground.
package ly.count.kmp.sample.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.russhwolf.settings.PreferencesSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import ly.count.kmp.sample.SampleApp
import ly.count.kmp.sample.SampleController
import ly.count.kmp.sample.SettingsStore
import ly.count.kmp.sample.Toggle
import ly.count.kmp.sample.parseLaunchOptions
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.disableManualSessionControl
import ly.count.kmp.sdk.onStart
import ly.count.kmp.sdk.onStop
import ly.count.kmp.sdk.setApplicationVersion
import ly.count.kmp.sdk.setStorageDirectory
import java.io.File
import java.util.prefs.Preferences

private const val APP_VERSION = "1.0"

fun main(args: Array<String>) {
    val sessionsFollowWindow = MutableStateFlow(false)
    val controller = SampleController(MainScope()) { config ->
        config.setStorageDirectory(File(System.getProperty("user.home"), ".countly-kmp-sample").path)
        config.setApplicationVersion(APP_VERSION)
        if (sessionsFollowWindow.value) {
            config.disableManualSessionControl()
        }
    }
    //a preferences node of the sample's own, not the root every Java app shares
    val store = SettingsStore(PreferencesSettings(Preferences.userRoot().node("ly/count/kmp/sample")))
    controller.launch(parseLaunchOptions(args.toList()), store)

    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Countly KMP sample",
            state = rememberWindowState(width = 900.dp, height = 1000.dp),
        ) {
            val follow by sessionsFollowWindow.collectAsState()
            WindowFocusReporting(controller, enabled = follow)
            SampleApp(controller, store) {
                Toggle("Sessions follow the window (applies at the next start)", follow) { sessionsFollowWindow.value = it }
            }
        }
    }
}

/**
 * While [enabled] and the SDK runs, reports the window gaining focus as [onStart] and losing it as [onStop],
 * each start matched by one stop, so the SDK sees the app come to and leave the foreground.
 */
@Composable
private fun WindowFocusReporting(controller: SampleController, enabled: Boolean) {
    val focused = LocalWindowInfo.current.isWindowFocused
    val running by controller.running.collectAsState()
    val reporter = remember {
        ForegroundReporter(onStart = { Countly.sharedInstance().onStart() }, onStop = { Countly.sharedInstance().onStop() })
    }
    LaunchedEffect(focused, running, enabled) {
        reporter.update(foreground = enabled && running && focused, sdkRunning = running)
    }
    DisposableEffect(Unit) {
        onDispose { reporter.update(foreground = false, sdkRunning = Countly.sharedInstance().isInitialized()) }
    }
}
