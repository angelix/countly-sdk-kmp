// Tests for the platform SHA-256 digest.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class HashingTest {
    @Test
    fun digestOfAbc() = assertEquals(
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        UtilsNetworking.bytesToHex(sha256("abc".encodeToByteArray())),
    )

    @Test
    fun digestOfEmptyInput() = assertEquals(
        "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
        UtilsNetworking.bytesToHex(sha256(ByteArray(0))),
    )

    @Test
    fun digestOfLongInput() = assertEquals(
        "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
        UtilsNetworking.bytesToHex(sha256(ByteArray(1_000_000) { 'a'.code.toByte() })),
    )
}
