// A stand-in for the task class of Google Play services in the host tests, with the one function the documentation's
// sample uses to get the push token from Firebase.
package com.google.android.gms.tasks

class Task<T> {
    fun addOnSuccessListener(listener: (T) -> Unit): Task<T> = this
}
