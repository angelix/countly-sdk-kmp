// A stand-in for Firebase's messaging service in the host tests, with the two functions an app overrides, so that
// the documentation's sample of an app's service compiles without a dependency on Firebase.
package com.google.firebase.messaging

import android.app.Service
import android.content.Intent
import android.os.IBinder

open class FirebaseMessagingService : Service() {
    open fun onNewToken(token: String) {}

    open fun onMessageReceived(message: RemoteMessage) {}

    override fun onBind(intent: Intent?): IBinder? = null
}
