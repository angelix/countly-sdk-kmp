// The sample's Android activity: it shows the shared screen, asks for local network access on Android 17
// and later (the sample's server is usually on the local network), and on a fresh launch applies the launch
// options carried as intent extras ("server", "appKey", "proxy", "autorun", "nativeCrash"), as the desktop and iOS
// apps do with their arguments.
package ly.count.kmp.sample.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import ly.count.kmp.sample.LaunchOptions
import ly.count.kmp.sample.SampleApp

class MainActivity : ComponentActivity() {
    //denied, the SDK's requests to a local server time out, which the activity panel shows
    private val localNetworkAccess = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askForLocalNetworkAccess()
        val app = application as SampleApplication
        if (savedInstanceState == null) {
            val options = LaunchOptions(
                serverUrl = intent.getStringExtra("server"),
                appKey = intent.getStringExtra("appKey"),
                autorun = intent.getBooleanExtra("autorun", false),
                nativeCrash = intent.getBooleanExtra("nativeCrash", false),
                proxy = intent.getStringExtra("proxy"),
            )
            //the system starts a crashed activity again with the intent it had, whose crash would then repeat
            //without end; a finishing activity is not started again
            if (options.nativeCrash) {
                finishAndRemoveTask()
            }
            app.controller.launch(options, app.store)
        }
        setContent { SampleApp(app.controller, app.store) }
    }

    /** Asks for local network access where Android 17 restricts it and the user has not granted it yet. */
    private fun askForLocalNetworkAccess() {
        if (Build.VERSION.SDK_INT < ANDROID_17) return
        if (checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) return
        localNetworkAccess.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
    }

    private companion object {
        /** The API level that restricts local network access to apps holding ACCESS_LOCAL_NETWORK. */
        const val ANDROID_17 = 37
    }
}
