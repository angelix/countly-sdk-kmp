// How the system's trust manager checks the chain of the SDK's server on Android: for the host when the TLS gives it,
// so that the app's network security config applies its rules for that host.
package ly.count.kmp.sdk

import android.net.http.X509TrustManagerExtensions
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/** Checks [chain] with [systemTrust], for [host] when it is known. */
internal fun checkSystemTrust(systemTrust: X509TrustManager, chain: Array<out X509Certificate>, authType: String?, host: String?) {
    if (host != null) {
        X509TrustManagerExtensions(systemTrust).checkServerTrusted(chain, authType, host)
    } else {
        systemTrust.checkServerTrusted(chain, authType)
    }
}
