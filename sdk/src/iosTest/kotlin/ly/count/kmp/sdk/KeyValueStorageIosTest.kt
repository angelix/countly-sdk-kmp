// Runs the key-value storage contract against the iOS storage, an NSUserDefaults suite per SDK
// instance, and checks the suite names the default and named storages use, and that a large value
// reaches the suite's file.
package ly.count.kmp.sdk

import platform.Foundation.NSDictionary
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSUserDefaults
import platform.Foundation.dictionaryWithContentsOfFile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class KeyValueStorageIosTest : KeyValueStorageContractTest() {
    /** Keeps this test's suites apart from every other test's, since suites outlive the test. */
    private val prefix = "test" + Uuid.random().toHexString()
    private val namespaces = mutableSetOf<String>()

    @AfterTest
    fun removeSuites() {
        namespaces.forEach { NSUserDefaults.standardUserDefaults.removePersistentDomainForName("ly.count.kmp.sdk.$it") }
    }

    override fun create(namespace: String): KeyValueStorage {
        val unique = prefix + "_" + namespace
        namespaces += unique
        return createKeyValueStorage(PlatformContext(), unique, TestUtils.commonAppKey, ModuleLog())
    }

    @Test
    fun namedStorageUsesSuffixedSuite() {
        create("second").apply { putString("k", "v"); flush() }
        assertEquals("v", NSUserDefaults(suiteName = "ly.count.kmp.sdk.${prefix}_second").stringForKey("k"))
    }

    @Test
    fun defaultStorageUsesBaseSuite() {
        val key = "test-key-$prefix"
        try {
            createKeyValueStorage(PlatformContext(), "", TestUtils.commonAppKey, ModuleLog()).apply { putString(key, "v"); flush() }
            assertEquals("v", NSUserDefaults(suiteName = "ly.count.kmp.sdk").stringForKey(key))
        } finally {
            NSUserDefaults(suiteName = "ly.count.kmp.sdk").removeObjectForKey(key)
        }
    }

    /** A request queue of 5 MB reaches the suite's file whole. */
    @Test
    fun largeValueReachesTheSuitesFile() {
        val queue = "r".repeat(5 * 1024 * 1024)
        create("large").apply { putString("queue", queue); flush() }

        val file = NSHomeDirectory() + "/Library/Preferences/ly.count.kmp.sdk.${prefix}_large.plist"
        assertEquals(queue.length, (NSDictionary.dictionaryWithContentsOfFile(file)?.get("queue") as? String)?.length)
    }

    @Test
    fun valuesOutliveTheStorage() {
        create("ns").apply { putString("k", "v"); flush() }
        assertEquals("v", create("ns").getString("k"))
    }
}
