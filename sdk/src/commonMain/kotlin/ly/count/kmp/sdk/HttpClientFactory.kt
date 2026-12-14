// The SDK's HTTP client: one Ktor client per SDK instance on the platform's engine (OkHttp on Android
// and the JVM, NSURLSession on iOS), with the timeouts its requests use unless they set their own, and the
// certificate pins the engine checks servers against.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.URLProtocol

/**
 * How the SDK's HTTP client is set up: its timeouts, the [pins] its engine checks servers against, if any, and the
 * [proxy] its engine sends every request through, if any.
 */
internal class HttpClientSettings(val requestTimeoutMillis: Int, val pins: CertificatePins? = null, val proxy: ProxyAddress? = null)

/**
 * The engine of the platform's HTTP stack, set up from [settings]. With pins, it sends only to a server the system
 * trusts and whose certificate matches them.
 */
internal expect fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine

/**
 * A client sending through [engine]. Closing the client leaves the engine open; its owner closes it.
 * Every answer is returned, whatever its status, for the SDK to judge. With pins, it sends over https only.
 */
internal fun createHttpClient(engine: HttpClientEngine, settings: HttpClientSettings): HttpClient = HttpClient(engine) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = settings.requestTimeoutMillis.toLong()
        socketTimeoutMillis = settings.requestTimeoutMillis.toLong()
    }
    if (settings.pins != null) {
        install(HttpsOnly)
    }
}

/**
 * Refuses every request, a redirected one included, that is not sent over https: the engine checks the server against
 * the pins during the TLS handshake, which a plain http request does not make.
 */
private val HttpsOnly = createClientPlugin("HttpsOnly") {
    on(SendingRequest) { request, _ ->
        check(request.url.protocol == URLProtocol.HTTPS) {
            "certificate or public key pinning is configured, which needs https, a [${request.url.protocol.name}] request is refused"
        }
    }
}

/** A server's answer: its status code and its body as text. */
internal class HttpResponseData(val statusCode: Int, val body: String)
