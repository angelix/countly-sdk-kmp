// SHA-256 digests, computed with Okio.
package ly.count.kmp.sdk

import okio.ByteString.Companion.toByteString

/** The 32-byte SHA-256 digest of [bytes]. */
internal fun sha256(bytes: ByteArray): ByteArray = bytes.toByteString().sha256().toByteArray()
