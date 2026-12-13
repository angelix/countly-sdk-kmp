// How the SDK reaches its server, as read from the proxy text an app gives: without a proxy, through an HTTP or
// a SOCKS proxy at an address, or not at all while the text names no address the SDK can send through.
package ly.count.kmp.sdk

/** The address of a proxy and its kind. [host] is a name or an IP address, an IPv6 one without its brackets. */
internal data class ProxyAddress(val kind: Kind, val host: String, val port: Int) {
    enum class Kind { HTTP, SOCKS }
}

/** What a proxy text asks for. */
internal sealed interface ProxySetting {
    /** No proxy: the SDK connects to its server itself. */
    data object Direct : ProxySetting

    /** Every request goes through the proxy at [address]. */
    data class Through(val address: ProxyAddress) : ProxySetting

    /** The text names no proxy the SDK can send through. Nothing is sent, as sending without the proxy would give away what the proxy hides. */
    data object Unusable : ProxySetting

    companion object {
        /**
         * Reads a proxy text: null or blank is [Direct]; `host:port`, with `http://` or `socks5://` before it or
         * nothing, which means HTTP, and at most one `/` after it, is [Through]; every other text is [Unusable].
         * The host is a name, an IPv4 address or an IPv6 address in brackets, the port is 1 to 65535.
         */
        fun read(text: String?): ProxySetting {
            val trimmed = text?.trim()
            if (trimmed.isNullOrEmpty()) {
                return Direct
            }

            val schemeEnd = trimmed.indexOf("://")
            val kind = when (if (schemeEnd < 0) "http" else trimmed.substring(0, schemeEnd).lowercase()) {
                "http" -> ProxyAddress.Kind.HTTP
                "socks5" -> ProxyAddress.Kind.SOCKS
                else -> return Unusable
            }
            val hostAndPort = (if (schemeEnd < 0) trimmed else trimmed.substring(schemeEnd + 3)).removeSuffix("/")
            val address = readAddress(kind, hostAndPort) ?: return Unusable
            return Through(address)
        }

        /** The address of the [kind] of proxy that [hostAndPort] names, or null when it is not a host and a port. */
        private fun readAddress(kind: ProxyAddress.Kind, hostAndPort: String): ProxyAddress? {
            val host: String
            val portText: String
            if (hostAndPort.startsWith("[")) {
                val hostEnd = hostAndPort.indexOf(']')
                if (hostEnd < 0 || hostAndPort.getOrNull(hostEnd + 1) != ':') {
                    return null
                }
                host = hostAndPort.substring(1, hostEnd)
                if (!host.contains(':') || !host.all { it.isHexDigit() || it == ':' || it == '.' }) {
                    return null
                }
                portText = hostAndPort.substring(hostEnd + 2)
            } else {
                val hostEnd = hostAndPort.indexOf(':')
                if (hostEnd < 0) {
                    return null
                }
                host = hostAndPort.substring(0, hostEnd)
                if (host.isEmpty() || !host.all { it.isAsciiLetter() || it.isAsciiDigit() || it == '.' || it == '-' || it == '_' }) {
                    return null
                }
                portText = hostAndPort.substring(hostEnd + 1)
            }

            if (portText.isEmpty() || !portText.all { it.isAsciiDigit() }) {
                return null
            }
            val port = portText.toIntOrNull()
            if (port == null || port !in 1..65535) {
                return null
            }
            return ProxyAddress(kind, host, port)
        }

        private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

        private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

        private fun Char.isHexDigit(): Boolean = isAsciiDigit() || this in 'a'..'f' || this in 'A'..'F'
    }
}
