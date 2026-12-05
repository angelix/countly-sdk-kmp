// Tests that the SDK name sent with every request names the iOS platform.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityIosTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-ios", SDK_NAME)
}
