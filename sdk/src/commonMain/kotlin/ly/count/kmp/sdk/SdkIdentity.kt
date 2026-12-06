// The identity this SDK reports to the Countly server with every request: its version, and a
// name that tells which platform the request came from; the name of the platform the views are recorded on; and the
// platform the feedback and rating widgets are asked for and reported from.
package ly.count.kmp.sdk

/** The version of this SDK, sent as `sdk_version`. */
internal const val SDK_VERSION: String = "0.1.0"

/** The name of this SDK on the current platform, sent as `sdk_name`. */
internal expect val SDK_NAME: String

/** The name of the current platform, sent as the `segment` of each view. */
internal expect val PLATFORM_NAME: String

/** The name of the current platform the feedback and rating widgets name, sent as their `platform`. */
internal expect val WIDGET_PLATFORM: String
