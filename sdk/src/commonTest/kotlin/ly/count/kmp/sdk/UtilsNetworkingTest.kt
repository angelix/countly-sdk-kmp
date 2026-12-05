// Tests for UtilsNetworking: URL encoding and decoding with java.net.URLEncoder/URLDecoder semantics,
// SHA-256 checksums, request body compression and URL validation.
package ly.count.kmp.sdk

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UtilsNetworkingTest {
    private val log = ModuleLog()

    @Test
    fun testIsValidUrl() {
        assertFalse(UtilsNetworking.isValidURL(""))
        assertFalse(UtilsNetworking.isValidURL(null))
        assertFalse(UtilsNetworking.isValidURL("113"))
        assertFalse(UtilsNetworking.isValidURL("sdfsdfgdg dfsd sdf dsf sdf"))
        assertFalse(UtilsNetworking.isValidURL("www.d.dd"))
        assertTrue(UtilsNetworking.isValidURL("http:/www.d.dd"))
        assertTrue(UtilsNetworking.isValidURL("http://www.d.dd"))
        assertTrue(UtilsNetworking.isValidURL("https://www.d.dd"))
    }

    @Test
    fun isValidUrlNeedsKnownScheme() {
        assertTrue(UtilsNetworking.isValidURL("HTTPS://www.d.dd"))
        assertTrue(UtilsNetworking.isValidURL(" https://www.d.dd\n"))
        assertFalse(UtilsNetworking.isValidURL("myapp://www.d.dd"))
        assertFalse(UtilsNetworking.isValidURL("://www.d.dd"))
    }

    @Test
    fun testEncodeDecode() {
        val list = arrayOf("132", "āšēŗŗ", "&#(%^$(&#^@$%$&!_)@(*#_$", " ds fdsf 8ds7f0d&)(^ F*(D&F%S( SD%(F")
        for (item in list) {
            assertEquals(item, UtilsNetworking.urlDecodeString(UtilsNetworking.urlEncodeString(item)))
        }
    }

    @Test
    fun testEncode() {
        val a = "&#(%^$(&#^@$%$&!_)@(_$"
        val b = "%26%23%28%25%5E%24%28%26%23%5E%40%24%25%24%26%21_%29%40%28_%24"
        assertEquals(b, UtilsNetworking.urlEncodeString(a))
    }

    @Test
    fun testDecode() {
        val a = "GFģšģīūŗģ($^#^$"
        val b = "GF%C4%A3%C5%A1%C4%A3%C4%AB%C5%AB%C5%97%C4%A3%28%24%5E%23%5E%24"
        assertEquals(a, UtilsNetworking.urlDecodeString(b))
    }

    @Test
    fun encodesLikeUrlEncoder() =
        assertEquals("a+b*-_.%7E%C3%BC%F0%9F%98%80%26%3D%2B%25%2F", UtilsNetworking.urlEncodeString("a b*-_.~ü😀&=+%/"))

    @Test
    fun encodesLoneSurrogateAsQuestionMark() =
        assertEquals("a%3Fb%3F", UtilsNetworking.urlEncodeString("a\uD83Db\uDE00"))

    @Test
    fun decodeInvertsEncode() {
        val random = Random(42)
        val samples = List(200) {
            CharArray(random.nextInt(1, 40)) { random.nextInt(0x20, 0xD7FF).toChar() }.concatToString()
        } + "a b*-_.~ü😀&=+%/"
        for (sample in samples) {
            assertEquals(sample, UtilsNetworking.urlDecodeString(UtilsNetworking.urlEncodeString(sample)))
        }
    }

    @Test
    fun decodeRejectsBrokenEscapes() {
        assertFailsWith<IllegalArgumentException> { UtilsNetworking.urlDecodeString("abc%") }
        assertFailsWith<IllegalArgumentException> { UtilsNetworking.urlDecodeString("abc%4") }
        assertFailsWith<IllegalArgumentException> { UtilsNetworking.urlDecodeString("abc%zz") }
    }

    @Test
    fun encodedArrayBuilder() {
        assertEquals("""["a", "b c"]""", UtilsNetworking.encodedArrayBuilder(arrayOf("a", "b c")))
        assertEquals("""["one"]""", UtilsNetworking.encodedArrayBuilder(arrayOf("one")))
    }

    @Test
    fun testSHA256() {
        val listA = arrayOf(
            "435687gyhfdgfdhg784engģšģģ€»€–’€’€’€–’€’–",
            "908hdg234-hbFDSFSREģšņēŗ",
            "908hdg sfdg 234-hbFdsfg D \"\"::$#F GF !@#$%^&*()+_ fdsh fghg",
        )
        val listB = arrayOf(
            "c641f7596a2959479d66f5b1ff9d11b5aaa24c185e27a636de242fab1e19d924",
            "3d8ad9c4c9194e2e1be44b408849bc4bad1c2624196440d016e14217ce2d5d24",
            "78cb302c277088418b8c91332eac2e336f6de107f3a336ddf05333b74778b92c",
        )
        for (a in listA.indices) {
            assertEquals(listB[a], UtilsNetworking.sha256Hash(listA[a], log))
        }
    }

    @Test
    fun sha256OfEmpty() =
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", UtilsNetworking.sha256Hash("", log))

    @Test
    fun sha256OfAbc() =
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", UtilsNetworking.sha256Hash("abc", log))

    @Test
    fun bytesToHexIsLowercase() =
        assertEquals("00ff10ab", UtilsNetworking.bytesToHex(byteArrayOf(0x00, 0xFF.toByte(), 0x10, 0xAB.toByte())))

    @Test
    fun gzipRequestBodyCompressesBodiesInRange() {
        val body = "app_key=abc&events=" + "x".repeat(2_000)
        val compressed = UtilsNetworking.gzipRequestBody(body, log)
        assertTrue(compressed.size in 1 until body.length)
        assertEquals(body, gunzip(compressed).decodeToString())
    }

    @Test
    fun gzipRequestBodySkipsSmallBodies() {
        val body = "x".repeat(UtilsNetworking.REQUEST_COMPRESSION_MIN_BYTES - 1)
        assertContentEquals(ByteArray(0), UtilsNetworking.gzipRequestBody(body, log))
        assertTrue(UtilsNetworking.gzipRequestBody("x".repeat(UtilsNetworking.REQUEST_COMPRESSION_MIN_BYTES), log).isNotEmpty())
    }

    @Test
    fun gzipRequestBodySkipsHugeBodies() {
        val body = "x".repeat(UtilsNetworking.REQUEST_COMPRESSION_MAX_BYTES + 1)
        assertContentEquals(ByteArray(0), UtilsNetworking.gzipRequestBody(body, log))
    }

    @Test
    fun gzipRequestBodyMeasuresUtf8Bytes() {
        // 400 three-byte characters are 1200 bytes, over the minimum although only 400 characters long
        val body = "€".repeat(400)
        assertEquals(body, gunzip(UtilsNetworking.gzipRequestBody(body, log)).decodeToString())
    }
}
