// The push token of an iOS app, as it goes to the server: the device token Apple's push service gave, in hex, and the
// test mode of the app's build, by which the server knows through which of Apple's push services to reach it. An
// empty token tells the server to drop the one it has.
package ly.count.kmp.sdk.messaging

import ly.count.kmp.sdk.DeviceInfo
import ly.count.kmp.sdk.PushToken
import ly.count.kmp.sdk.UtilsNetworking

/** [testMode] is 0 for a build from the App Store, 1 for a development build and 2 for a TestFlight or ad hoc build. */
internal data class IosPushToken(val token: String, val testMode: Int) : PushToken {
    override fun requestData(deviceInfo: DeviceInfo): String =
        "&ios_token=" + UtilsNetworking.urlEncodeString(token) + "&test_mode=" + testMode
}
