// The identity this SDK reports to the Countly server with every request: its version, and a
// name that tells which platform the request came from.
package ly.count.kmp.sdk

/** The version of this SDK, sent as `sdk_version`. */
internal const val SDK_VERSION: String = "0.1.0"

/** The name of this SDK on the current platform, sent as `sdk_name`. */
internal expect val SDK_NAME: String
