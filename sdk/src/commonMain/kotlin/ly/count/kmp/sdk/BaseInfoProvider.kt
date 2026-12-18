// The app key and server URL as the SDK's internals read them; both can change while the SDK runs. Also the onion
// URL of the server, which is set at init.
package ly.count.kmp.sdk

/** Gives the app key and server URL the SDK currently uses. */
internal interface BaseInfoProvider {
    fun getAppKey(): String

    fun getServerURL(): String

    /** The URL of the server as an onion service, which requests go to while the app chose it with its proxy; null when there is none. */
    fun getServerURLOnion(): String?
}
