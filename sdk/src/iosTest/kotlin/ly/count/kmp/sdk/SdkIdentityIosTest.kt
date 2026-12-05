// Tests that the SDK name sent with every request names the iOS platform, and that the views name it as their
// segment.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityIosTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-ios", SDK_NAME)

    @Test
    fun platformNameIsTheViewSegment() = assertEquals("iOS", PLATFORM_NAME)
}
