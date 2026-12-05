// Gzip compression on Android and the JVM, with java.util.zip.GZIPOutputStream.
package ly.count.kmp.sdk

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

internal actual fun gzip(bytes: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(bytes.size / 2)
    GZIPOutputStream(out).use { it.write(bytes) }
    return out.toByteArray()
}
