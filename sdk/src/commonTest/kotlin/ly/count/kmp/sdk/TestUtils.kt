// Values and helpers shared by many tests: event keys, request strings, requests too old to send, and
// the decoding of a request's parameters.
package ly.count.kmp.sdk

import io.ktor.http.parseQueryString

internal object TestUtils {
    val eKeys = arrayOf("eventKey1", "eventKey2", "eventKey3", "eventKey4", "eventKey5", "eventKey6", "eventKey7")
    val requestEntries = arrayOf("blah", "blah1", "blah2", "123", "456", "678", "890")

    /** Requests whose timestamps lie in September 2022. */
    val tooOldRequestEntries = arrayOf("&timestamp=1664273584000", "&timestamp=1664273554000", "&timestamp=1664272584000")

    /** The parameters of the stored or sent [request], decoded as the server reads them. */
    fun requestParams(request: String): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        parseQueryString(request).forEach { name, values -> params[name] = values.firstOrNull() ?: "" }
        return params
    }
}
