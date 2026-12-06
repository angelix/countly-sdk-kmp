// The time the app's process started, which performance monitoring measures the app start from unless the app gives
// its own. Each platform reads it its own way.
package ly.count.kmp.sdk

/** The time the app's process started, as a unix timestamp in milliseconds, or null when the platform cannot tell. */
internal expect fun processStartTimestampMs(): Long?

/**
 * Whether the app's launch began with its process, so that the app start is measured from the process start. On iOS
 * it did not when the system prewarmed the process ahead of the launch, or when the SDK started while the app was in
 * the background, as in a launch in the background.
 */
internal expect fun appLaunchMeasuredFromProcessStart(): Boolean
