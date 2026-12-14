// The HTTP engine of Android and the JVM: Ktor's OkHttp engine, which checks servers' certificates with the pins'
// trust manager when the instance has pins, sends through the instance's proxy when it has one, and runs its calls
// on threads that leave the JVM to exit.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine =
    createOkHttpEngine(settings.pins?.let { pins -> CertificateTrustManager(pins, platformTrustManager()) }, settings.proxy)

/**
 * An OkHttp engine checking servers' certificates with [trustManager], or with the platform's own checks without one,
 * and sending every request through [proxy], or as the system's settings say without one.
 */
internal fun createOkHttpEngine(trustManager: X509TrustManager?, proxy: ProxyAddress?): HttpClientEngine = OkHttp.create {
    //the engine shuts the dispatcher's executor down when it closes
    config { dispatcher(Dispatcher(callExecutor())) }
    if (trustManager != null) {
        config { sslSocketFactory(tlsContext(trustManager).socketFactory, trustManager) }
    }
    if (proxy != null) {
        //a proxy set on the client is the only way out: OkHttp asks no proxy selector and does not connect without it
        config { proxy(javaProxy(proxy)) }
    }
}

/**
 * [proxy] as OkHttp takes it. Its address is left unresolved, so that no name is looked up here; a SOCKS proxy is
 * handed the server's host name, which it resolves itself.
 */
private fun javaProxy(proxy: ProxyAddress): Proxy {
    val type = when (proxy.kind) {
        ProxyAddress.Kind.HTTP -> Proxy.Type.HTTP
        ProxyAddress.Kind.SOCKS -> Proxy.Type.SOCKS
    }
    return Proxy(type, InetSocketAddress.createUnresolved(proxy.host, proxy.port))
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
