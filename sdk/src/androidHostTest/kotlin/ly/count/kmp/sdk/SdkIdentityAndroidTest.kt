// Tests that the SDK name sent with every request names the Android platform.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityAndroidTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-android", SDK_NAME)
}
