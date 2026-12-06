// Tests for the trust manager that pins the SDK's connections on the JVM and Android, called directly: the chains it
// refuses before checking anything, the checks it leaves unsupported, and the host-aware check Android's TLS looks up
// by name. Its checks over real TLS are in PinningTlsTest.
package ly.count.kmp.sdk

import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.lang.reflect.Modifier
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CertificateTrustManagerTest {
    private val root = HeldCertificate.Builder().certificateAuthority(0).build()
    private val server = HeldCertificate.Builder().addSubjectAlternativeName("localhost").signedBy(root).build()
    private val chain = arrayOf(server.certificate, root.certificate)

    /** Trusts the tests' root, as the system's trust does on a device that has it installed. */
    private val systemTrustingTheRoot = HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build().trustManager

    /** A trust manager pinned to the certificate [pinned]. */
    private fun trustManager(pinned: X509Certificate): CertificateTrustManager =
        CertificateTrustManager(CertificatePins.parse(null, arrayOf(Base64.getEncoder().encodeToString(pinned.encoded)))!!, systemTrustingTheRoot)

    @Test
    fun emptyOrNullChain_isRefused() {
        val trustManager = trustManager(server.certificate)

        for (chain in listOf(null, emptyArray<X509Certificate>())) {
            val ex = assertFailsWith<IllegalArgumentException> { trustManager.checkServerTrusted(chain, "ECDHE_ECDSA") }
            assertEquals("PublicKeyManager: X509Certificate array is null or empty", ex.message)
            assertFailsWith<IllegalArgumentException> { trustManager.checkServerTrusted(chain, "ECDHE_ECDSA", "localhost") }
        }
    }

    /** Only the server's certificate, the first of its chain, is compared with the pins. */
    @Test
    fun serverCertificate_isComparedWithThePins() {
        trustManager(server.certificate).checkServerTrusted(chain, "ECDHE_ECDSA")

        val ex = assertFailsWith<CertificateException> { trustManager(root.certificate).checkServerTrusted(chain, "ECDHE_ECDSA") }
        assertEquals("Public keys didn't pass checks", ex.message)
    }

    /** A chain the system does not trust is refused, though its server certificate is pinned. */
    @Test
    fun chainTheSystemDoesNotTrust_isRefused() {
        val otherRoot = HeldCertificate.Builder().certificateAuthority(0).build()
        val otherServer = HeldCertificate.Builder().addSubjectAlternativeName("localhost").signedBy(otherRoot).build()

        val ex = assertFailsWith<CertificateException> {
            trustManager(otherServer.certificate).checkServerTrusted(arrayOf(otherServer.certificate, otherRoot.certificate), "ECDHE_ECDSA")
        }
        assertTrue(ex.cause is CertificateException, "the system's refusal must be the cause, found [${ex.cause}]")
    }

    /**
     * Android's TLS looks the host-aware check up by its name and parameter types and calls it with the host; on the
     * JVM it checks as the check without a host does.
     */
    @Test
    fun hostAwareCheck_isTheOneAndroidLooksUp() {
        val method = CertificateTrustManager::class.java.getMethod("checkServerTrusted", Array<X509Certificate>::class.java, String::class.java, String::class.java)
        assertTrue(Modifier.isPublic(method.modifiers))

        trustManager(server.certificate).checkServerTrusted(chain, "ECDHE_ECDSA", "localhost")
        val ex = assertFailsWith<CertificateException> { trustManager(root.certificate).checkServerTrusted(chain, "ECDHE_ECDSA", "localhost") }
        assertEquals("Public keys didn't pass checks", ex.message)
    }

    @Test
    fun clientCertificates_areNotChecked() {
        val ex = assertFailsWith<UnsupportedOperationException> { trustManager(server.certificate).checkClientTrusted(chain, "ECDHE_ECDSA") }
        assertEquals("checkClientTrusted: Not supported yet.", ex.message)
    }

    /** The trust manager names no issuers; OkHttp reads them, so the answer is an empty list. */
    @Test
    fun acceptedIssuers_areNone() {
        assertEquals(0, trustManager(server.certificate).acceptedIssuers.size)
    }
}
