// On Android the app start is measured from when the SDK's Countly class was loaded, which is when the app first
// reaches the SDK, normally in its Application.onCreate as the process starts.
package ly.count.kmp.sdk

internal actual fun processStartTimestampMs(): Long? = Countly.applicationStart
