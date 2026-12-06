// On the JVM the SDK keeps its state in files under a directory the app chooses, or else under a
// directory of the app key's own in the user's home, and reports the app version the app gives,
// since the JVM has no app version of its own to read.
package ly.count.kmp.sdk

import okio.ByteString.Companion.encodeUtf8
import java.io.File

/**
 * The JVM app's environment: [storageDirectory] holds the SDK's files, or the app key's default directory when it is
 * null, and [applicationVersion] is sent as `_app_version`, or the SDK's default version when it is null.
 */
internal actual class PlatformContext(val storageDirectory: String? = null, val applicationVersion: String? = null)

internal actual fun defaultPlatformContext(): PlatformContext? = PlatformContext()

/**
 * The directory the SDK keeps [appKey]'s files in when the app chooses none: one per app key under `.countly-kmp` in
 * the user's home, so that two apps on one machine never share a device ID or send each other's requests. It is named
 * by the SHA-256 of the app key, which no app key can turn into a path elsewhere.
 */
internal fun defaultStorageDirectory(appKey: String): String =
    File(File(System.getProperty("user.home"), ".countly-kmp"), appKey.encodeUtf8().sha256().hex()).path
