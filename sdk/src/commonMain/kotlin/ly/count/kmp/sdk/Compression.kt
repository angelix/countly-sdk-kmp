// Gzip compression, done with Okio.
package ly.count.kmp.sdk

import okio.Buffer
import okio.GzipSink
import okio.buffer
import okio.use

/** [bytes] compressed into a complete gzip stream, at the default compression level. */
internal fun gzip(bytes: ByteArray): ByteArray {
    val compressed = Buffer()
    GzipSink(compressed).buffer().use { it.write(bytes) }
    return compressed.readByteArray()
}
