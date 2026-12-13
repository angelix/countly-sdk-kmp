// The HTTP engine of iOS: Ktor's Darwin engine, which sends through NSURLSession and, when the instance has pins,
// answers its server trust challenges through them. When the instance has a proxy, the session sends through it.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.convert

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine = Darwin.create {
    val pins = settings.pins
    if (pins != null) {
        val evaluator = ServerTrustEvaluator(pins)
        // The disposition is a platform-width integer: Ktor's code shared across Apple targets of both widths types it
        // as Int, the iOS targets as Long, so it is passed on as whichever type the handler takes.
        handleChallenge { _, _, challenge, completionHandler ->
            evaluator.handleChallenge(challenge) { disposition, credential -> completionHandler(disposition.convert(), credential) }
        }
    }
    val proxy = settings.proxy
    if (proxy != null) {
        configureSession { connectionProxyDictionary = proxyDictionary(proxy) }
    }
}

/**
 * The proxy settings of a session that sends every request through [proxy]. An HTTP proxy is named for http and for
 * https requests: named for http alone, as the engine's own proxy setting names it, https requests go past it.
 */
private fun proxyDictionary(proxy: ProxyAddress): Map<Any?, *> = when (proxy.kind) {
    ProxyAddress.Kind.HTTP -> mapOf(
        "HTTPEnable" to 1,
        "HTTPProxy" to proxy.host,
        "HTTPPort" to proxy.port,
        "HTTPSEnable" to 1,
        "HTTPSProxy" to proxy.host,
        "HTTPSPort" to proxy.port,
    )
    ProxyAddress.Kind.SOCKS -> mapOf(
        "SOCKSEnable" to 1,
        "SOCKSProxy" to proxy.host,
        "SOCKSPort" to proxy.port,
    )
}
