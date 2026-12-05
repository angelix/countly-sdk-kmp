// Tests for CountlyConfig on iOS, where the SDK needs nothing from the app to find its storage.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertNotNull

class CountlyConfigIosTest {
    @Test
    fun platformContextIsReadyWithoutSettings() {
        assertNotNull(CountlyConfig().platformContext)
        assertNotNull(CountlyConfig("key", "https://example.com").platformContext)
    }
}
