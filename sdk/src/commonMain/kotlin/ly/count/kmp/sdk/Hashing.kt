// SHA-256 digests, computed by the platform's crypto library.
package ly.count.kmp.sdk

/** The 32-byte SHA-256 digest of [bytes]. */
internal expect fun sha256(bytes: ByteArray): ByteArray
