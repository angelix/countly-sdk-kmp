// Tests how iOS answers NSURLSession's challenges for the SDK's connections: a server trust passes only when the
// system trusts it and the server's certificate, the first of its chain, matches the pins; other challenges are left
// to the system. Also checks that the pins an instance is configured with reach the Darwin engine it sends through.
// The trusts are built from the fixed test certificates. Evaluating a trust needs the simulator's trust service, which
// the standalone process the tests run in can not reach, so each test gives the system's answer.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.ChallengeHandler
import io.ktor.client.engine.darwin.DarwinClientEngineConfig
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.TestCertificates.ROOT
import ly.count.kmp.sdk.TestCertificates.SERVER
import ly.count.kmp.sdk.TestCertificates.SERVER_REISSUED
import platform.CoreFoundation.CFArrayAppendValue
import platform.CoreFoundation.CFArrayRef
import platform.CoreFoundation.CFArrayCreateMutable
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.CoreFoundation.kCFTypeArrayCallBacks
import platform.Foundation.NSURL
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationChallengeSenderProtocol
import platform.Foundation.NSURLAuthenticationMethodHTTPBasic
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLProtectionSpace
import platform.Foundation.NSURLProtectionSpaceHTTPS
import platform.Foundation.NSURLSessionAuthChallengeCancelAuthenticationChallenge
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.dataTaskWithURL
import platform.Security.SecCertificateCreateWithData
import platform.Security.SecCertificateRef
import platform.Security.SecPolicyCreateSSL
import platform.Security.SecTrustCreateWithCertificates
import platform.Security.SecTrustRef
import platform.Security.SecTrustRefVar
import platform.Security.errSecSuccess
import platform.darwin.NSObject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalForeignApi::class)
class ServerTrustEvaluatorTest {
    /** The certificate of the base64 DER [base64]. */
    private fun certificate(base64: String): SecCertificateRef {
        val der = TestCertificates.der(base64)
        val data = der.usePinned { CFDataCreate(null, it.addressOf(0).reinterpret(), der.size.convert()) }
        try {
            return SecCertificateCreateWithData(null, data)!!
        } finally {
            CFRelease(data)
        }
    }

    /** The chain of the certificates of the base64 DER [certificates], in their order. */
    private fun chainOf(vararg certificates: String): CFArrayRef {
        val chain = CFArrayCreateMutable(null, certificates.size.convert(), kCFTypeArrayCallBacks.ptr)
        for (base64 in certificates) {
            CFArrayAppendValue(chain, certificate(base64))
        }
        return chain!!
    }

    /** A trust in the server certificate [SERVER], issued by [ROOT], for "localhost". */
    private fun serverTrust(): SecTrustRef = memScoped {
        val host = CFStringCreateWithCString(null, "localhost", kCFStringEncodingUTF8)
        val policy = SecPolicyCreateSSL(true, host)
        val trust = alloc<SecTrustRefVar>()
        check(SecTrustCreateWithCertificates(chainOf(SERVER, ROOT), policy, trust.ptr) == errSecSuccess)
        trust.value!!
    }

    /** An evaluator of the pins of [publicKeys] and [certificates], to which the system answers [systemTrusts]. */
    private fun evaluator(publicKeys: Array<String>?, certificates: Array<String>?, systemTrusts: Boolean = true) =
        ServerTrustEvaluator(CertificatePins.parse(publicKeys, certificates)!!) { systemTrusts }

    @Test
    fun pinnedCertificate_isTrusted() {
        assertTrue(evaluator(null, arrayOf(SERVER)).isTrusted(serverTrust()))
    }

    /** A public key pin takes a certificate issued again for the pinned key. */
    @Test
    fun pinnedPublicKey_isTrusted() {
        assertTrue(evaluator(arrayOf(SERVER_REISSUED), null).isTrusted(serverTrust()))
    }

    /** Only the server's certificate, the first of its chain, is compared: pins of its issuer do not match it. */
    @Test
    fun unpinnedServer_isRefused() {
        assertFalse(evaluator(arrayOf(ROOT), arrayOf(ROOT, SERVER_REISSUED)).isTrusted(serverTrust()))
    }

    /** The system's trust is checked first: a pinned server the system does not trust is refused. */
    @Test
    fun pinnedServerTheSystemDoesNotTrust_isRefused() {
        assertFalse(evaluator(arrayOf(SERVER), arrayOf(SERVER), systemTrusts = false).isTrusted(serverTrust()))
    }

    /**
     * A server trust challenge is answered with the trust when it is trusted, and cancelled when the server is not
     * pinned or the system does not trust it.
     */
    @Test
    fun serverTrust_isUsedOnlyWhenTrusted() {
        val (disposition, credential) = evaluator(null, arrayOf(SERVER)).answer(NSURLAuthenticationMethodServerTrust, serverTrust())
        assertEquals(NSURLSessionAuthChallengeUseCredential, disposition)
        assertNotNull(credential)

        val cancelled = Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>(NSURLSessionAuthChallengeCancelAuthenticationChallenge, null)
        assertEquals(cancelled, evaluator(arrayOf(ROOT), null).answer(NSURLAuthenticationMethodServerTrust, serverTrust()))
        assertEquals(cancelled, evaluator(null, arrayOf(SERVER), systemTrusts = false).answer(NSURLAuthenticationMethodServerTrust, serverTrust()))
    }

    /** The server's certificate is the first of the chain the system built; an empty chain has none. */
    @Test
    fun serverCertificate_isTheFirstOfTheChain() {
        assertContentEquals(TestCertificates.der(SERVER), serverCertificateOf(chainOf(SERVER, ROOT)))
        assertNull(serverCertificateOf(chainOf()))
    }

    /** Agrees to every challenge's answer; NSURLSession needs a sender for each challenge it makes. */
    private class Sender : NSObject(), NSURLAuthenticationChallengeSenderProtocol {
        override fun useCredential(credential: NSURLCredential, forAuthenticationChallenge: NSURLAuthenticationChallenge) {}

        override fun continueWithoutCredentialForAuthenticationChallenge(challenge: NSURLAuthenticationChallenge) {}

        override fun cancelAuthenticationChallenge(challenge: NSURLAuthenticationChallenge) {}
    }

    /** A challenge for [method] from "localhost", which carries no server trust. */
    private fun challenge(method: String?): NSURLAuthenticationChallenge = NSURLAuthenticationChallenge(
        protectionSpace = NSURLProtectionSpace(host = "localhost", port = 443, protocol = NSURLProtectionSpaceHTTPS, realm = null, authenticationMethod = method),
        proposedCredential = null,
        previousFailureCount = 0,
        failureResponse = null,
        error = null,
        sender = Sender(),
    )

    /** The answers [answer] gives to [challenge]. */
    private fun answers(challenge: NSURLAuthenticationChallenge, answer: (NSURLAuthenticationChallenge, (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit) -> Unit): List<Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>> {
        val answers = mutableListOf<Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>>()
        answer(challenge) { disposition, credential -> answers += disposition to credential }
        return answers
    }

    @Test
    fun otherChallenges_areLeftToTheSystem() {
        val evaluator = evaluator(null, arrayOf(SERVER))

        assertEquals(listOf<Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>>(NSURLSessionAuthChallengePerformDefaultHandling to null), answers(challenge(NSURLAuthenticationMethodHTTPBasic), evaluator::handleChallenge))
    }

    /** A server trust challenge without a trust to evaluate is cancelled. */
    @Test
    fun serverTrustChallengeWithoutATrust_isCancelled() {
        val evaluator = evaluator(null, arrayOf(SERVER))

        assertEquals(listOf<Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>>(NSURLSessionAuthChallengeCancelAuthenticationChallenge to null), answers(challenge(NSURLAuthenticationMethodServerTrust), evaluator::handleChallenge))
    }

    /** The challenge handler of the Darwin engine [engine], null when it leaves every challenge to the system. */
    private fun challengeHandlerOf(engine: HttpClientEngine): ChallengeHandler? = (engine.config as DarwinClientEngineConfig).challengeHandler

    /** A pinned engine answers server trust challenges through the pins; an engine without pins leaves them to the system. */
    @Test
    fun platformEngine_answersChallengesOnlyWhenPinned() {
        createPlatformHttpEngine(HttpClientSettings(30_000)).use { assertNull(challengeHandlerOf(it)) }

        createPlatformHttpEngine(HttpClientSettings(30_000, CertificatePins.parse(null, arrayOf(SERVER)))).use { engine ->
            val handler = challengeHandlerOf(engine)!!
            val session = NSURLSession.sharedSession
            val task = session.dataTaskWithURL(NSURL.URLWithString("https://localhost")!!)

            val answered = answers(challenge(NSURLAuthenticationMethodServerTrust)) { challenge, completion -> handler(session, task, challenge, completion) }
            assertEquals(listOf<Pair<NSURLSessionAuthChallengeDisposition, NSURLCredential?>>(NSURLSessionAuthChallengeCancelAuthenticationChallenge to null), answered)
        }
    }

    /** Whether an instance on the platform's engine, configured by [configure], answers challenges through pins. */
    private fun TestScope.instanceAnswersChallenges(configure: CountlyConfig.() -> Unit): Boolean {
        val config = TestUtils.createBaseConfig(testScheduler).setServerURL("https://localhost")
        config.httpEngineOverride = null
        config.configure()
        val countly = Countly().init(config)

        val answers = challengeHandlerOf(countly.connectionQueue!!.routes.current.client!!.engine) != null
        countly.halt()
        return answers
    }

    /** The pins an instance is configured with reach the engine it sends through. */
    @Test
    fun pinnedInstance_sendsThroughAPinnedEngine() = runCountlyTest {
        assertTrue(instanceAnswersChallenges { enablePublicKeyPinning(arrayOf(SERVER)) })
        assertTrue(instanceAnswersChallenges { enableCertificatePinning(arrayOf(SERVER)) })
        assertFalse(instanceAnswersChallenges {})
    }
}
