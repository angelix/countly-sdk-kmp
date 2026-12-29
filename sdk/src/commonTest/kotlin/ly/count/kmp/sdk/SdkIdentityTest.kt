// Tests for the SDK identity sent with every request: the platform-specific name. PublishedVersionTest tests the
// version.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertTrue

class SdkIdentityTest {
    @Test
    fun sdkNameNamesTheLanguageAndKmp() = assertTrue(SDK_NAME.startsWith("kotlin-kmp-"))
}
