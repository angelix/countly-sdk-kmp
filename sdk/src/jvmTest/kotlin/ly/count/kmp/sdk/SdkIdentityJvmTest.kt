// Tests that the SDK name sent with every request names the Jvm platform.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityJvmTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-jvm", SDK_NAME)
}
