// The app key and server URL as the SDK's internals read them; both can change while the SDK runs.
package ly.count.kmp.sdk

/** Gives the app key and server URL the SDK currently uses. */
internal interface BaseInfoProvider {
    fun getAppKey(): String

    fun getServerURL(): String
}
