// Gzip compression on iOS, with the system zlib.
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
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateBound
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.z_stream

// 15 window bits, plus 16 to write a gzip header and trailer
private const val GZIP_WINDOW_BITS = 31

// zlib's default memory level, the one GZIPOutputStream uses
private const val MEMORY_LEVEL = 8

internal actual fun gzip(bytes: ByteArray): ByteArray = memScoped {
    val stream = alloc<z_stream>()
    val initResult = deflateInit2_(
        stream.ptr,
        Z_DEFAULT_COMPRESSION,
        Z_DEFLATED,
        GZIP_WINDOW_BITS,
        MEMORY_LEVEL,
        Z_DEFAULT_STRATEGY,
        ZLIB_VERSION,
        sizeOf<z_stream>().toInt(),
    )
    check(initResult == Z_OK) { "deflateInit2_ failed: $initResult" }
    try {
        // deflateBound leaves room for the whole stream, so one deflate call finishes it
        val output = ByteArray(deflateBound(stream.ptr, bytes.size.convert()).toInt())
        val result = output.usePinned { out ->
            stream.next_out = out.addressOf(0).reinterpret()
            stream.avail_out = output.size.convert()
            if (bytes.isEmpty()) {
                deflate(stream.ptr, Z_FINISH)
            } else {
                bytes.usePinned { input ->
                    stream.next_in = input.addressOf(0).reinterpret()
                    stream.avail_in = bytes.size.convert()
                    deflate(stream.ptr, Z_FINISH)
                }
            }
        }
        check(result == Z_STREAM_END) { "deflate failed: $result" }
        output.copyOf(stream.total_out.toInt())
    } finally {
        deflateEnd(stream.ptr)
    }
}
