// A stand-in for Firebase's messaging class in the host tests. The SDK has no dependency on Firebase and finds out
// by this class's name whether the app has it. The token and `getInstance` are there for the documentation's sample,
// which asks Firebase for the push token.
package com.google.firebase.messaging

import com.google.android.gms.tasks.Task

class FirebaseMessaging {
    val token: Task<String> = Task()

    companion object {
        fun getInstance(): FirebaseMessaging = FirebaseMessaging()
    }
}
