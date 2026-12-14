// Tests pinning over real TLS on the JVM: a local HTTPS server presents a certificate for 127.0.0.1 issued by a
// root the tests make, and the SDK's OkHttp engine sends to it only when the system trusts that certificate and it is
// pinned, by itself or by its public key. The tests trust their root in place of the system's roots, as a device would
// that has it installed; a request the server's certificate is refused for stays in the queue for a later attempt.
// The server is reached at 127.0.0.1, its only address, so that each request has one route to fail on.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.InetAddress
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLHandshakeException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class PinningTlsTest {
    private val root = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverCertificate = HeldCertificate.Builder().addSubjectAlternativeName(HOST).signedBy(root).build()

    /** The requests the server answered: their targets, and their bodies. */
    private val received = java.util.Collections.synchronizedList(mutableListOf<String>())

    private val server = MockWebServer().apply {
        useHttps(HandshakeCertificates.Builder().heldCertificate(serverCertificate).build().sslSocketFactory())
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                received += request.target + " " + request.body?.utf8()
                return MockResponse(body = TestServer.SUCCESS)
            }
        }
        start(InetAddress.getByName(HOST), 0)
    }

    /** Trusts the tests' root, as the system's trust does on a device that has it installed. */
    private val systemTrustingTheRoot = HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build().trustManager

    @AfterTest
    fun tearDown() {
        server.close()
    }

    /** The server's URL for [path]. */
    private fun url(path: String): String = "https://$HOST:${server.port}$path"

    private fun base64(certificate: X509Certificate): String = Base64.getEncoder().encodeToString(certificate.encoded)

    /** Pins to the public keys of [publicKeys] and to [certificates]. */
    private fun pins(publicKeys: List<X509Certificate> = emptyList(), certificates: List<X509Certificate> = emptyList()): CertificatePins =
        CertificatePins.parse(publicKeys.map(::base64).toTypedArray(), certificates.map(::base64).toTypedArray())!!

    /** An engine checking servers against [pins] and, as the system's trust, the tests' root. */
    private fun pinnedEngine(pins: CertificatePins): HttpClientEngine = createOkHttpEngine(CertificateTrustManager(pins, systemTrustingTheRoot), null)

    /** The status of a request to the server through [engine]. */
    private fun statusThrough(engine: HttpClientEngine): Int = runBlocking {
        createHttpClient(engine, HttpClientSettings(30_000)).use { it.get(url("/i")).status.value }
    }

    /** An instance sending to the server through [engine], sending each event as it is recorded. */
    private fun TestScope.initCountly(engine: HttpClientEngine, log: LogRecorder): Countly {
        val config = TestUtils.createBaseConfig(testScheduler).setServerURL(url("")).setEventQueueSizeToSend(1).setLogListener(log)
        config.httpEngineOverride = engine
        return Countly().init(config)
    }

    /** Runs the instance's work until [done], while the TLS exchanges run on OkHttp's threads. */
    private fun TestScope.runUntil(done: () -> Boolean) {
        val deadline = TimeSource.Monotonic.markNow() + 10.seconds
        while (!done()) {
            check(deadline.hasNotPassedNow()) { "the exchange with the server did not finish in time" }
            Thread.sleep(5)
            runCurrent()
        }
    }

    @Test
    fun pinnedServerAccepted() = runCountlyTest {
        val engine = pinnedEngine(pins(certificates = listOf(serverCertificate.certificate)))
        val countly = initCountly(engine, LogRecorder())

        countly.events().recordEvent("pinned")
        runUntil { received.any { "pinned" in it } && TestUtils.getCurrentRQ(countly).isEmpty() }

        countly.halt()
        engine.close()
    }

    @Test
    fun unpinnedServerRejectedAndRequestStaysQueued() = runCountlyTest {
        val engine = pinnedEngine(pins(certificates = listOf(root.certificate)))
        val log = LogRecorder()
        val countly = initCountly(engine, log)

        countly.events().recordEvent("unpinned")
        val failure = "[ConnectionProcessor] Got exception while trying to submit request data: "
        runUntil { log.messages(ModuleLog.LogLevel.Debug).any { it.startsWith(failure) } }

        assertEquals(0, server.requestCount)
        assertTrue(TestUtils.getCurrentRQ(countly).any { "unpinned" in it["events"].orEmpty() }, "the event request must stay queued")
        val logged = log.messages(ModuleLog.LogLevel.Debug).first { it.startsWith(failure) }
        // The JDK words the handshake's failure around the message of the pins' refusal: JDK 21 names the TLS alert,
        // (certificate_unknown), before it, and JDK 17.0.14 does not.
        assertTrue("[javax.net.ssl.SSLHandshakeException: " in logged && logged.endsWith("Public keys didn't pass checks]"), logged)
        countly.halt()
        engine.close()
    }

    /** A public key pin takes a certificate issued again for the pinned key. */
    @Test
    fun reissuedCertificateWithThePinnedKey_isAccepted() {
        val reissued = HeldCertificate.Builder().keyPair(serverCertificate.keyPair).serialNumber(99).addSubjectAlternativeName(HOST).signedBy(root).build()

        pinnedEngine(pins(publicKeys = listOf(reissued.certificate))).use { assertEquals(200, statusThrough(it)) }
        val refusal = pinnedEngine(pins(certificates = listOf(reissued.certificate))).use { engine -> assertFailsWith<SSLHandshakeException> { statusThrough(engine) } }
        // The pins' refusal is among the causes of the handshake's failure, whose own message is the JDK's wording.
        val pinsRefusal = generateSequence<Throwable>(refusal) { it.cause }.filterIsInstance<CertificateException>().single()
        assertEquals("Public keys didn't pass checks", pinsRefusal.message)
    }

    /**
     * The platform's engine checks the system's trust before the pins: a pinned server whose certificate no system root
     * issued is refused, the system's refusal wrapped in a CertificateException by the pins' check.
     */
    @Test
    fun pinnedServerTheSystemDoesNotTrust_isRefused() {
        val engine = createPlatformHttpEngine(HttpClientSettings(30_000, pins(certificates = listOf(serverCertificate.certificate))))

        val refusal = engine.use { assertFailsWith<SSLHandshakeException> { statusThrough(it) } }
        val causes = generateSequence<Throwable>(refusal) { it.cause }.toList()
        val pinsCheck = causes.singleOrNull { it.javaClass == CertificateException::class.java }
        assertTrue(pinsCheck?.cause is CertificateException, "the pins' check must have wrapped the system's refusal, found $causes")
        assertEquals(0, server.requestCount)
    }

    private companion object {
        const val HOST = "127.0.0.1"
    }
}
