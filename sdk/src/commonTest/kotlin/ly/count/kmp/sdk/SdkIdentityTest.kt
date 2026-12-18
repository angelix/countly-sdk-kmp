// Tests for the SDK identity sent with every request: the version and the platform-specific name.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SdkIdentityTest {
    @Test
    fun sdkVersionIsOwnVersion() = assertEquals("0.3.0", SDK_VERSION)

    @Test
    fun sdkNameNamesTheLanguageAndKmp() = assertTrue(SDK_NAME.startsWith("kotlin-kmp-"))
}
