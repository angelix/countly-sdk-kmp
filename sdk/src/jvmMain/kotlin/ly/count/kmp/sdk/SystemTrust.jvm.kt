// How the system's trust manager checks the chain of the SDK's server on the JVM, whose TLS gives trust managers no
// host to check for.
package ly.count.kmp.sdk

import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/** Checks [chain] with [systemTrust]; [host], which the JVM's TLS never gives, makes no difference. */
internal fun checkSystemTrust(systemTrust: X509TrustManager, chain: Array<out X509Certificate>, authType: String?, host: String?) {
    systemTrust.checkServerTrusted(chain, authType)
}
