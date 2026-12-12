// A push token for the common tests, which run without a platform's push code: its part of the token request
// names it under test_token.
package ly.count.kmp.sdk

internal data class TestPushToken(val token: String) : PushToken {
    override fun requestData(deviceInfo: DeviceInfo): String = "&test_token=$token"
}
