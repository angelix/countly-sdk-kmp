// Tests of the route an SDK instance sends on: the proxy text in force, what it asks for, and the HTTP client built
// for it. A change of the text builds a client on an engine of its own and closes the previous one, a text that
// cannot be read leaves the route without a client, and an engine that was handed in is never closed. A route also
// tells whether its requests go to the onion URL of the server.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RoutesTests {
    private val log = LogRecorder()
    private val logger = ModuleLog().apply { SetListener(log) }
    private val pins = CertificatePins(emptyList(), emptyList())

    /** The settings an engine was asked for, one entry per engine built. */
    private val askedFor = mutableListOf<HttpClientSettings>()
    private val engines = mutableListOf<MockEngine>()

    /** Routes that build an engine of their own for each proxy setting and close it. */
    private fun routes(proxyText: String?): Routes = Routes(
        HttpClientSettings(12_000, pins),
        { settings ->
            askedFor += settings
            MockEngine { respondOk() }.also { engines += it }
        },
        closesEngines = true,
        proxyText,
        logger,
    )

    /** An engine stays open until it is closed, which ends its job once no request runs on it. */
    private val HttpClientEngine.isOpen: Boolean
        get() = coroutineContext.job.isActive

    private val socks = ProxyAddress(ProxyAddress.Kind.SOCKS, "127.0.0.1", 9050)
    private val http = ProxyAddress(ProxyAddress.Kind.HTTP, "127.0.0.1", 8118)

    @Test
    fun start_buildsOneClientForTheText() {
        val route = routes("socks5://127.0.0.1:9050").current

        assertEquals("socks5://127.0.0.1:9050", route.proxyText)
        assertEquals(ProxySetting.Through(socks), route.setting)
        assertSame(engines.single(), route.client!!.engine)
        assertEquals(socks, askedFor.single().proxy)
        assertEquals(12_000, askedFor.single().requestTimeoutMillis)
        assertSame(pins, askedFor.single().pins)
    }

    @Test
    fun start_withoutAProxy_buildsAClientWithoutOne() {
        val route = routes(null).current

        assertNull(route.proxyText)
        assertEquals(ProxySetting.Direct, route.setting)
        assertSame(engines.single(), route.client!!.engine)
        assertNull(askedFor.single().proxy)
    }

    @Test
    fun sameText_keepsTheRoute() {
        val routes = routes("127.0.0.1:8118")
        val before = routes.current

        assertFalse(routes.setProxy("127.0.0.1:8118"))

        assertSame(before, routes.current)
        assertEquals(1, engines.size)
        assertTrue(engines.single().isOpen)
    }

    @Test
    fun otherText_buildsAClientAndClosesThePreviousEngine() {
        val routes = routes("127.0.0.1:8118")
        val before = routes.current

        assertTrue(routes.setProxy("socks5://127.0.0.1:9050"))

        val route = routes.current
        assertNotSame(before, route)
        assertEquals("socks5://127.0.0.1:9050", route.proxyText)
        assertEquals(ProxySetting.Through(socks), route.setting)
        assertEquals(listOf<ProxyAddress?>(http, socks), askedFor.map { it.proxy })
        assertSame(engines[1], route.client!!.engine)
        assertFalse(engines[0].isOpen)
        assertTrue(engines[1].isOpen)
        assertFalse(before.client!!.coroutineContext.job.isActive)
    }

    @Test
    fun noProxyAfterAProxy_buildsAClientWithoutOne() {
        val routes = routes("127.0.0.1:8118")

        assertTrue(routes.setProxy(null))

        assertNull(routes.current.proxyText)
        assertEquals(ProxySetting.Direct, routes.current.setting)
        assertEquals(listOf(http, null), askedFor.map { it.proxy })
        assertFalse(engines[0].isOpen)
    }

    @Test
    fun unusableText_hasNoClient_andLogsAnError() {
        val routes = routes("127.0.0.1:8118")

        assertTrue(routes.setProxy("not a proxy"))

        val route = routes.current
        assertEquals("not a proxy", route.proxyText)
        assertEquals(ProxySetting.Unusable, route.setting)
        assertNull(route.client)
        assertEquals(1, engines.size)
        assertFalse(engines[0].isOpen)
        assertEquals(
            listOf("[Routes] The proxy text cannot be read as host:port, http://host:port or socks5://host:port, nothing is sent until a proxy that can be read, or none, is set"),
            log.messages(ModuleLog.LogLevel.Error),
        )
    }

    @Test
    fun start_withAnUnusableText_hasNoClient_andLogsAnError() {
        val route = routes("socks5://tor").current

        assertEquals("socks5://tor", route.proxyText)
        assertEquals(ProxySetting.Unusable, route.setting)
        assertNull(route.client)
        assertTrue(engines.isEmpty())
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).size)
    }

    @Test
    fun backToUsable_buildsAClient() {
        val routes = routes("not a proxy")

        assertTrue(routes.setProxy("socks5://127.0.0.1:9050"))

        val route = routes.current
        assertEquals(ProxySetting.Through(socks), route.setting)
        assertSame(engines.single(), assertNotNull(route.client).engine)
        assertEquals(socks, askedFor.single().proxy)
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).size)
    }

    @Test
    fun engineHandedIn_isNeverClosed() {
        val handedIn = MockEngine { respondOk() }
        val routes = Routes(HttpClientSettings(12_000), { handedIn }, closesEngines = false, null, logger)
        val first = routes.current

        assertTrue(routes.setProxy("socks5://127.0.0.1:9050"))
        val second = routes.current
        routes.close()

        assertSame(handedIn, first.client!!.engine)
        assertSame(handedIn, second.client!!.engine)
        assertNotSame(first.client, second.client)
        assertTrue(handedIn.isOpen)
        assertFalse(first.client.coroutineContext.job.isActive)
        assertFalse(second.client.coroutineContext.job.isActive)
        handedIn.close()
    }

    @Test
    fun close_closesTheCurrentEngine() {
        val routes = routes("127.0.0.1:8118")

        routes.close()

        assertFalse(engines.single().isOpen)
        assertFalse(routes.current.client!!.coroutineContext.job.isActive)
    }

    /** Only a SOCKS proxy reaches an onion service, so only its route sends to the onion URL, and only when there is one. */
    @Test
    fun urlToSendTo_isTheOnionUrlOnlyThroughSocks() {
        val serverUrl = "https://server.example"
        val onionUrl = "http://serveronionaddress.onion"
        val cases = listOf(
            "socks5://127.0.0.1:9050" to onionUrl,
            "SOCKS5://tor.example:9050" to onionUrl,
            "http://127.0.0.1:8118" to serverUrl,
            "127.0.0.1:8118" to serverUrl,
            null to serverUrl,
            "" to serverUrl,
            "not a proxy" to serverUrl,
        )
        for ((proxyText, expected) in cases) {
            val route = routes(proxyText).current

            assertEquals(expected, route.urlToSendTo(serverUrl, onionUrl), "the proxy text [$proxyText]")
            assertEquals(serverUrl, route.urlToSendTo(serverUrl, null), "the proxy text [$proxyText] without an onion URL")
        }
    }

    @Test
    fun setProxy_afterClose_buildsNothing() {
        val routes = routes("127.0.0.1:8118")
        val before = routes.current
        routes.close()

        assertFalse(routes.setProxy("socks5://127.0.0.1:9050"))

        assertSame(before, routes.current)
        assertEquals(1, engines.size)
    }
}
