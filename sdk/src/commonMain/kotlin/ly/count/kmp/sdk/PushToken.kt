// A push token as the platform's push code hands it to the SDK, with what its provider adds to the request that
// registers it with the server. Each platform has its own: the provider and the locale on Android, the test mode on
// iOS.
package ly.count.kmp.sdk

/**
 * A push token on its way to the server. Two tokens are equal when the server would hold the same after either, which
 * tells a token the SDK registered a moment ago from one it has to register.
 */
internal interface PushToken {
    /**
     * The token's part of its request, which follows the parameters every request carries and "&token_session=1".
     * It is built when the request is queued, with what [deviceInfo] reports then.
     */
    fun requestData(deviceInfo: DeviceInfo): String
}
