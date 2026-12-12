// Checks that the push storage on iOS is the NSUserDefaults suite of its name, and that the default instance keeps
// its push consent there.
package ly.count.kmp.sdk

import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushStorageIosTest {
    private fun pushStorage(): KeyValueStorage = createPushStorage(PlatformContext())!!

    @AfterTest
    fun emptyThePushStorage() {
        pushStorage().clear()
    }

    @Test
    fun storage_isTheUserDefaultsSuiteOfItsName() {
        pushStorage().putString("k", "v")

        assertEquals("v", NSUserDefaults(suiteName = "ly.count.kmp.sdk.messaging").stringForKey("k"))
    }

    @Test
    fun defaultInstance_keepsItsPushConsentInThePushStorage() {
        val config = CountlyConfig(TestUtils.commonAppKey, TestUtils.commonURL)
            .setDeviceId(TestUtils.commonDeviceId)
            .setMetricProvider(TestMetricProvider())
        config.platformContext = testPlatformContext()
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        val countly = Countly().init(config)
        try {
            assertTrue(CountlyStore.getConsentPushNoInit(pushStorage()))
        } finally {
            countly.halt()
        }
        assertFalse(CountlyStore.getConsentPushNoInit(pushStorage()))
    }
}
