// Tests for the SDK's HTTP client: the timeouts it applies by default and that an answer with an error
// status reaches the SDK as an answer, for the SDK to classify, rather than as an exception. With certificate or
// public key pins it sends over https only, where the TLS handshake checks the server against them.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HttpClientFactoryTests {
    @Test
    fun requestsWithoutTimeoutsOfTheirOwn_useTheSettingsTimeout() = runTest {
        var timeouts: HttpTimeoutConfig? = null
        val engine = MockEngine { request ->
            timeouts = request.getCapabilityOrNull(HttpTimeoutCapability)
            respond("")
        }

        createHttpClient(engine, HttpClientSettings(12_000)).use { it.get("http://server/i") }

        assertEquals(12_000L, timeouts?.connectTimeoutMillis)
        assertEquals(12_000L, timeouts?.socketTimeoutMillis)
    }

    @Test
    fun errorStatusIsAnAnswer() = runTest {
        val engine = MockEngine { respond("down", HttpStatusCode.InternalServerError) }

        val response = createHttpClient(engine, HttpClientSettings(30_000)).use { it.get("http://server/i") }

        assertEquals(500, response.status.value)
        assertEquals("down", response.bodyAsText())
    }

    @Test
    fun withPins_aPlainHttpRequestIsRefused() = runTest {
        val sent = mutableListOf<String>()
        val engine = MockEngine { request ->
            sent += request.url.toString()
            respond("")
        }
        val certificatePins = CertificatePins.parse(null, arrayOf(TestCertificates.SERVER))
        val publicKeyPins = CertificatePins.parse(arrayOf(TestCertificates.SERVER), null)

        for (pins in listOf(certificatePins, publicKeyPins)) {
            createHttpClient(engine, HttpClientSettings(30_000, pins)).use { client ->
                assertFailsWith<IllegalStateException> { client.get("http://server/i") }
                client.get("https://server/i")
            }
        }

        assertEquals(listOf("https://server/i", "https://server/i"), sent)
    }
}
