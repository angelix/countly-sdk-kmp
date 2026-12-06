// Tests for the pins an SDK instance checks a server's certificate against: reading the pinned certificates, reading
// the public key out of a certificate, and matching the certificate a server presents by its public key or as a
// whole, as the Countly Android SDK's CertificateTrustManager matches it.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.TestCertificates.ROOT
import ly.count.kmp.sdk.TestCertificates.SERVER
import ly.count.kmp.sdk.TestCertificates.SERVER_PUBLIC_KEY
import ly.count.kmp.sdk.TestCertificates.SERVER_REISSUED
import ly.count.kmp.sdk.TestCertificates.der
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CertificatePinsTest {
    private val server = der(SERVER)

    @Test
    fun matchingCertificatePasses() {
        assertTrue(CertificatePins.parse(null, arrayOf(SERVER))!!.matches(server))
    }

    /** A certificate pin takes only the server's own certificate: not its issuer's, nor a reissue with the same key. */
    @Test
    fun nonMatchingCertificateFails() {
        assertFalse(CertificatePins.parse(null, arrayOf(ROOT))!!.matches(server))
        assertFalse(CertificatePins.parse(null, arrayOf(SERVER_REISSUED))!!.matches(server))
    }

    /** A public key pin takes any certificate carrying the key, such as a reissue of the pinned one. */
    @Test
    fun matchingPublicKeyPasses() {
        assertTrue(CertificatePins.parse(arrayOf(SERVER_REISSUED), null)!!.matches(server))
    }

    /** The public key of the server's issuer is not the server's own. */
    @Test
    fun nonMatchingPublicKeyFails() {
        assertFalse(CertificatePins.parse(arrayOf(ROOT), null)!!.matches(server))
    }

    /** A server passes when either its public key or its certificate is pinned, by any of several pins. */
    @Test
    fun eitherPinMatching_passes() {
        assertTrue(CertificatePins.parse(arrayOf(ROOT), arrayOf(SERVER))!!.matches(server))
        assertTrue(CertificatePins.parse(arrayOf(SERVER), arrayOf(ROOT))!!.matches(server))
        assertTrue(CertificatePins.parse(arrayOf(ROOT, SERVER_REISSUED), arrayOf(ROOT))!!.matches(server))
        assertTrue(CertificatePins.parse(null, arrayOf(ROOT, SERVER))!!.matches(server))
    }

    /** A server certificate that can not be read matches nothing. */
    @Test
    fun unreadableServerCertificateFails() {
        val pins = CertificatePins.parse(arrayOf(SERVER), arrayOf(SERVER))!!

        assertFalse(pins.matches(server.copyOf(server.size - 1)))
        assertFalse(pins.matches(ByteArray(0)))
    }

    /** A pinned certificate's base64 without its padding is read, as the Android SDK's decoder reads it. */
    @Test
    fun pinWithoutPadding_isRead() {
        val unpadded = SERVER.trimEnd('=')

        assertTrue(CertificatePins.parse(arrayOf(unpadded), null)!!.matches(server))
        assertTrue(CertificatePins.parse(null, arrayOf(unpadded))!!.matches(server))
    }

    @Test
    fun spkiFromTestCertificateMatchesExpected() {
        assertContentEquals(der(SERVER_PUBLIC_KEY), CertificatePins.subjectPublicKeyInfo(server))
    }

    /** Line breaks in a pinned certificate's base64, as a PEM body has them, are ignored. */
    @Test
    fun parse_ignoresLineBreaks() {
        val pemBody = SERVER.chunked(64).joinToString("\n")

        assertTrue(CertificatePins.parse(null, arrayOf(pemBody))!!.matches(server))
        assertTrue(CertificatePins.parse(arrayOf(pemBody), null)!!.matches(server))
    }

    /** Without pinned certificates there are no pins; with only empty lists, there is nothing to check a server against. */
    @Test
    fun parse_withoutCertificates() {
        assertNull(CertificatePins.parse(null, null))
        for ((publicKeys, certificates) in listOf(emptyArray<String>() to null, null to emptyArray(), emptyArray<String>() to emptyArray<String>())) {
            val ex = assertFailsWith<IllegalArgumentException> { CertificatePins.parse(publicKeys, certificates) }
            assertEquals("You must specify non-empty keys list or certs list", ex.message)
        }
    }

    /** A pinned certificate that is no base64 DER certificate is refused, in either list. */
    @Test
    fun parse_refusesWhatIsNoCertificate() {
        for (pinned in listOf(SERVER_PUBLIC_KEY, SERVER.dropLast(8), "AAAA")) {
            val asPublicKey = assertFailsWith<IllegalArgumentException> { CertificatePins.parse(arrayOf(pinned), null) }
            assertEquals("The pinned certificate [$pinned] is not a DER X.509 certificate", asPublicKey.message)
            val asCertificate = assertFailsWith<IllegalArgumentException> { CertificatePins.parse(null, arrayOf(SERVER, pinned)) }
            assertEquals("The pinned certificate [$pinned] is not a DER X.509 certificate", asCertificate.message)
        }
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse(null, arrayOf("not-a-real-certificate")) }
    }

    /** The DER element of [tag] holding [content], its length in the short form or the one or two byte long form. */
    private fun tlv(tag: Int, vararg content: ByteArray): ByteArray {
        val body = content.fold(ByteArray(0)) { all, part -> all + part }
        val length = when {
            body.size < 0x80 -> byteArrayOf(body.size.toByte())
            body.size < 0x100 -> byteArrayOf(0x81.toByte(), body.size.toByte())
            else -> byteArrayOf(0x82.toByte(), (body.size shr 8).toByte(), body.size.toByte())
        }
        return byteArrayOf(tag.toByte()) + length + body
    }

    private val version = tlv(0xA0, tlv(0x02, byteArrayOf(2)))
    private val serial = tlv(0x02, byteArrayOf(7))
    private val sequence = tlv(0x30)
    private val publicKey = tlv(0x30, tlv(0x30, tlv(0x06, byteArrayOf(1, 2))), tlv(0x03, byteArrayOf(0, 4, 5)))

    /** A certificate whose tbsCertificate holds [fields], followed by a signature algorithm and value. */
    private fun certificate(vararg fields: ByteArray): ByteArray = tlv(0x30, tlv(0x30, *fields), sequence, tlv(0x03, byteArrayOf(0)))

    /** The public key is read with and without the optional version, past fields in each length form. */
    @Test
    fun subjectPublicKeyInfo_readsTheKeyOfAnyVersion() {
        val longIssuer = tlv(0x30, ByteArray(150))
        val longSubject = tlv(0x30, ByteArray(300))

        assertContentEquals(publicKey, CertificatePins.subjectPublicKeyInfo(certificate(version, serial, sequence, sequence, sequence, sequence, publicKey)))
        assertContentEquals(publicKey, CertificatePins.subjectPublicKeyInfo(certificate(serial, sequence, longIssuer, sequence, longSubject, publicKey)))
    }

    /** What is no certificate, or not the whole of one, has no public key to read. */
    @Test
    fun subjectPublicKeyInfo_ofWhatIsNoCertificate() {
        val whole = certificate(version, serial, sequence, sequence, sequence, sequence, publicKey)
        assertNotNull(CertificatePins.subjectPublicKeyInfo(whole))

        val notCertificates = listOf(
            ByteArray(0),
            byteArrayOf(0x30),
            whole + byteArrayOf(0),
            whole.copyOf(whole.size - 1),
            byteArrayOf(0x31) + whole.copyOfRange(1, whole.size),
            certificate(version, sequence, sequence, sequence, sequence, sequence, publicKey),
            certificate(version, serial, serial, sequence, sequence, sequence, publicKey),
            certificate(version, serial, sequence, serial, sequence, sequence, publicKey),
            certificate(version, serial, sequence, sequence, serial, sequence, publicKey),
            certificate(version, serial, sequence, sequence, sequence, serial, publicKey),
            certificate(version, serial, sequence, sequence, sequence, sequence, serial),
            certificate(version, serial, sequence, sequence, sequence, sequence),
            tlv(0x30, sequence, sequence),
            byteArrayOf(0x30, 0x80.toByte(), 0x00, 0x00),
            byteArrayOf(0x30, 0x85.toByte(), 0, 0, 0, 0, 1, 0),
            byteArrayOf(0x30, 0x84.toByte(), 0x7F, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()),
            byteArrayOf(0x3F, 0x01, 0x00),
        )
        for ((index, notCertificate) in notCertificates.withIndex()) {
            assertNull(CertificatePins.subjectPublicKeyInfo(notCertificate), "case $index")
        }
    }

    /**
     * Each case is a certificate but for one element, which a reader leaving out one of its checks would take for a
     * well-formed one: a tbsCertificate that is a SET, an indefinite length, one that read as a short length would span
     * the next 128 bytes, a length in five bytes, a public key running one byte past its tbsCertificate, and a length
     * whose bytes the input ends before.
     */
    @Test
    fun subjectPublicKeyInfo_ofACertificateWithOneMalformedElement() {
        val indefiniteLength = byteArrayOf(0x30, 0x80.toByte())
        val fiveLengthBytes = byteArrayOf(0x30, 0x85.toByte(), 0, 0, 0, 0, 0)
        val keyOneBytePastTheTbs = byteArrayOf(0x30, (publicKey.size - 1).toByte()) + publicKey.copyOfRange(2, publicKey.size)

        val malformed = listOf(
            tlv(0x30, tlv(0x31, version, serial, sequence, sequence, sequence, sequence, publicKey), sequence, tlv(0x03, byteArrayOf(0))),
            certificate(version, serial, indefiniteLength, sequence, sequence, sequence, publicKey),
            certificate(version, serial, sequence, sequence, sequence, indefiniteLength + ByteArray(0x80), publicKey),
            certificate(version, serial, fiveLengthBytes, sequence, sequence, sequence, publicKey),
            certificate(version, serial, sequence, sequence, sequence, sequence, keyOneBytePastTheTbs),
            byteArrayOf(0x30, 0x82.toByte(), 0x01),
        )
        for ((index, certificate) in malformed.withIndex()) {
            assertNull(CertificatePins.subjectPublicKeyInfo(certificate), "case $index")
        }
    }
}
