// The route an SDK instance sends its requests on: the proxy text in force, what the text asks for, the HTTP client
// built for it, and whether its requests go to the onion URL of the server. The request queue and the requests sent
// outside it read the route in force for each request; a change of the proxy text replaces it with a client on an
// engine of its own.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile

/**
 * The proxy text in force as it was set, what it asks for, and the client that sends that way. There is no client
 * while the text cannot be read as a proxy: nothing is sent then. [useOnionUrl] is the app's choice of whether the
 * requests go to the onion URL of the server.
 */
internal class Route(val proxyText: String?, val setting: ProxySetting, val client: HttpClient?, val useOnionUrl: Boolean) {
    /**
     * Where a request on this route goes: to [onionUrl] when the server has one and the app chose it for this route,
     * and otherwise to [serverUrl]. The kind of the proxy does not decide it: a SOCKS proxy need not be the one of
     * Tor, which alone reaches an onion service.
     */
    fun urlToSendTo(serverUrl: String, onionUrl: String?): String = if (onionUrl != null && useOnionUrl) onionUrl else serverUrl
}

/**
 * Keeps the route in force, starting with the one for [proxyText] and [useOnionUrl]. Each route sends through an
 * engine that [engineFor] builds from [settings] with the proxy of the route. With [closesEngines], the engine of a
 * route is closed when another route takes its place; without, the engines belong to whoever hands them out.
 */
internal class Routes(
    private val settings: HttpClientSettings,
    private val engineFor: (HttpClientSettings) -> HttpClientEngine,
    private val closesEngines: Boolean,
    proxyText: String?,
    useOnionUrl: Boolean,
    private val L: ModuleLog,
) {
    private val lock = SynchronizedObject()
    private var closed = false

    /** The route requests are sent on. A request reads it once, so that its client and its server URL belong together. */
    @Volatile
    var current: Route = open(proxyText, useOnionUrl)
        private set

    /**
     * Makes the route for [proxyText] and [useOnionUrl] the one in force, unless both are in force already. With
     * another text, the client and the engine of the previous route are closed; a request they have on its way ends
     * as it would have. With the same text, the route keeps its client and only where its requests go changes.
     *
     * @return true when the route changed
     */
    fun setProxy(proxyText: String?, useOnionUrl: Boolean = false): Boolean = synchronized(lock) {
        val previous = current
        val sameProxy = proxyText == previous.proxyText
        if (closed || (sameProxy && useOnionUrl == previous.useOnionUrl)) {
            return@synchronized false
        }
        if (sameProxy) {
            current = Route(previous.proxyText, previous.setting, previous.client, useOnionUrl)
            return@synchronized true
        }
        current = open(proxyText, useOnionUrl)
        close(previous)
        true
    }

    /** Closes the client and the engine of the route in force; no route is opened after that. */
    fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            close(current)
        }
    }

    private fun open(proxyText: String?, useOnionUrl: Boolean): Route {
        val setting = ProxySetting.read(proxyText)
        val proxy = when (setting) {
            ProxySetting.Direct -> null
            is ProxySetting.Through -> setting.address
            ProxySetting.Unusable -> {
                //the text is not logged: it may hold what its user would not share, and log lines can be gathered for the server
                L.e("[Routes] The proxy text cannot be read as host:port, http://host:port or socks5://host:port, nothing is sent until a proxy that can be read, or none, is set")
                return Route(proxyText, setting, null, useOnionUrl)
            }
        }
        val routeSettings = HttpClientSettings(settings.requestTimeoutMillis, settings.pins, proxy)
        return Route(proxyText, setting, createHttpClient(engineFor(routeSettings), routeSettings), useOnionUrl)
    }

    private fun close(route: Route) {
        val client = route.client ?: return
        client.close()
        if (closesEngines) {
            client.engine.close()
        }
    }
}
