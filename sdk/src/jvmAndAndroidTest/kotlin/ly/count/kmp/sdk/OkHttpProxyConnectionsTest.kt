// Checks on the OkHttp engine that a client never sends on a connection opened under another proxy setting. Ktor
// builds every OkHttp client of the process from one prototype, so the engines of the SDK share a connection pool,
// and a request must not ride a pooled connection that goes straight to the server when its client has a proxy.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OkHttpProxyConnectionsTest {
    private val proxy = TestProxy()
    private val clients = mutableListOf<HttpClient>()
    private val engines = mutableListOf<HttpClientEngine>()

    @AfterTest
    fun tearDown() {
        clients.forEach { it.close() }
        engines.forEach { it.close() }
        proxy.stop()
    }

    /** A client on an engine of its own that sends through [proxy], or without a proxy when it is null. */
    private fun client(proxy: ProxyAddress?): HttpClient {
        val settings = HttpClientSettings(5_000, proxy = proxy)
        val engine = createPlatformHttpEngine(settings).also { engines += it }
        return createHttpClient(engine, settings).also { clients += it }
    }

    /**
     * The same URL is asked for without a proxy, through an HTTP proxy, through a SOCKS proxy and without a proxy
     * again, each time by another client; the server keeps every connection open. The test proxy is the server too,
     * so a request that rode a connection of another setting would show as a request line of the wrong form on it.
     */
    @Test
    fun eachProxySetting_sendsOnConnectionsOfItsOwn() = runBlocking {
        val port = proxy.start()
        val url = "http://127.0.0.1:$port/i"
        val straight = "http GET /i HTTP/1.1"
        val throughHttpProxy = "http GET $url HTTP/1.1"

        assertEquals(200, client(null).get(url).status.value)
        assertEquals(200, client(ProxyAddress(ProxyAddress.Kind.HTTP, "127.0.0.1", port)).get(url).status.value)
        assertEquals(200, client(ProxyAddress(ProxyAddress.Kind.SOCKS, "127.0.0.1", port)).get(url).status.value)
        assertEquals(200, client(null).get(url).status.value)

        val connections = proxy.askedByConnection()
        assertEquals(listOf(throughHttpProxy), connections.single { throughHttpProxy in it }, connections.toString())
        val tunnel = connections.single { asked -> asked.any { it.startsWith("socks5 ") } }
        assertEquals(2, tunnel.size, connections.toString())
        assertTrue(tunnel[0].endsWith(" 127.0.0.1 port $port"), connections.toString())
        assertEquals(straight, tunnel[1], connections.toString())
        val withoutProxy = connections.filter { it !== tunnel && throughHttpProxy !in it }
        assertEquals(listOf(straight, straight), withoutProxy.flatten(), connections.toString())
    }
}
