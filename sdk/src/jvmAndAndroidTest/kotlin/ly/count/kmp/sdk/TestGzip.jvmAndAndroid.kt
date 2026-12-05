// Decompression of gzip data on Android and the JVM, for tests.
package ly.count.kmp.sdk

import java.util.zip.GZIPInputStream

actual fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
