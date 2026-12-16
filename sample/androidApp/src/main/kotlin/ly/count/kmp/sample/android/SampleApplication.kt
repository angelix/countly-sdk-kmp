// The sample's Android application: it owns the SDK controller and the saved setup for the process's
// life, so an activity recreated on rotation finds the same controller and log. It also sets up push, which has
// to be ready in a process the system started for a message, with no activity on the screen, and Countly's
// catcher of native crashes, which catches the more the earlier it is in place.
package ly.count.kmp.sample.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.russhwolf.settings.SharedPreferencesSettings
import kotlinx.coroutines.MainScope
import ly.count.android.sdknative.CountlyNative
import ly.count.kmp.sample.PushStatus
import ly.count.kmp.sample.SampleController
import ly.count.kmp.sample.SettingsStore
import ly.count.kmp.sample.firebaseIsSetUp
import ly.count.kmp.sdk.messaging.CountlyConfigPush
import ly.count.kmp.sdk.messaging.CountlyPush
import ly.count.kmp.sdk.setApplication

class SampleApplication : Application() {
    lateinit var controller: SampleController
        private set
    lateinit var store: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        controller = SampleController(MainScope()) { config -> config.setApplication(this) }
        store = SettingsStore(SharedPreferencesSettings(getSharedPreferences("sample", MODE_PRIVATE)))
        //writes the dump of a native crash where the SDK finds it at its next start
        CountlyNative.initNative(this)
        setUpPush()
    }

    /**
     * Makes the channel the SDK posts its notifications in, initialises the SDK's push code, and asks Firebase for
     * the device's token when the app has a Firebase project.
     */
    private fun setUpPush() {
        // Android has notification channels from 8.0 on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CountlyPush.CHANNEL_ID, "Messages", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        //a tapped notification may start the sample's one activity and nothing else
        val pushConfig = CountlyConfigPush(this)
            .enableRecommendedSecuritySettings(listOf(MainActivity::class.java.name))
        CountlyPush.init(pushConfig)

        //Firebase calls the messaging service with a token only when the token is new; asking at each start hands
        //the SDK the token an earlier run was given. Without a google-services.json there is no Firebase app to ask.
        if (firebaseIsSetUp(this)) {
            askFirebaseForTheToken()
        }
    }

    //Firebase 25.1.0 deprecates the registration token for a registration by installation ID, which a Countly
    //server is not known to take; the token is what the Countly Android SDK's guide hands over.
    @Suppress("DEPRECATION")
    private fun askFirebaseForTheToken() {
        FirebaseMessaging.getInstance().token.addOnSuccessListener(::handFirebaseTokenToTheSdk)
    }
}

/** Hands the SDK the token Firebase gave the app, and tells the push section that there is one. */
internal fun handFirebaseTokenToTheSdk(token: String) {
    CountlyPush.onTokenRefresh(token)
    PushStatus.token.value = "received, " + token.take(TOKEN_PREVIEW_LENGTH) + "…"
}

/** How much of the token the push section shows: enough to tell two tokens apart. */
private const val TOKEN_PREVIEW_LENGTH = 12
