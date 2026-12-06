// Runs the key-value storage contract against SharedPreferences under Robolectric, and checks the
// preference file names the default and named storages use.
package ly.count.kmp.sdk

import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

// SDK 35 is the newest Android level Robolectric runs on the JDK 17 toolchain; 36 and up need Java 21.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedPreferencesStorageTest : KeyValueStorageContractTest() {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    override fun create(namespace: String): KeyValueStorage = createKeyValueStorage(PlatformContext(context), namespace, TestUtils.commonAppKey, ModuleLog())

    @Test
    fun defaultStorageUsesBaseFile() {
        create("").putString("k", "v")
        assertEquals("v", context.getSharedPreferences("COUNTLY_KMP_STORE", Context.MODE_PRIVATE).getString("k", null))
    }

    @Test
    fun namedStorageUsesSuffixedFile() {
        create("second").putString("k", "v")
        assertEquals("v", context.getSharedPreferences("COUNTLY_KMP_STORE_second", Context.MODE_PRIVATE).getString("k", null))
    }
}
