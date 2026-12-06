// The Kotlin samples of README.md and the Android guide that use Android's classes, each as the documentation shows it,
// so the Android test compilation checks them against the SDK's API. Nothing calls them; DocumentationSnippetsTest
// checks that every Kotlin block of the documentation is in a ReadmeSamples file.
@file:Suppress("unused")

package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.content.res.Configuration

/** Shown in README.md and docs/getting-started-android.md. */
private class ExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = CountlyConfig(this, "YOUR_APP_KEY", "https://your.countly.server")
            .setLoggingEnabled(true)
        Countly.sharedInstance().init(config)
    }
}

/** Shown in docs/getting-started-android.md. */
private fun automaticViewTrackingSample(application: Application) {
    val config = CountlyConfig(application, "YOUR_APP_KEY", "https://your.countly.server")
        .enableAutomaticViewTracking()
        .setAutomaticViewTrackingExclusions(arrayOf(SplashActivity::class.java))
    Countly.sharedInstance().init(config)
}

/** Shown in docs/getting-started-android.md. */
private class ExampleActivity : Activity() {
    override fun onStart() {
        super.onStart()
        Countly.sharedInstance().onStart(this)
    }

    override fun onStop() {
        Countly.sharedInstance().onStop()
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Countly.sharedInstance().onConfigurationChanged(newConfig)
    }
}

/** Stands for an app's splash screen, which the automatic view tracking sample leaves out. */
private class SplashActivity : Activity()
