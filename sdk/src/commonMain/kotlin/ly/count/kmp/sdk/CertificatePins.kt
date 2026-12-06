// The certificates an app pins the SDK's server to: the certificate a server presents must be one of them, or carry
// the public key of one of them. Reads the pinned certificates from base64 DER, and the public key out of a DER
// certificate, the same way on every platform; each platform's HTTP engine asks it about the certificate a server
// presents once the system trusts that server.
package ly.count.kmp.sdk

import kotlin.io.encoding.Base64

/**
 * The pins of an SDK instance: [publicKeys], as SubjectPublicKeyInfo DER, and [certificates], as DER, that a server's
 * certificate is checked against.
 */
internal class CertificatePins(private val publicKeys: List<ByteArray>, private val certificates: List<ByteArray>) {
    /**
     * Whether [serverCertificate], the DER certificate a server presents first in its chain, carries one of the pinned
     * public keys or is one of the pinned certificates. The certificates of its issuers are not compared.
     */
    fun matches(serverCertificate: ByteArray): Boolean {
        val serverPublicKey = subjectPublicKeyInfo(serverCertificate) ?: return false
        return publicKeys.any { it.contentEquals(serverPublicKey) } || certificates.any { it.contentEquals(serverCertificate) }
    }

    companion object {
        private const val SEQUENCE = 0x30
        private const val INTEGER = 0x02
        private const val VERSION = 0xA0

        /** The fields of a tbsCertificate before its public key: serialNumber, signature, issuer, validity, subject. */
        private val FIELDS_BEFORE_THE_KEY = intArrayOf(INTEGER, SEQUENCE, SEQUENCE, SEQUENCE, SEQUENCE)

        /**
         * The pins of [publicKeyCertificates], whose public keys are pinned, and of [certificates], which are pinned
         * whole, each a base64 DER certificate; null when neither is given.
         *
         * @throws IllegalArgumentException when both are empty, or when one of them is no base64 DER certificate
         */
        fun parse(publicKeyCertificates: Array<String>?, certificates: Array<String>?): CertificatePins? {
            if (publicKeyCertificates == null && certificates == null) {
                return null
            }
            require(!publicKeyCertificates.isNullOrEmpty() || !certificates.isNullOrEmpty()) { "You must specify non-empty keys list or certs list" }

            return CertificatePins(
                publicKeyCertificates.orEmpty().map { read(it).second },
                certificates.orEmpty().map { read(it).first },
            )
        }

        /**
         * The DER of the base64 [certificate], line breaks ignored and its padding optional, and its
         * SubjectPublicKeyInfo.
         *
         * @throws IllegalArgumentException when it is no base64 DER certificate
         */
        private fun read(certificate: String): Pair<ByteArray, ByteArray> {
            val der = Base64.Mime.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(certificate)
            val publicKey = subjectPublicKeyInfo(der) ?: throw IllegalArgumentException("The pinned certificate [$certificate] is not a DER X.509 certificate")
            return der to publicKey
        }

        /**
         * The SubjectPublicKeyInfo of the DER X.509 [certificate], as the bytes the certificate holds, or null when
         * [certificate] is not a whole certificate. Only the outline up to the key is checked, not the fields' contents.
         */
        fun subjectPublicKeyInfo(certificate: ByteArray): ByteArray? {
            val whole = readElement(certificate, 0, certificate.size)
            if (whole == null || whole.tag != SEQUENCE || whole.end != certificate.size) {
                return null
            }
            val tbsCertificate = readElement(certificate, whole.contentStart, whole.end)
            if (tbsCertificate == null || tbsCertificate.tag != SEQUENCE) {
                return null
            }

            var field = readElement(certificate, tbsCertificate.contentStart, tbsCertificate.end) ?: return null
            //the version is left out of version 1 certificates
            if (field.tag == VERSION) {
                field = readElement(certificate, field.end, tbsCertificate.end) ?: return null
            }
            for (tag in FIELDS_BEFORE_THE_KEY) {
                if (field.tag != tag) {
                    return null
                }
                field = readElement(certificate, field.end, tbsCertificate.end) ?: return null
            }
            if (field.tag != SEQUENCE) {
                return null
            }
            return certificate.copyOfRange(field.start, field.end)
        }

        /** One DER element: its [tag], where its encoding [start]s, where its content starts, and where both [end]. */
        private class DerElement(val tag: Int, val start: Int, val contentStart: Int, val end: Int)

        /**
         * The DER element at [offset] of [der], which has to end by [limit]; null when no whole element is there. Only
         * definite lengths of up to four bytes are read, which are all a certificate's outline uses. The tag is read as
         * one byte: a tag of more bytes is none of the outline's, so the caller's tag check refuses its element.
         */
        private fun readElement(der: ByteArray, offset: Int, limit: Int): DerElement? {
            if (limit - offset < 2) {
                return null
            }
            val tag = der[offset].toInt() and 0xFF

            val firstLengthByte = der[offset + 1].toInt() and 0xFF
            var contentStart = offset + 2
            var length = firstLengthByte.toLong()
            if (firstLengthByte >= 0x80) {
                //the long form: the low bits count the length bytes that follow; 0x80 is the indefinite length DER has not
                val lengthBytes = firstLengthByte and 0x7F
                if (lengthBytes == 0 || lengthBytes > 4 || limit - contentStart < lengthBytes) {
                    return null
                }
                length = 0
                for (index in contentStart until contentStart + lengthBytes) {
                    length = (length shl 8) or (der[index].toLong() and 0xFF)
                }
                contentStart += lengthBytes
            }

            if (length > limit - contentStart) {
                return null
            }
            return DerElement(tag, offset, contentStart, contentStart + length.toInt())
        }
    }
}
