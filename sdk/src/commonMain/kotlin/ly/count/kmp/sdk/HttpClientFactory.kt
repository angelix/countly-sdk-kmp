// The SDK's HTTP client: one Ktor client per SDK instance on the platform's engine (OkHttp on Android
// and the JVM, NSURLSession on iOS), with the timeouts its requests use unless they set their own, and the
// certificate pins the engine checks servers against.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout

/** How the SDK's HTTP client is set up: its timeouts, and the [pins] its engine checks servers against, if any. */
internal class HttpClientSettings(val requestTimeoutMillis: Int, val pins: CertificatePins? = null)

/**
 * The engine of the platform's HTTP stack, set up from [settings]. With pins, it sends only to a server the system
 * trusts and whose certificate matches them.
 */
internal expect fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine

/**
 * A client sending through [engine]. Closing the client leaves the engine open; its owner closes it.
 * Every answer is returned, whatever its status, for the SDK to judge.
 */
internal fun createHttpClient(engine: HttpClientEngine, settings: HttpClientSettings): HttpClient = HttpClient(engine) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = settings.requestTimeoutMillis.toLong()
        socketTimeoutMillis = settings.requestTimeoutMillis.toLong()
    }
}

/** A server's answer: its status code and its body as text. */
internal class HttpResponseData(val statusCode: Int, val body: String)
