// The push token of an Android app, as it goes to the server: the token its push provider gave, which provider that
// is, and the locale of the device, in which the server words the notifications.
package ly.count.kmp.sdk.messaging

import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.DeviceInfo
import ly.count.kmp.sdk.PushToken
import ly.count.kmp.sdk.UtilsNetworking

internal data class AndroidPushToken(val token: String, val provider: Countly.CountlyMessagingProvider) : PushToken {
    override fun requestData(deviceInfo: DeviceInfo): String =
        "&android_token=" + UtilsNetworking.urlEncodeString(token) +
            "&token_provider=" + provider +
            "&locale=" + UtilsNetworking.urlEncodeString(deviceInfo.mp.getLocale().orEmpty())
}
