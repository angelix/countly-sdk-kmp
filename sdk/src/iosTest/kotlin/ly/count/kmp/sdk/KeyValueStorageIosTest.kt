// Runs the key-value storage contract against the iOS storage, an NSUserDefaults suite per SDK
// instance, and checks the suite names the default and named storages use, and that the request queue, which
// NSUserDefaults refuses on devices from 4 MB, is kept in a file of its own in Application Support, shared by the
// storages over one suite. A store in explicit storage mode keeps the requests of a queue file it could not read at
// first. The device ID and its type have copies in files of their own, which keep the ID when the suite gives nothing,
// as before the first unlock after the device restarted.
package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSLibraryDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.chmod
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeyValueStorageIosTest : KeyValueStorageContractTest() {
    /** Keeps this test's suites apart from every other test's, since suites outlive the test. */
    private val prefix = "test" + Uuid.random().toHexString()
    private val namespaces = mutableSetOf<String>()

    @AfterTest
    fun removeSuites() {
        namespaces.forEach {
            NSUserDefaults.standardUserDefaults.removePersistentDomainForName("ly.count.kmp.sdk.$it")
            NSFileManager.defaultManager.removeItemAtPath(applicationSupport() + "/ly.count.kmp.sdk.$it", null)
            NSFileManager.defaultManager.removeItemAtPath(suiteFile(it.removePrefix(prefix + "_")), null)
        }
    }

    private fun applicationSupport(): String =
        NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String

    private fun suiteName(namespace: String): String = "ly.count.kmp.sdk.${prefix}_$namespace"

    /** The file the system keeps the suite of [namespace] in. */
    private fun suiteFile(namespace: String): String =
        (NSSearchPathForDirectoriesInDomains(NSLibraryDirectory, NSUserDomainMask, true).first() as String) + "/Preferences/${suiteName(namespace)}.plist"

    /** The file that keeps the copy of the device ID of the storage [create] gives for [namespace]. */
    private fun deviceIdFile(namespace: String): String = applicationSupport() + "/${suiteName(namespace)}/device_id"

    /** The device ID an init over the storage of [namespace] uses, with [providedId] from the app. */
    private fun deviceIdAtInit(namespace: String, providedId: String? = null): DeviceId =
        DeviceId(providedId, CountlyStore(create(namespace), ModuleLog()), ModuleLog(), OpenUDIDProvider.random)

    /** Makes the suite of [namespace] give nothing, as every suite does before the first unlock after a restart. */
    private fun emptySuite(namespace: String) {
        NSUserDefaults.standardUserDefaults.removePersistentDomainForName(suiteName(namespace))
        assertNull(NSUserDefaults(suiteName = suiteName(namespace)).stringForKey(CountlyStore.PREFERENCE_KEY_ID_ID))
    }

    /** Puts a file the app may not read where the system keeps the suite of [namespace]. */
    private fun unreadableSuiteFile(namespace: String) {
        assertTrue(NSString.create(string = "stored").writeToFile(suiteFile(namespace), true, NSUTF8StringEncoding, null))
        assertEquals(0, chmod(suiteFile(namespace), 0.toUShort()))
    }

    /** The file that keeps the request queue of the storage [create] gives for [namespace]. */
    private fun requestQueueFile(namespace: String): String = applicationSupport() + "/ly.count.kmp.sdk.${prefix}_$namespace/request_queue"

    private fun readFile(path: String): String? = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)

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

    /** A request queue of 5 MB reaches its own file whole, and the suite does not hold it. */
    @Test
    fun largeRequestQueueReachesItsFile() {
        val queue = "r".repeat(5 * 1024 * 1024)
        create("large").apply { putString(CountlyStore.REQUEST_PREFERENCE, queue); flush() }

        assertEquals(queue.length, readFile(requestQueueFile("large"))?.length)
        assertNull(NSUserDefaults(suiteName = "ly.count.kmp.sdk.${prefix}_large").stringForKey(CountlyStore.REQUEST_PREFERENCE))
    }

    @Test
    fun requestQueueIsReadFromItsFile() {
        val path = requestQueueFile("stored")
        NSFileManager.defaultManager.createDirectoryAtPath(path.substringBeforeLast('/'), true, null, null)
        NSString.create(string = "a:::b").writeToFile(path, true, NSUTF8StringEncoding, null)

        assertEquals("a:::b", create("stored").getString(CountlyStore.REQUEST_PREFERENCE))
    }

    @Test
    fun requestQueueRemovedOrCleared_leavesNoFile() {
        val storage = create("removed")
        storage.putString(CountlyStore.REQUEST_PREFERENCE, "a")
        assertTrue(storage.contains(CountlyStore.REQUEST_PREFERENCE))
        storage.remove(CountlyStore.REQUEST_PREFERENCE)
        storage.flush()
        assertFalse(storage.contains(CountlyStore.REQUEST_PREFERENCE))
        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(requestQueueFile("removed")))

        storage.putString(CountlyStore.REQUEST_PREFERENCE, "b")
        storage.putString("k", "v")
        storage.clear()
        storage.flush()
        assertNull(storage.getString(CountlyStore.REQUEST_PREFERENCE))
        assertNull(storage.getString("k"))
        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(requestQueueFile("removed")))
    }

    /** Two storages over one suite, as a stopped instance still sending and the next init, share one request queue. */
    @Test
    fun storagesOverOneSuite_shareTheRequestQueue() {
        val first = create("shared")
        val second = create("shared")

        first.putString(CountlyStore.REQUEST_PREFERENCE, "a")
        second.putString(CountlyStore.REQUEST_PREFERENCE, second.getString(CountlyStore.REQUEST_PREFERENCE) + ":::b")

        assertEquals("a:::b", first.getString(CountlyStore.REQUEST_PREFERENCE))
    }

    /**
     * In explicit storage mode too, the requests of a queue file the app may not read at first are kept: a request
     * added meanwhile joins them once the file can be read, in what the store reads and in the file after the caches
     * were written.
     */
    @Test
    fun explicitStorageMode_queueFileNotReadableAtFirst_keepsItsRequests() {
        val path = requestQueueFile("unread")
        NSFileManager.defaultManager.createDirectoryAtPath(path.substringBeforeLast('/'), true, null, null)
        NSString.create(string = "stored=1").writeToFile(path, true, NSUTF8StringEncoding, null)
        assertEquals(0, chmod(path, 0.toUShort()))
        val store = CountlyStore(create("unread"), ModuleLog(), explicitStorageMode = true)
        assertEquals(emptyList(), store.getRequests().toList())
        store.addRequest("added=1", false)

        assertEquals(0, chmod(path, (S_IRUSR or S_IWUSR).toUShort()))

        assertEquals(listOf("stored=1", "added=1"), store.getRequests().toList())
        store.addRequest("added=2", false)
        store.esWriteCacheToStorage(null)
        assertEquals("stored=1:::added=1:::added=2", readFile(path))
    }

    /** An init while the suite gives nothing goes on with the ID the SDK generated before. */
    @Test
    fun suiteThatGivesNothing_keepsTheGeneratedDeviceId() {
        val generated = deviceIdAtInit("generated").getCurrentId()

        emptySuite("generated")

        assertTrue(create("generated").contains(CountlyStore.PREFERENCE_KEY_ID_ID))
        assertEquals(generated, deviceIdAtInit("generated").getCurrentId())
    }

    /** An init while the suite gives nothing goes on with the app's ID, and knows it is the app's. */
    @Test
    fun suiteThatGivesNothing_keepsTheAppsDeviceIdAndItsType() {
        deviceIdAtInit("supplied", providedId = "user")

        emptySuite("supplied")

        val kept = deviceIdAtInit("supplied")
        assertEquals("user", kept.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, kept.getType())
    }

    /**
     * The copies are in their files as soon as the ID is set, without a flush. The simulator does not tell a file's
     * protection, so that these have none is not checked.
     */
    @Test
    fun deviceIdSet_itsCopiesAreInTheirFilesAtOnce() {
        deviceIdAtInit("copied", providedId = "user")

        assertEquals("user", readFile(deviceIdFile("copied")))
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED.name, readFile(deviceIdFile("copied") + "_type"))
    }

    /** A device ID the suite holds without a copy gets one when it is read. */
    @Test
    fun deviceIdInTheSuiteOnly_getsItsCopy() {
        create("suite-only")
        NSUserDefaults(suiteName = suiteName("suite-only")).apply {
            setObject("user", CountlyStore.PREFERENCE_KEY_ID_ID)
            setObject(DeviceIdType.DEVELOPER_SUPPLIED.name, CountlyStore.PREFERENCE_KEY_ID_TYPE)
        }

        assertEquals("user", deviceIdAtInit("suite-only").getCurrentId())

        assertEquals("user", readFile(deviceIdFile("suite-only")))
    }

    /**
     * Without a copy and with a suite the app may not read yet, the stored ID is not known: the ID generated
     * meanwhile gets no copy, which would take the stored one's place for good.
     */
    @Test
    fun suiteNotReadableYetAndNoCopy_generatedDeviceIdGetsNoCopy() {
        unreadableSuiteFile("unknown")

        deviceIdAtInit("unknown")

        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(deviceIdFile("unknown")))
    }

    /** A change of the device ID while the suite can not be read reaches the copy, and the copy counts from then on. */
    @Test
    fun suiteNotReadableYet_changedDeviceIdIsKeptInTheCopy() {
        val file = deviceIdFile("changed")
        NSFileManager.defaultManager.createDirectoryAtPath(file.substringBeforeLast('/'), true, null, null)
        NSString.create(string = "before").writeToFile(file, true, NSUTF8StringEncoding, null)
        NSString.create(string = DeviceIdType.DEVELOPER_SUPPLIED.name).writeToFile(file + "_type", true, NSUTF8StringEncoding, null)
        unreadableSuiteFile("changed")

        deviceIdAtInit("changed").changeToCustomId("after")
        NSUserDefaults(suiteName = suiteName("changed")).setObject("before", CountlyStore.PREFERENCE_KEY_ID_ID)

        assertEquals("after", readFile(file))
        assertEquals("after", deviceIdAtInit("changed").getCurrentId())
    }

    /** Forgetting the device ID, alone or with everything stored, leaves no copy of it. */
    @Test
    fun deviceIdRemovedOrCleared_leavesNoCopy() {
        val storage = create("forgotten")
        val store = CountlyStore(storage, ModuleLog())
        store.setDeviceID("user")
        assertTrue(NSFileManager.defaultManager.fileExistsAtPath(deviceIdFile("forgotten")))
        store.setDeviceID(null)
        assertNull(store.getDeviceID())
        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(deviceIdFile("forgotten")))

        store.setDeviceID("user")
        storage.clear()
        storage.flush()
        assertNull(store.getDeviceID())
        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(deviceIdFile("forgotten")))
    }

    @Test
    fun valuesOutliveTheStorage() {
        create("ns").apply { putString("k", "v"); flush() }
        assertEquals("v", create("ns").getString("k"))
    }
}
