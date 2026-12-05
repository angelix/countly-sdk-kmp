// SHA-256 digests on Android and the JVM, from java.security.MessageDigest.
package ly.count.kmp.sdk

import java.security.MessageDigest

internal actual fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
