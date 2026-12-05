// Tests for the platform gzip compression.
package ly.count.kmp.sdk

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class CompressionTest {
    @Test
    fun gzipRoundTrips() {
        val s = "x".repeat(5000)
        assertEquals(s, gunzip(gzip(s.encodeToByteArray())).decodeToString())
    }

    @Test
    fun gzipHasMagicHeader() {
        val compressed = gzip("hello".encodeToByteArray())
        assertEquals(0x1f.toByte(), compressed[0])
        assertEquals(0x8b.toByte(), compressed[1])
    }

    @Test
    fun gzipRoundTripsRandomBytes() {
        val bytes = Random(7).nextBytes(100_000)
        assertContentEquals(bytes, gunzip(gzip(bytes)))
    }

    @Test
    fun gzipRoundTripsEmptyInput() = assertContentEquals(ByteArray(0), gunzip(gzip(ByteArray(0))))
}
