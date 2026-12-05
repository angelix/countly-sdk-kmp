// Gzip compression, done by the platform's zlib.
package ly.count.kmp.sdk

/** [bytes] compressed into a complete gzip stream, at the default compression level. */
internal expect fun gzip(bytes: ByteArray): ByteArray
