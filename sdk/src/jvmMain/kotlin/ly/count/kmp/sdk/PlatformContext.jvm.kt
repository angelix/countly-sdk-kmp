// On the JVM the SDK keeps its state in files under a directory the app chooses, and reports the
// app version the app gives, since the JVM has no app version of its own to read.
package ly.count.kmp.sdk

/**
 * The JVM app's environment: [storageDirectory] holds the SDK's files, and [applicationVersion] is
 * sent as `_app_version`, or the SDK's default version when it is null.
 */
internal actual class PlatformContext(val storageDirectory: String, val applicationVersion: String? = null)
