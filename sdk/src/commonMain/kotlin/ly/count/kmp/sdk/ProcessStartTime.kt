// The time the app's process started, which performance monitoring measures the app start from unless the app gives
// its own. Each platform reads it its own way.
package ly.count.kmp.sdk

/** The time the app's process started, as a unix timestamp in milliseconds, or null when the platform cannot tell. */
internal expect fun processStartTimestampMs(): Long?
