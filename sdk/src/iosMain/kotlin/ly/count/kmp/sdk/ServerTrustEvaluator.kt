// Answers NSURLSession's challenges for the SDK's connections on iOS: a server is trusted when the system trusts it
// and its own certificate, the first of its chain, carries a pinned public key or is a pinned certificate. Challenges
// of other kinds are left to the system.
package ly.count.kmp.sdk

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.convert
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFRelease
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeCancelAuthenticationChallenge
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust
import platform.Security.SecCertificateCopyData
import platform.Security.SecCertificateRef
import platform.Security.SecTrustCopyCertificateChain
import platform.Security.SecTrustEvaluateWithError
import platform.Security.SecTrustRef

/**
 * Trusts a server that the system trusts and whose certificate matches [pins]. [systemTrusts] tells whether the system
 * trusts a server trust, by default through SecTrustEvaluateWithError.
 */
@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
internal class ServerTrustEvaluator(
    private val pins: CertificatePins,
    private val systemTrusts: (SecTrustRef) -> Boolean = { trust -> SecTrustEvaluateWithError(trust, null) },
) {
    /**
     * Answers [challenge] through [completionHandler]: a server trust is used when [isTrusted] and the connection is
     * cancelled otherwise; other challenges get the system's default handling.
     */
    fun handleChallenge(challenge: NSURLAuthenticationChallenge, completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit) {
        val protectionSpace = challenge.protectionSpace
        if (protectionSpace.authenticationMethod != NSURLAuthenticationMethodServerTrust) {
            completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
            return
        }

        val trust = protectionSpace.serverTrust
        if (trust != null && isTrusted(trust)) {
            completionHandler(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialForTrust(trust))
        } else {
            completionHandler(NSURLSessionAuthChallengeCancelAuthenticationChallenge, null)
        }
    }

    /** Whether the system trusts [trust] and the certificate the server presented first matches the pins. */
    fun isTrusted(trust: SecTrustRef): Boolean {
        if (!systemTrusts(trust)) {
            return false
        }

        val chain = SecTrustCopyCertificateChain(trust) ?: return false
        try {
            if (CFArrayGetCount(chain) < 1) {
                return false
            }
            val serverCertificate: SecCertificateRef = CFArrayGetValueAtIndex(chain, 0)?.reinterpret() ?: return false
            val der = derOf(serverCertificate) ?: return false
            return pins.matches(der)
        } finally {
            CFRelease(chain)
        }
    }

    /** The DER encoding of [certificate]. */
    private fun derOf(certificate: SecCertificateRef): ByteArray? {
        val data = SecCertificateCopyData(certificate) ?: return null
        try {
            val bytes = CFDataGetBytePtr(data) ?: return null
            return bytes.reinterpret<ByteVar>().readBytes(CFDataGetLength(data).convert())
        } finally {
            CFRelease(data)
        }
    }
}
