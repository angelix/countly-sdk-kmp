// A stand-in for Firebase's message class in the host tests, with the data the documentation's sample of an app's
// messaging service hands to the SDK.
package com.google.firebase.messaging

class RemoteMessage(val data: Map<String, String>)
