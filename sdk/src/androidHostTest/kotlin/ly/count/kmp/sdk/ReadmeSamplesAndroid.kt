// The Kotlin samples of README.md and the Android guides that use Android's classes, each as the documentation shows
// it, so the Android test compilation checks them against the SDK's API. Nothing calls them; DocumentationSnippetsTest
// checks that every Kotlin block of the documentation is in a ReadmeSamples file. The push guide's samples use
// Firebase's classes and the native crashes sample uses the class of Countly's sdk-native library, which stand-ins
// in this source set take the place of.
@file:Suppress("unused")

package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import ly.count.android.sdknative.CountlyNative
import ly.count.kmp.sdk.messaging.CountlyConfigPush
import ly.count.kmp.sdk.messaging.CountlyPush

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

/** Shown in docs/getting-started-android.md. */
private fun nativeCrashesSample(applicationContext: Context) {
    CountlyNative.initNative(applicationContext)
}

/** Shown in docs/moving-from-the-official-sdk.md. */
private fun movingFromTheOfficialSdkSample(application: Application) {
    val config = CountlyConfig(application, "YOUR_APP_KEY", "https://your.countly.server")
        .enableMigrationFromOfficialSdk()
    Countly.sharedInstance().init(config)
}

/** Stands for an app's splash screen, which the automatic view tracking sample leaves out. */
private class SplashActivity : Activity()

/** Shown in docs/push-notifications-android.md. */
private class PushExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Android has notification channels from 8.0 on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CountlyPush.CHANNEL_ID, "Messages", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val config = CountlyConfig(this, "YOUR_APP_KEY", "https://your.countly.server")
        Countly.sharedInstance().init(config)

        val pushConfig = CountlyConfigPush(this)
            .enableRecommendedSecuritySettings(listOf(MainActivity::class.java.name))
        CountlyPush.init(pushConfig)

        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            CountlyPush.onTokenRefresh(token)
        }
    }
}

/** Shown in docs/push-notifications-android.md. */
private class ExampleMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        CountlyPush.onTokenRefresh(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val countlyMessage = CountlyPush.decodeMessage(message.data)
        if (countlyMessage == null) {
            // not a message of the Countly server: handle it as your app's own
            return
        }
        CountlyPush.displayMessage(this, countlyMessage, R.drawable.ic_notification, null)
    }
}

/** Shown in docs/push-notifications-android.md. */
private fun pushLinksSample(application: Application) {
    val pushConfig = CountlyConfigPush(application)
        .enableRecommendedSecuritySettings(listOf(MainActivity::class.java.name))
        .setAllowedIntentSchemes(listOf("https", "myapp"))
        .setNotificationButtonURLHandler { url, context ->
            // open the link in the app and return true, or return false to have the SDK open it
            false
        }
    CountlyPush.init(pushConfig)
}

/** Shown in docs/push-notifications-android.md. */
private fun showingAMessageYourselfSample(context: Context, data: Map<String, String>) {
    val message = CountlyPush.decodeMessage(data) ?: return
    // show the message your own way, then record what the user tapped
    message.recordAction(context) // the message itself
    message.recordAction(context, 1) // its first button
}

/** Shown in docs/push-notifications-android.md. */
private fun huaweiPushSample(application: Application, token: String) {
    val pushConfig = CountlyConfigPush(application)
        .setProvider(Countly.CountlyMessagingProvider.HMS)
    CountlyPush.init(pushConfig)

    // in your HmsMessageService's onNewToken
    CountlyPush.onTokenRefresh(token, Countly.CountlyMessagingProvider.HMS)
}

/** Stands for an app's main activity, which a tapped notification opens. */
private class MainActivity : Activity()

/** Stands for an app's resources, with the small icon of its notifications. */
private object R {
    object drawable {
        const val ic_notification = 0
    }
}
