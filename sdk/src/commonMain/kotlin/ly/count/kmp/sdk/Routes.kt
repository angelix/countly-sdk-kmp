// The route an SDK instance sends its requests on: the proxy text in force, what the text asks for, and the HTTP
// client built for it. The request queue and the requests sent outside it read the route in force for each request;
// a change of the proxy text replaces it with a client on an engine of its own.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile

/**
 * The proxy text in force as it was set, what it asks for, and the client that sends that way. There is no client
 * while the text cannot be read as a proxy: nothing is sent then.
 */
internal class Route(val proxyText: String?, val setting: ProxySetting, val client: HttpClient?) {
    /**
     * Where a request on this route goes: to [onionUrl] when the server has one and the route is a SOCKS proxy, which
     * reaches an onion service, and otherwise to [serverUrl].
     */
    fun urlToSendTo(serverUrl: String, onionUrl: String?): String {
        val throughSocks = setting is ProxySetting.Through && setting.address.kind == ProxyAddress.Kind.SOCKS
        return if (onionUrl != null && throughSocks) onionUrl else serverUrl
    }
}

/**
 * Keeps the route in force, starting with the one for [proxyText]. Each route sends through an engine that
 * [engineFor] builds from [settings] with the proxy of the route. With [closesEngines], the engine of a route is
 * closed when another route takes its place; without, the engines belong to whoever hands them out.
 */
internal class Routes(
    private val settings: HttpClientSettings,
    private val engineFor: (HttpClientSettings) -> HttpClientEngine,
    private val closesEngines: Boolean,
    proxyText: String?,
    private val L: ModuleLog,
) {
    private val lock = SynchronizedObject()
    private var closed = false

    /** The route requests are sent on. A request reads it once, so that its client and its server URL belong together. */
    @Volatile
    var current: Route = open(proxyText)
        private set

    /**
     * Makes the route for [proxyText] the one in force, unless the text is the one in force already. The client and
     * the engine of the previous route are closed; a request they have on its way ends as it would have.
     *
     * @return true when the route changed
     */
    fun setProxy(proxyText: String?): Boolean = synchronized(lock) {
        val previous = current
        if (closed || proxyText == previous.proxyText) {
            return@synchronized false
        }
        current = open(proxyText)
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

    private fun open(proxyText: String?): Route {
        val setting = ProxySetting.read(proxyText)
        val proxy = when (setting) {
            ProxySetting.Direct -> null
            is ProxySetting.Through -> setting.address
            ProxySetting.Unusable -> {
                //the text is not logged: it may hold what its user would not share, and log lines can be gathered for the server
                L.e("[Routes] The proxy text cannot be read as host:port, http://host:port or socks5://host:port, nothing is sent until a proxy that can be read, or none, is set")
                return Route(proxyText, setting, null)
            }
        }
        val routeSettings = HttpClientSettings(settings.requestTimeoutMillis, settings.pins, proxy)
        return Route(proxyText, setting, createHttpClient(engineFor(routeSettings), routeSettings))
    }

    private fun close(route: Route) {
        val client = route.client ?: return
        client.close()
        if (closesEngines) {
            client.engine.close()
        }
    }
}
