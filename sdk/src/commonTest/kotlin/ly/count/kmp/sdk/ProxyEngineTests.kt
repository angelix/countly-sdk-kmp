// Tests that the platform's HTTP engine sends through the proxy it is given: a SOCKS proxy is handed the server's
// host name unresolved, an HTTP proxy gets http requests whole and is asked to connect for https, a redirect stays
// on the proxy, and without a proxy a request goes straight to its server. A request on its way ends as it would
// have when its engine is closed for another route. They run against a proxy on 127.0.0.1.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProxyEngineTests {
    //a name that no resolver answers, so a request for it succeeds only when a proxy is asked for it
    private val host = "sdk-test-host.invalid"

    private val proxy = TestProxy()
    private val clients = mutableListOf<HttpClient>()
    private val engines = mutableListOf<HttpClientEngine>()

    @AfterTest
    fun tearDown() {
        clients.forEach { it.close() }
        engines.forEach { it.close() }
        proxy.stop()
    }

    /** Runs [test] with the port of the started proxy, off the test scheduler: the engine and the proxy work in real time. */
    private fun runWithProxy(test: suspend (port: Int) -> Unit) = runTest {
        withContext(Dispatchers.Default) { test(proxy.start()) }
    }

    /** A client on the platform's engine that sends through [proxy], or without a proxy when it is null. */
    private fun client(proxy: ProxyAddress?): HttpClient {
        val settings = HttpClientSettings(5_000, proxy = proxy)
        val engine = createPlatformHttpEngine(settings).also { engines += it }
        return createHttpClient(engine, settings).also { clients += it }
    }

    private fun socksClient(port: Int): HttpClient = client(ProxyAddress(ProxyAddress.Kind.SOCKS, "127.0.0.1", port))

    private fun httpProxyClient(port: Int): HttpClient = client(ProxyAddress(ProxyAddress.Kind.HTTP, "127.0.0.1", port))

    /** The status of the answer to a GET of [url], or null when the request fails. */
    private suspend fun status(client: HttpClient, url: String): Int? = try {
        client.get(url).status.value
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    @Test
    fun socks_hostNameGoesToTheProxy() = runWithProxy { port ->
        val status = status(socksClient(port), "http://$host/i?a=1")

        assertEquals(listOf("socks5 name $host port 80", "http GET /i?a=1 HTTP/1.1"), proxy.asked())
        assertEquals(200, status)
    }

    /** The proxy does not answer the TLS handshake, so the request fails; what matters is what the proxy was asked. */
    @Test
    fun socks_https_hostNameGoesToTheProxy() = runWithProxy { port ->
        val status = status(socksClient(port), "https://$host/i?a=1")

        val asked = proxy.asked()
        assertTrue(asked.isNotEmpty() && asked.all { it == "socks5 name $host port 443" }, asked.toString())
        assertNull(status)
    }

    @Test
    fun httpProxy_httpRequestGoesToTheProxy() = runWithProxy { port ->
        val status = status(httpProxyClient(port), "http://$host/i?a=1")

        assertEquals(listOf("http GET http://$host/i?a=1 HTTP/1.1"), proxy.asked())
        assertEquals(200, status)
    }

    /** The proxy refuses to connect, so the request fails; what matters is that the proxy was asked. */
    @Test
    fun httpProxy_httpsRequestAsksTheProxyToConnect() = runWithProxy { port ->
        val status = status(httpProxyClient(port), "https://$host/i?a=1")

        val asked = proxy.asked()
        assertTrue(asked.isNotEmpty() && asked.all { it == "http CONNECT $host:443 HTTP/1.1" }, asked.toString())
        assertNull(status)
    }

    /** Without a proxy the request line names the path alone, as a client sends it to the server itself. */
    @Test
    fun noProxy_goesStraight() = runWithProxy { port ->
        val status = status(client(null), "http://127.0.0.1:$port/i?a=1")

        assertEquals(listOf("http GET /i?a=1 HTTP/1.1"), proxy.asked())
        assertEquals(200, status)
    }

    @Test
    fun redirect_staysOnTheHttpProxy() = runWithProxy { port ->
        val status = status(httpProxyClient(port), "http://$host/redirect")

        assertEquals(listOf("http GET http://$host/redirect HTTP/1.1", "http GET http://$host/i HTTP/1.1"), proxy.asked())
        assertEquals(200, status)
    }

    /**
     * A route is replaced while its request waits for the answer: closing the client and the engine of the route
     * lets the request end as it would have.
     */
    @Test
    fun routeChange_letsTheRequestOnItsWayEnd() = runWithProxy { port ->
        val routes = Routes(HttpClientSettings(5_000), ::createPlatformHttpEngine, closesEngines = true, null, ModuleLog())
        val answer = CompletableDeferred<Unit>()
        proxy.beforeAnswer = { answer.await() }
        try {
            coroutineScope {
                val status = async { routes.current.client!!.get("http://127.0.0.1:$port/i").status.value }
                withTimeout(5_000) {
                    while (proxy.asked().isEmpty()) {
                        delay(10)
                    }
                }

                assertTrue(routes.setProxy("socks5://127.0.0.1:$port"))
                answer.complete(Unit)

                assertEquals(200, status.await())
                assertEquals(listOf("http GET /i HTTP/1.1"), proxy.asked())
            }
        } finally {
            routes.close()
        }
    }

    /** The redirected request goes through the tunnel of the first or through one of its own, never past the proxy. */
    @Test
    fun redirect_staysOnTheSocksProxy() = runWithProxy { port ->
        val status = status(socksClient(port), "http://$host/redirect")

        val asked = proxy.asked()
        assertEquals(listOf("http GET /redirect HTTP/1.1", "http GET /i HTTP/1.1"), asked.filter { it.startsWith("http ") })
        for (connection in proxy.askedByConnection()) {
            assertEquals("socks5 name $host port 80", connection.first(), asked.toString())
        }
        assertEquals(200, status)
    }
}
