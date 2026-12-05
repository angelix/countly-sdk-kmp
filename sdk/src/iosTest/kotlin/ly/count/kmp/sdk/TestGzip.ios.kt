// Decompression of gzip data on iOS with zlib, for tests.
package ly.count.kmp.sdk

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

actual fun gunzip(bytes: ByteArray): ByteArray = memScoped {
    val stream = alloc<z_stream>()
    // 31 = 15 window bits + 16 to expect a gzip header and trailer
    check(inflateInit2_(stream.ptr, 31, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK) { "inflateInit2_ failed" }
    try {
        val output = mutableListOf<Byte>()
        val chunk = ByteArray(16 * 1024)
        bytes.usePinned { input ->
            stream.next_in = input.addressOf(0).reinterpret()
            stream.avail_in = bytes.size.convert()
            do {
                val result = chunk.usePinned { out ->
                    stream.next_out = out.addressOf(0).reinterpret()
                    stream.avail_out = chunk.size.convert()
                    inflate(stream.ptr, Z_NO_FLUSH)
                }
                check(result == Z_OK || result == Z_STREAM_END) { "inflate failed: $result" }
                val produced = chunk.size - stream.avail_out.toInt()
                for (index in 0 until produced) output += chunk[index]
            } while (result != Z_STREAM_END)
        }
        output.toByteArray()
    } finally {
        inflateEnd(stream.ptr)
    }
}
