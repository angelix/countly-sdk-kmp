// Decompression of gzip data, so tests can check what the SDK compressed.
package ly.count.kmp.sdk

/** Returns the bytes [bytes] decompress to. They must be a complete gzip stream. */
expect fun gunzip(bytes: ByteArray): ByteArray
