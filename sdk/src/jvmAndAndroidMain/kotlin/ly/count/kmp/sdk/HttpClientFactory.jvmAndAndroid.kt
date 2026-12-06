// The HTTP engine of Android and the JVM: Ktor's OkHttp engine, which checks servers' certificates with the pins'
// trust manager when the instance has pins.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine =
    createOkHttpEngine(settings.pins?.let { pins -> CertificateTrustManager(pins, platformTrustManager()) })

/** An OkHttp engine checking servers' certificates with [trustManager], or with the platform's own checks without one. */
internal fun createOkHttpEngine(trustManager: X509TrustManager?): HttpClientEngine = OkHttp.create {
    if (trustManager != null) {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf(trustManager), null)
        config { sslSocketFactory(sslContext.socketFactory, trustManager) }
    }
}
