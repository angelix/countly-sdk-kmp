// The sample's Firebase messaging service, compiled only when the app has a google-services.json: it hands the SDK
// the device's token and the messages Firebase delivers.
package ly.count.kmp.sample.android

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import ly.count.kmp.sample.PUSH_SMALL_ICON
import ly.count.kmp.sdk.messaging.CountlyPush

class SampleMessagingService : FirebaseMessagingService() {
    //Firebase 25.1.0 deprecates the registration token for a registration by installation ID, which a Countly
    //server is not known to take; the token is what the Countly Android SDK's guide hands over.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        handFirebaseTokenToTheSdk(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val countlyMessage = CountlyPush.decodeMessage(message.data)
        if (countlyMessage == null) {
            // not a message of the Countly server: an app with messages of its own handles it here
            return
        }
        CountlyPush.displayMessage(this, countlyMessage, PUSH_SMALL_ICON, null)
    }
}
