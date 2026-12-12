// Checks under Robolectric that the push storage on Android is the SharedPreferences file of its name, apart from the
// file an SDK instance keeps its state in, and that the default instance keeps its push consent there.
package ly.count.kmp.sdk

import android.app.Application
import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushStorageAndroidTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    private fun pushStorage(): KeyValueStorage = createPushStorage(PlatformContext(application))!!

    @Test
    fun storage_isTheSharedPreferencesFileOfItsName() {
        pushStorage().putString("k", "v")

        assertEquals("v", application.getSharedPreferences("ly.count.kmp.sdk.messaging", Context.MODE_PRIVATE).getString("k", null))
    }

    @Test
    fun storage_isNotTheInstancesOwnFile() {
        pushStorage().putString("k", "v")

        assertNull(createKeyValueStorage(PlatformContext(application), "", TestUtils.commonAppKey, ModuleLog()).getString("k"))
    }

    @Test
    fun defaultInstance_keepsItsPushConsentInThePushStorage() {
        val config = CountlyConfig(application, TestUtils.commonAppKey, TestUtils.commonURL).setDeviceId(TestUtils.commonDeviceId)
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
