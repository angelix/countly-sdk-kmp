// The JVM has no main thread the SDK could know of: the app's callbacks run on the thread the SDK calls them from.
package ly.count.kmp.sdk

internal actual fun runOnMainThread(block: () -> Unit) {
    block()
}
