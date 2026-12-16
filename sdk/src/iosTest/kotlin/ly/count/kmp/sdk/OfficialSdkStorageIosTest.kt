// Checks on the simulator what the migration reads of the Countly iOS SDK's storage: the queued requests of its
// file, archived here as that SDK archives them, and the device ID of the standard user defaults, with its type. A
// file the app can not read is left for a later init, and a damaged one gives no requests. Marking the storage
// removes the file, keeps the device ID and ends later reads. An init with the config's option takes the data over
// from the place the iOS SDK keeps it, also not a second time after a halt, and one without leaves it alone.
package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDictionary
import platform.Foundation.NSFileManager
import platform.Foundation.NSKeyedArchiver
import platform.Foundation.NSMutableArray
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.dictionaryWithObject
import platform.Foundation.dictionaryWithObjects
import platform.Foundation.writeToFile
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.chmod
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class OfficialSdkStorageIosTest {
    private val unique = Uuid.random().toHexString()

    /** A file and a user defaults suite of this test's own, in place of the ones the Countly iOS SDK uses. */
    private val path = NSTemporaryDirectory() + "countly-kmp-official-queue-" + unique
    private val suiteName = "ly.count.kmp.sdk.test-official-$unique"
    private val defaults = NSUserDefaults(suiteName = suiteName)

    /** The file the Countly iOS SDK keeps its request queue in, and the user defaults it keeps its device ID in. */
    private val officialPath = (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/Countly.dat"
    private val officialDefaults = NSUserDefaults.standardUserDefaults

    private val log = LogRecorder()
    private val L = ModuleLog().also { it.SetListener(log) }

    private val requests = listOf(
        "app_key=key&device_id=official-id&timestamp=1700000000001&hour=10&dow=2&tz=120&sdk_version=23.6.1&sdk_name=objc-native-ios&begin_session=1",
        "app_key=key&device_id=official-id&timestamp=1700000000002&hour=10&dow=2&tz=120&sdk_version=23.6.1&sdk_name=objc-native-ios&end_session=1",
    )

    @AfterTest
    fun removeWhatTheTestStored() {
        chmod(path, (S_IRUSR or S_IWUSR).toUShort())
        NSFileManager.defaultManager.removeItemAtPath(path, null)
        NSUserDefaults.standardUserDefaults.removePersistentDomainForName(suiteName)
        NSFileManager.defaultManager.removeItemAtPath(officialPath, null)
        listOf("kCountlyStoredDeviceIDKey", "kCountlyIsCustomDeviceIDKey", "ly.count.kmp.sdk.migrated").forEach { officialDefaults.removeObjectForKey(it) }
    }

    private fun officialStorage(): CountlyIosSdkStorage = CountlyIosSdkStorage(path, defaults, L)

    /**
     * Writes the file at [toPath] as the Countly iOS SDK does: a keyed archive of a dictionary that holds its queue, a
     * mutable array. With [crashReportCount] the dictionary also holds that count, as the archive of the iOS SDK's
     * versions that keep one does.
     */
    private fun storeQueueAsTheOfficialSdk(queued: List<Any>, toPath: String = path, crashReportCount: Int? = null) {
        val queue = NSMutableArray()
        queued.forEach { queue.addObject(it) }
        val root = if (crashReportCount == null) {
            NSDictionary.dictionaryWithObject(queue, forKey = NSString.create(string = "kCountlyQueuedRequestsPersistencyKey"))
        } else {
            NSDictionary.dictionaryWithObjects(
                listOf(queue, NSNumber(int = crashReportCount)),
                forKeys = listOf("kCountlyQueuedRequestsPersistencyKey", "kCountlyAutomaticCrashReportCountPersistencyKey"),
            )
        }
        @Suppress("DEPRECATION")
        val archive = NSKeyedArchiver.archivedDataWithRootObject(root)
        assertTrue(archive.writeToFile(toPath, true))
    }

    /** Stores the device ID as the Countly iOS SDK does, with its note of whether the app gave it. */
    private fun storeDeviceIdAsTheOfficialSdk(deviceId: String, custom: Boolean?, into: NSUserDefaults = defaults) {
        into.setObject(deviceId, forKey = "kCountlyStoredDeviceIDKey")
        custom?.let { into.setBool(it, forKey = "kCountlyIsCustomDeviceIDKey") }
    }

    private fun read(): OfficialSdkData = assertNotNull(officialStorage().read(false))

    @Test
    fun read_givesTheDeviceIdAndTheQueuedRequests() {
        storeQueueAsTheOfficialSdk(requests)
        storeDeviceIdAsTheOfficialSdk("official-id", custom = false)

        val data = read()

        assertEquals("official-id", data.deviceId)
        assertEquals(DeviceIdType.OPEN_UDID, data.deviceIdType)
        assertEquals(requests, data.requests)
        assertEquals(emptyList(), data.events)
    }

    @Test
    fun read_ofAnAppWithoutTheOfficialSdk_givesNothing() {
        val data = read()

        assertNull(data.deviceId)
        assertNull(data.deviceIdType)
        assertEquals(emptyList(), data.requests)
        assertEquals(emptyList(), data.events)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Warning))
    }

    @Test
    fun read_ofADeviceIdTheAppGave_isADeveloperSuppliedOne() {
        storeDeviceIdAsTheOfficialSdk("given-id", custom = true)

        assertEquals("given-id", read().deviceId)
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, read().deviceIdType)
    }

    @Test
    fun read_ofTheTemporaryDeviceId_isATemporaryOne() {
        storeDeviceIdAsTheOfficialSdk(DeviceId.temporaryCountlyDeviceId, custom = false)

        assertEquals(DeviceId.temporaryCountlyDeviceId, read().deviceId)
        assertEquals(DeviceIdType.TEMPORARY_ID, read().deviceIdType)
    }

    /** The iOS SDK reads a device ID without the note as one it generated. */
    @Test
    fun read_ofADeviceIdWithoutTheNoteOfWhoGaveIt_isAnSdkGeneratedOne() {
        storeDeviceIdAsTheOfficialSdk("official-id", custom = null)

        assertEquals(DeviceIdType.OPEN_UDID, assertNotNull(officialStorage().read(true)).deviceIdType)
    }

    /** As before the first unlock after the device restarted: the queue is there, so a later init takes it. */
    @Test
    fun read_ofAFileTheAppMayNotReadYet_givesNull_andLeavesTheFile() {
        storeQueueAsTheOfficialSdk(requests)
        storeDeviceIdAsTheOfficialSdk("official-id", custom = false)
        assertEquals(0, chmod(path, 0.toUShort()))

        assertNull(officialStorage().read(false))

        assertEquals(
            listOf("[OfficialSdkStorage] The official SDK's request queue file could not be read, nothing is migrated before it can be, [257]"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
        chmod(path, (S_IRUSR or S_IWUSR).toUShort())
        assertEquals(requests, read().requests)
    }

    /**
     * Whatever keeps the app from reading what is at the queue's path, the queue may be there: nothing is taken, and
     * marking, which removes what is at the path, does not follow. A directory stands for what can not be read.
     */
    @Test
    fun read_ofAQueueThatCanNotBeReadForAnotherReasonThanItsPermission_givesNull() {
        assertTrue(NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null))
        storeDeviceIdAsTheOfficialSdk("official-id", custom = false)

        assertNull(officialStorage().read(false))

        val warnings = log.messages(ModuleLog.LogLevel.Warning)
        assertEquals(1, warnings.size, "$warnings")
        assertTrue(warnings[0].startsWith("[OfficialSdkStorage] The official SDK's request queue file could not be read, nothing is migrated before it can be, ["), warnings[0])
        assertFalse(warnings[0].endsWith("[257]"), warnings[0])
    }

    @Test
    fun read_ofADamagedFile_givesNoRequests_andSaysSo() {
        assertTrue(assertNotNull(NSString.create(string = "not an archive").dataUsingEncoding(NSUTF8StringEncoding)).writeToFile(path, true))
        storeDeviceIdAsTheOfficialSdk("official-id", custom = false)

        val data = read()

        assertEquals(emptyList(), data.requests)
        assertEquals("official-id", data.deviceId)
        assertEquals(
            listOf("[OfficialSdkStorage] The official SDK's request queue file does not hold a request queue, no request of it is migrated"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
    }

    /** An archive that holds something else than texts in the queue is not one the iOS SDK wrote. */
    @Test
    fun read_ofAnArchiveWithSomethingElseThanRequests_givesNoRequests_andSaysSo() {
        storeQueueAsTheOfficialSdk(listOf(requests[0], NSNumber(int = 7)))

        assertEquals(emptyList(), read().requests)
        assertEquals(
            listOf("[OfficialSdkStorage] The official SDK's request queue file does not hold a request queue, no request of it is migrated"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
    }

    /** The iOS SDK's versions that count their automatic crash reports archive the count next to the queue. */
    @Test
    fun read_ofAnArchiveThatAlsoHoldsACrashReportCount_givesTheRequests() {
        storeQueueAsTheOfficialSdk(requests, crashReportCount = 3)

        assertEquals(requests, read().requests)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Warning))
    }

    /** The queue of this SDK does not give up an entry without text, which would hold every request after it back. */
    @Test
    fun read_leavesOutAnEntryOfTheRequestQueueWithoutText() {
        storeQueueAsTheOfficialSdk(listOf(requests[0], "", requests[1]))

        assertEquals(requests, read().requests)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Warning))
    }

    @Test
    fun read_ofAnEmptyQueue_givesNoRequests() {
        storeQueueAsTheOfficialSdk(emptyList())

        assertEquals(emptyList(), read().requests)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Warning))
    }

    @Test
    fun markMigrated_removesTheQueueFile_keepsTheDeviceId_andEndsReading() {
        storeQueueAsTheOfficialSdk(requests)
        storeDeviceIdAsTheOfficialSdk("official-id", custom = true)
        val storage = officialStorage()

        storage.markMigrated()

        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(path))
        assertEquals("official-id", defaults.stringForKey("kCountlyStoredDeviceIDKey"))
        assertTrue(defaults.boolForKey("kCountlyIsCustomDeviceIDKey"))
        assertNull(storage.read(false))
        assertNull(officialStorage().read(false), "a storage opened after the mark")
    }

    @Test
    fun markMigrated_ofAnAppWithoutTheOfficialSdk_endsReading() {
        officialStorage().markMigrated()

        assertNull(officialStorage().read(false))
    }

    /** What the official SDK stores after the migration, as in a version of the app that has it again, stays its own. */
    @Test
    fun read_afterTheMark_givesNothingOfWhatTheOfficialSdkStoredSince() {
        storeQueueAsTheOfficialSdk(requests)
        officialStorage().markMigrated()
        storeQueueAsTheOfficialSdk(requests)

        assertNull(officialStorage().read(false))
        assertTrue(NSFileManager.defaultManager.fileExistsAtPath(path))
    }

    /** Stores a queue and a device ID where the Countly iOS SDK keeps them. */
    private fun storeAsTheOfficialSdkInItsOwnPlace() {
        storeQueueAsTheOfficialSdk(requests, toPath = officialPath)
        storeDeviceIdAsTheOfficialSdk("official-id", custom = false, into = officialDefaults)
    }

    /** A config for the test app key and URL whose requests go to a test server and whose own state is kept in memory. */
    private fun config(): CountlyConfig {
        val config = CountlyConfig(TestUtils.commonAppKey, TestUtils.commonURL)
            .setMetricProvider(TestMetricProvider())
            .enableManualSessionControl()
        config.platformContext = testPlatformContext()
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        return config
    }

    @Test
    fun initWithTheOption_takesTheOfficialSdksData() {
        storeAsTheOfficialSdkInItsOwnPlace()

        val countly = Countly().init(config().enableMigrationFromOfficialSdk())
        try {
            assertEquals("official-id", countly.deviceId().getID())
            assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
            assertEquals(requests, countly.countlyStore!!.getRequests().take(2))
            assertFalse(NSFileManager.defaultManager.fileExistsAtPath(officialPath))
            assertEquals("official-id", officialDefaults.stringForKey("kCountlyStoredDeviceIDKey"))
        } finally {
            countly.halt()
        }
    }

    /** A halt erases what the instance stored, so that the next init is a new user: the official SDK's ID does not come back. */
    @Test
    fun initAfterAHalt_doesNotTakeTheOfficialSdksDeviceIdAgain() {
        storeAsTheOfficialSdkInItsOwnPlace()
        Countly().init(config().enableMigrationFromOfficialSdk()).halt()

        val countly = Countly().init(config().enableMigrationFromOfficialSdk())
        try {
            assertNotEquals("official-id", countly.deviceId().getID())
        } finally {
            countly.halt()
        }
    }

    @Test
    fun initWithoutTheOption_leavesTheOfficialSdksStorage() {
        storeAsTheOfficialSdkInItsOwnPlace()

        val countly = Countly().init(config())
        try {
            assertNotEquals("official-id", countly.deviceId().getID())
            assertTrue(NSFileManager.defaultManager.fileExistsAtPath(officialPath))
            assertNull(officialDefaults.objectForKey("ly.count.kmp.sdk.migrated"))
        } finally {
            countly.halt()
        }
    }
}
