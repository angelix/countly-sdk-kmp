// Checks the certificate chain of the SDK's server on Android and the JVM: the system has to trust it first, then the
// server's own certificate has to carry a pinned public key or be a pinned certificate. Based on OWASP's certificate
// and public key pinning guide, https://www.owasp.org/index.php/Certificate_and_Public_Key_Pinning, as the Countly
// Android SDK's is.
package ly.count.kmp.sdk

import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** Trusts a server that [systemTrust] trusts and whose certificate matches [pins]. */
internal class CertificateTrustManager(private val pins: CertificatePins, private val systemTrust: X509TrustManager) : X509TrustManager {
    /**
     * Checks [chain] as the check without a host does, with the system's check made for [host]. Android's TLS looks this
     * method up by its name and parameter types and calls it when it knows the host.
     */
    fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, host: String?) {
        performCommonChecks(chain, authType, host)
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        performCommonChecks(chain, authType, null)
    }

    private fun performCommonChecks(chain: Array<out X509Certificate>?, authType: String?, host: String?) {
        if (chain == null || chain.isEmpty()) {
            throw IllegalArgumentException("PublicKeyManager: X509Certificate array is null or empty")
        }

        try {
            checkSystemTrust(systemTrust, chain, authType, host)
        } catch (ex: Exception) {
            throw CertificateException(ex)
        }

        if (!pins.matches(chain[0].encoded)) {
            throw CertificateException("Public keys didn't pass checks")
        }
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw UnsupportedOperationException("checkClientTrusted: Not supported yet.")
    }

    /** No issuers are named; OkHttp reads them when it builds its client, so the answer is an empty list. */
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** The trust manager checking certificates against the system's trusted roots. */
internal fun platformTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance("X509")
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
}
