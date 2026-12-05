// Tests that the SDK name sent with every request names the Jvm platform, and that the views name the operating
// system as their segment.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityJvmTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-jvm", SDK_NAME)

    @Test
    fun platformNameIsTheViewSegment() = assertEquals(System.getProperty("os.name"), PLATFORM_NAME)
}
