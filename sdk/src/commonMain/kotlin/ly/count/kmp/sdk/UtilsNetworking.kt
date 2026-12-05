// Networking helpers: URL encoding and decoding with the rules of java.net.URLEncoder and
// URLDecoder, the SHA-256 checksum of request data, gzip compression of request bodies, and URL
// validation.
package ly.count.kmp.sdk

internal object UtilsNetworking {
    internal const val REQUEST_COMPRESSION_MIN_BYTES: Int = 1024

    // the server refuses a compressed body that is larger than this once decoded
    internal const val REQUEST_COMPRESSION_MAX_BYTES: Int = 1024 * 1024

    private const val HEX_DIGITS = "0123456789ABCDEF"

    /**
     * Encodes [givenValue] for a query string as java.net.URLEncoder does with UTF-8: letters,
     * digits and `.-*_` stay, a space becomes `+`, and every other character becomes the `%XX`
     * escapes of its UTF-8 bytes. A lone surrogate is encoded as `?`.
     */
    fun urlEncodeString(givenValue: String): String {
        val result = StringBuilder(givenValue.length)
        var index = 0
        while (index < givenValue.length) {
            val char = givenValue[index]
            when {
                char.isUnreservedInQuery() -> result.append(char)
                char == ' ' -> result.append('+')
                char.isHighSurrogate() && index + 1 < givenValue.length && givenValue[index + 1].isLowSurrogate() -> {
                    val codePoint = 0x10000 + ((char.code - 0xD800) shl 10) + (givenValue[index + 1].code - 0xDC00)
                    result.appendUtf8Escapes(codePoint)
                    index++
                }
                char.isSurrogate() -> result.appendUtf8Escapes('?'.code)
                else -> result.appendUtf8Escapes(char.code)
            }
            index++
        }
        return result.toString()
    }

    /**
     * Decodes [givenValue] as java.net.URLDecoder does with UTF-8: `+` becomes a space and each run
     * of `%XX` escapes is decoded as UTF-8 bytes. Throws IllegalArgumentException for an escape that
     * is cut short or is not hexadecimal.
     */
    fun urlDecodeString(givenValue: String): String {
        val result = StringBuilder(givenValue.length)
        var index = 0
        while (index < givenValue.length) {
            val char = givenValue[index]
            when (char) {
                '+' -> {
                    result.append(' ')
                    index++
                }
                '%' -> {
                    val bytes = ArrayList<Byte>()
                    while (index < givenValue.length && givenValue[index] == '%') {
                        if (index + 2 >= givenValue.length) {
                            throw IllegalArgumentException("URLDecoder: Incomplete trailing escape (%) pattern")
                        }
                        val high = givenValue[index + 1].digitToIntOrNull(16)
                        val low = givenValue[index + 2].digitToIntOrNull(16)
                        if (high == null || low == null) {
                            throw IllegalArgumentException(
                                "URLDecoder: Illegal hex characters in escape (%) pattern - " + givenValue.substring(index, index + 3),
                            )
                        }
                        bytes.add(((high shl 4) or low).toByte())
                        index += 3
                    }
                    result.append(bytes.toByteArray().decodeToString())
                }
                else -> {
                    result.append(char)
                    index++
                }
            }
        }
        return result.toString()
    }

    /** Builds the text of a JSON array of [args], each quoted as it is, separated by `, `. */
    fun encodedArrayBuilder(args: Array<String>): String =
        args.joinToString(separator = ", ", prefix = "[", postfix = "]") { "\"" + it + "\"" }

    /**
     * The SHA-256 checksum of the UTF-8 bytes of [toHash], in lowercase hexadecimal. Returns an empty
     * string, after logging the error, when the digest cannot be computed.
     */
    fun sha256Hash(toHash: String, L: ModuleLog): String =
        try {
            bytesToHex(sha256(toHash.encodeToByteArray()))
        } catch (e: Exception) {
            L.e("Cannot tamper-protect params", e)
            ""
        }

    /**
     * [body] compressed with gzip, for sending as the request body. Returns an empty array, meaning
     * the body is sent uncompressed, when its UTF-8 size is under [REQUEST_COMPRESSION_MIN_BYTES] or
     * over [REQUEST_COMPRESSION_MAX_BYTES], when compressing fails, or when the result is not
     * smaller than the body.
     */
    fun gzipRequestBody(body: String, L: ModuleLog): ByteArray {
        val plain = body.encodeToByteArray()
        if (plain.size < REQUEST_COMPRESSION_MIN_BYTES || plain.size > REQUEST_COMPRESSION_MAX_BYTES) {
            return ByteArray(0)
        }
        val compressed = try {
            gzip(plain)
        } catch (e: Exception) {
            L.d("[UtilsNetworking] gzipRequestBody, compressing failed, the body is sent uncompressed: [$e]")
            return ByteArray(0)
        }
        return if (compressed.size < plain.size) compressed else ByteArray(0)
    }

    /** [bytes] in lowercase hexadecimal, two digits per byte. */
    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        for (index in bytes.indices) {
            val value = bytes[index].toInt() and 0xFF
            hexChars[index * 2] = HEX_DIGITS[value ushr 4]
            hexChars[index * 2 + 1] = HEX_DIGITS[value and 0x0F]
        }
        return hexChars.concatToString().lowercase()
    }

    /**
     * True when [urlStr] is an http or https URL. The scheme is matched case-insensitively and
     * leading and trailing whitespace is ignored, as java.net.URL does.
     */
    fun isValidURL(urlStr: String?): Boolean {
        if (urlStr.isNullOrEmpty()) return false
        val url = urlStr.trim { it <= ' ' }
        return url.startsWith("http:", ignoreCase = true) || url.startsWith("https:", ignoreCase = true)
    }

    private fun Char.isUnreservedInQuery(): Boolean =
        this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this == '.' || this == '-' || this == '*' || this == '_'

    private fun StringBuilder.appendUtf8Escapes(codePoint: Int) {
        when {
            codePoint < 0x80 -> appendEscape(codePoint)
            codePoint < 0x800 -> {
                appendEscape(0xC0 or (codePoint shr 6))
                appendEscape(0x80 or (codePoint and 0x3F))
            }
            codePoint < 0x10000 -> {
                appendEscape(0xE0 or (codePoint shr 12))
                appendEscape(0x80 or ((codePoint shr 6) and 0x3F))
                appendEscape(0x80 or (codePoint and 0x3F))
            }
            else -> {
                appendEscape(0xF0 or (codePoint shr 18))
                appendEscape(0x80 or ((codePoint shr 12) and 0x3F))
                appendEscape(0x80 or ((codePoint shr 6) and 0x3F))
                appendEscape(0x80 or (codePoint and 0x3F))
            }
        }
    }

    private fun StringBuilder.appendEscape(byte: Int) {
        append('%')
        append(HEX_DIGITS[byte shr 4])
        append(HEX_DIGITS[byte and 0x0F])
    }
}
