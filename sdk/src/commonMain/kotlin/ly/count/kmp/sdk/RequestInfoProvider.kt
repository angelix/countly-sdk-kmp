// The request settings the connection queue reads: HTTP POST forcing, crawler handling, the request
// drop age and the checksum salt.
package ly.count.kmp.sdk

/** Gives the settings that decide how requests are sent. */
internal interface RequestInfoProvider {
    fun isHttpPostForced(): Boolean

    fun isDeviceAppCrawler(): Boolean

    fun ifShouldIgnoreCrawlers(): Boolean

    fun getRequestDropAgeHours(): Int

    fun getRequestSalt(): String?
}
