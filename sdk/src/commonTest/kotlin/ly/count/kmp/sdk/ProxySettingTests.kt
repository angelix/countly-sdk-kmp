// Tests for reading the proxy text an app gives: which texts mean no proxy, which name an HTTP or a SOCKS proxy,
// and that every other text is unusable, so that nothing is sent on a guess.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class ProxySettingTests {
    private fun http(host: String, port: Int) = ProxySetting.Through(ProxyAddress(ProxyAddress.Kind.HTTP, host, port))

    private fun socks(host: String, port: Int) = ProxySetting.Through(ProxyAddress(ProxyAddress.Kind.SOCKS, host, port))

    @Test
    fun read_cases() {
        val cases = listOf(
            //no proxy
            null to ProxySetting.Direct,
            "" to ProxySetting.Direct,
            "  " to ProxySetting.Direct,
            //an HTTP proxy, which is what a text without a scheme names
            "127.0.0.1:8118" to http("127.0.0.1", 8118),
            " 127.0.0.1:8118 " to http("127.0.0.1", 8118),
            "http://proxy.local:3128" to http("proxy.local", 3128),
            "HTTP://proxy.local:3128/" to http("proxy.local", 3128),
            "proxy-1.my_net:1" to http("proxy-1.my_net", 1),
            "http://[::1]:8080" to http("::1", 8080),
            "host:65535" to http("host", 65535),
            //a SOCKS proxy
            "socks5://127.0.0.1:9050" to socks("127.0.0.1", 9050),
            "SOCKS5://[::1]:9050" to socks("::1", 9050),
            "socks5://[fe80::1ff:fe23:4567:890a]:1080/" to socks("fe80::1ff:fe23:4567:890a", 1080),
            //a proxy that is not ready is named by a text that reads as no address
            "socks5://tor_not_ready" to ProxySetting.Unusable,
            "socks5://" to ProxySetting.Unusable,
            //no port, or not a port
            "127.0.0.1" to ProxySetting.Unusable,
            "host:" to ProxySetting.Unusable,
            "host:0" to ProxySetting.Unusable,
            "host:65536" to ProxySetting.Unusable,
            "host:99999999999" to ProxySetting.Unusable,
            "host:port" to ProxySetting.Unusable,
            "host:+80" to ProxySetting.Unusable,
            "host:-80" to ProxySetting.Unusable,
            "host:8 0" to ProxySetting.Unusable,
            //no host, or not a host
            ":80" to ProxySetting.Unusable,
            "ho st:1" to ProxySetting.Unusable,
            "host:80:90" to ProxySetting.Unusable,
            "::1:9050" to ProxySetting.Unusable,
            "[::1]" to ProxySetting.Unusable,
            "[]:1" to ProxySetting.Unusable,
            "[::1]9050" to ProxySetting.Unusable,
            "[host]:1" to ProxySetting.Unusable,
            "[::1:1" to ProxySetting.Unusable,
            //a kind of proxy the SDK does not send through
            "https://host:1" to ProxySetting.Unusable,
            "socks4://host:1" to ProxySetting.Unusable,
            "socks://host:1" to ProxySetting.Unusable,
            "://host:1" to ProxySetting.Unusable,
            //more than an address
            "user:pw@host:1" to ProxySetting.Unusable,
            "http://user@host:1" to ProxySetting.Unusable,
            "http://host:1/path" to ProxySetting.Unusable,
            "http://host:1//" to ProxySetting.Unusable,
            "host:1?x=1" to ProxySetting.Unusable,
            "host:1#a" to ProxySetting.Unusable,
            "http://http://host:1" to ProxySetting.Unusable,
        )

        for ((text, expected) in cases) {
            assertEquals(expected, ProxySetting.read(text), "the proxy text [$text]")
        }
    }
}
