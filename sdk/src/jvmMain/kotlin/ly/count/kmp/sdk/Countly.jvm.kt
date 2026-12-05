// The JVM's lifecycle calls: nothing reports the app's lifecycle on the JVM, so the app tells the SDK when it comes
// to the foreground and when it leaves it, as a desktop app's window gains and loses focus.
package ly.count.kmp.sdk

/**
 * Tells the SDK that the app came to the foreground. Call it with [onStop], in pairs: the app is in the foreground
 * from the first onStart until the onStop that balances every onStart before it.
 */
public fun Countly.onStart() {
    onStartFromApp(null)
}

/** Tells the SDK that the app left the foreground. Unbalanced calls are detected and ignored. */
public fun Countly.onStop() {
    onStopFromApp()
}
