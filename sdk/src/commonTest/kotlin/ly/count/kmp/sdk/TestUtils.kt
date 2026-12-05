// Values shared by many tests: event keys, request strings and requests too old to send.
package ly.count.kmp.sdk

internal object TestUtils {
    val eKeys = arrayOf("eventKey1", "eventKey2", "eventKey3", "eventKey4", "eventKey5", "eventKey6", "eventKey7")
    val requestEntries = arrayOf("blah", "blah1", "blah2", "123", "456", "678", "890")

    /** Requests whose timestamps lie in September 2022. */
    val tooOldRequestEntries = arrayOf("&timestamp=1664273584000", "&timestamp=1664273554000", "&timestamp=1664272584000")
}
