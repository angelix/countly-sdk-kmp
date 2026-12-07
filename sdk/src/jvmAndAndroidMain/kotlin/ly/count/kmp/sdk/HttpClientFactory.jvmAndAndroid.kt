// The HTTP engine of Android and the JVM: Ktor's OkHttp engine, which checks servers' certificates with the pins'
// trust manager when the instance has pins, and runs its calls on threads that leave the JVM to exit.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine =
    createOkHttpEngine(settings.pins?.let { pins -> CertificateTrustManager(pins, platformTrustManager()) })

/** An OkHttp engine checking servers' certificates with [trustManager], or with the platform's own checks without one. */
internal fun createOkHttpEngine(trustManager: X509TrustManager?): HttpClientEngine = OkHttp.create {
    //the engine shuts the dispatcher's executor down when it closes
    config { dispatcher(Dispatcher(callExecutor())) }
    if (trustManager != null) {
        config { sslSocketFactory(tlsContext(trustManager).socketFactory, trustManager) }
    }
}

/** A TLS context whose connections check the server's certificates with [trustManager]. */
internal fun tlsContext(trustManager: X509TrustManager): SSLContext {
    val sslContext = SSLContext.getInstance("TLS")
    sslContext.init(null, arrayOf(trustManager), null)
    return sslContext
}

/**
 * The executor OkHttp runs the calls on, as its dispatcher's own but with daemon threads: an idle thread waits a minute
 * for the next call, and leaves the JVM to exit while it waits, as an app's main may return without halting the SDK.
 */
private fun callExecutor(): ExecutorService =
    ThreadPoolExecutor(0, Int.MAX_VALUE, 60, TimeUnit.SECONDS, SynchronousQueue()) { call ->
        Thread(call, "Countly HTTP call").apply { isDaemon = true }
    }
