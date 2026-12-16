// Checks under Robolectric what the migration reads of the Countly Android SDK's SharedPreferences file: the device
// ID with its type, the queued requests, with their device IDs when the data layout is before 4, and the recorded
// events. Marking the storage removes the queues, keeps the device ID and ends later reads, also after this SDK's
// own storage was erased. An init with the config's option takes the data over, and one without leaves it alone.
package ly.count.kmp.sdk

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfficialSdkStorageAndroidTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    /** The file the Countly Android SDK keeps its data in. */
    private val official: SharedPreferences get() = application.getSharedPreferences("COUNTLY_STORE", Context.MODE_PRIVATE)

    private val log = LogRecorder()
    private val L = ModuleLog().also { it.SetListener(log) }

    private fun officialStorage(): OfficialSdkStorage = createOfficialSdkStorage(PlatformContext(application), L)!!

    private val requests = listOf(
        "app_key=key&timestamp=1700000000001&sdk_name=java-native-android&device_id=official-id&begin_session=1",
        "app_key=key&timestamp=1700000000002&sdk_name=java-native-android&device_id=official-id&end_session=1",
    )
    private val requestsWithoutDeviceIds = listOf(
        "app_key=key&timestamp=1700000000001&sdk_name=java-native-android&begin_session=1",
        "app_key=key&timestamp=1700000000002&sdk_name=java-native-android&end_session=1",
    )
    private val firstEvent = """{"key":"first","count":1,"timestamp":1700000000003,"hour":10,"dow":2,"segmentation":{"a":"b::c"},"sum":0}"""
    private val secondEvent = """{"key":"second","count":2,"timestamp":1700000000004,"hour":11,"dow":2,"sum":0}"""

    /** Stores what a Countly Android SDK of the data layout [layout] does, null for one from before the layouts had a version. */
    private fun storeAsTheOfficialSdk(
        layout: Int? = 4,
        deviceId: String? = "official-id",
        deviceIdType: String? = "OPEN_UDID",
        requests: List<String> = this.requests,
        events: List<String> = listOf(firstEvent, secondEvent),
    ) {
        val editor = official.edit()
        layout?.let { editor.putInt("SCHEMA_VERSION", it) }
        deviceId?.let { editor.putString("ly.count.android.api.DeviceId.id", it) }
        deviceIdType?.let { editor.putString("ly.count.android.api.DeviceId.type", it) }
        editor.putString("CONNECTIONS", requests.joinToString(":::"))
        editor.putString("EVENTS", events.joinToString(":::"))
        editor.commit()
    }

    private fun read(customDeviceIdProvided: Boolean = false): OfficialSdkData = assertNotNull(officialStorage().read(customDeviceIdProvided))

    @Test
    fun read_givesTheDeviceIdTheRequestsAndTheEvents() {
        storeAsTheOfficialSdk()

        val data = read()

        assertEquals("official-id", data.deviceId)
        assertEquals(DeviceIdType.OPEN_UDID, data.deviceIdType)
        assertEquals(requests, data.requests)
        assertEquals(listOf("first", "second"), data.events.map { it.key })
        assertEquals(listOf(1_700_000_000_003L, 1_700_000_000_004L), data.events.map { it.timestamp })
        assertEquals<Map<String, Any>?>(mapOf("a" to "b::c"), data.events[0].segmentation)
        assertEquals(2, data.events[1].count)
    }

    @Test
    fun read_ofAnAppWithoutTheOfficialSdk_givesNothing() {
        val data = read()

        assertNull(data.deviceId)
        assertNull(data.deviceIdType)
        assertEquals(emptyList(), data.requests)
        assertEquals(emptyList(), data.events)
    }

    @Test
    fun read_givesTheTypeADeviceIdWasStoredWith() {
        storeAsTheOfficialSdk(deviceId = "given-id", deviceIdType = "DEVELOPER_SUPPLIED")
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, read().deviceIdType)

        storeAsTheOfficialSdk(deviceId = DeviceId.temporaryCountlyDeviceId, deviceIdType = "TEMPORARY_ID")
        assertEquals(DeviceIdType.TEMPORARY_ID, read().deviceIdType)
        assertEquals(DeviceId.temporaryCountlyDeviceId, read().deviceId)
    }

    @Test
    fun markMigrated_removesTheQueues_keepsTheDeviceId_andEndsReading() {
        storeAsTheOfficialSdk()
        val storage = officialStorage()

        storage.markMigrated()

        assertFalse(official.contains("CONNECTIONS"))
        assertFalse(official.contains("EVENTS"))
        assertEquals("official-id", official.getString("ly.count.android.api.DeviceId.id", null))
        assertEquals("OPEN_UDID", official.getString("ly.count.android.api.DeviceId.type", null))
        assertEquals(4, official.getInt("SCHEMA_VERSION", -1))
        assertNull(storage.read(false))
        assertNull(officialStorage().read(false), "a storage opened after the mark")
    }

    /** What the official SDK stores after the migration, as in a version of the app that has it again, stays its own. */
    @Test
    fun read_afterTheMark_givesNothingOfWhatTheOfficialSdkStoredSince() {
        storeAsTheOfficialSdk()
        officialStorage().markMigrated()
        official.edit().putString("CONNECTIONS", requests[0]).commit()

        assertNull(officialStorage().read(false))
        assertEquals(requests[0], official.getString("CONNECTIONS", null))
    }

    /** The layouts 1 and 2, of the Android SDK's versions before 24.7: a request names no device ID of its own. */
    @Test
    fun read_ofALayoutBefore4_givesTheRequestsTheirDeviceIds() {
        storeAsTheOfficialSdk(layout = 2, requests = requestsWithoutDeviceIds)

        val data = read()

        assertEquals(requests.map { Utils.splitIntoParams(it, L) }, data.requests.map { Utils.splitIntoParams(it, L) })
        assertEquals("official-id", data.deviceId)
        assertEquals(DeviceIdType.OPEN_UDID, data.deviceIdType)
    }

    /** The official SDK stored the device ID of a merge once its request was sent: with it queued, that ID is the device's. */
    @Test
    fun read_ofALayoutBefore4WithAQueuedMerge_givesTheDeviceIdOfTheMerge() {
        storeAsTheOfficialSdk(layout = 1, requests = requestsWithoutDeviceIds + "app_key=key&timestamp=1700000000005&device_id=merged-id")

        val data = read()

        assertEquals("merged-id", data.deviceId)
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, data.deviceIdType)
        assertEquals(listOf("official-id", "official-id", "merged-id"), data.requests.map { Utils.splitIntoParams(it, L)["device_id"] })
        assertEquals("official-id", Utils.splitIntoParams(data.requests[2], L)["old_device_id"])
    }

    @Test
    fun read_ofALayoutBefore4WithoutADeviceId_leavesTheRequestsOut_andSaysSo() {
        storeAsTheOfficialSdk(layout = 1, deviceId = null, deviceIdType = null, requests = requestsWithoutDeviceIds)

        val data = read()

        assertEquals(emptyList(), data.requests)
        assertNull(data.deviceId)
        assertEquals(listOf("first", "second"), data.events.map { it.key })
        assertEquals(
            listOf("[OfficialSdkStorage] The official SDK stored [2] requests without device IDs and no device ID to send them under, they are not migrated"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
    }

    /** From before the layouts had a version: a device ID without a type is the app's own when the config gives one. */
    @Test
    fun read_withoutALayoutVersion_tellsTheTypeOfADeviceIdWithoutOne() {
        storeAsTheOfficialSdk(layout = null, deviceIdType = null, requests = requestsWithoutDeviceIds)

        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, read(customDeviceIdProvided = true).deviceIdType)
        assertEquals(DeviceIdType.OPEN_UDID, read(customDeviceIdProvided = false).deviceIdType)
        assertEquals("official-id", read().deviceId)
        assertEquals(listOf("official-id", "official-id"), read().requests.map { Utils.splitIntoParams(it, L)["device_id"] })
    }

    /** This SDK has no device ID type for an advertising ID: such an ID is one the SDK generated, as the Android SDK made it. */
    @Test
    fun read_ofAnAdvertisingDeviceId_isAnSdkGeneratedOne() {
        storeAsTheOfficialSdk(layout = null, deviceIdType = "ADVERTISING_ID", requests = requestsWithoutDeviceIds)

        assertEquals(DeviceIdType.OPEN_UDID, read().deviceIdType)
        assertEquals("official-id", read().deviceId)
    }

    @Test
    fun read_ofADeviceIdTypeThisSdkDoesNotKnow_isAnSdkGeneratedOne() {
        storeAsTheOfficialSdk(deviceIdType = "SOMETHING_ELSE")

        assertEquals(DeviceIdType.OPEN_UDID, read().deviceIdType)
    }

    @Test
    fun read_ofALayoutThisSdkDoesNotKnow_givesNothing_leavesTheStorage_andSaysSo() {
        storeAsTheOfficialSdk(layout = 5)

        assertNull(officialStorage().read(false))

        assertEquals(requests.joinToString(":::"), official.getString("CONNECTIONS", null))
        assertEquals(
            listOf("[OfficialSdkStorage] The official SDK stored its data in the layout [5], which this SDK does not know, nothing of it is migrated"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
    }

    /** A value of another type than the official SDK stores is not the official SDK's: it reads as missing. */
    @Test
    fun read_ofValuesOfAnotherType_takesThemAsMissing() {
        official.edit()
            .putInt("SCHEMA_VERSION", 4)
            .putInt("ly.count.android.api.DeviceId.id", 7)
            .putBoolean("ly.count.android.api.DeviceId.type", true)
            .putInt("CONNECTIONS", 3)
            .putLong("EVENTS", 4L)
            .commit()

        val data = read()

        assertNull(data.deviceId)
        assertNull(data.deviceIdType)
        assertEquals(emptyList(), data.requests)
        assertEquals(emptyList(), data.events)
    }

    @Test
    fun read_leavesOutAnEventThatCanNotBeRead() {
        storeAsTheOfficialSdk(events = listOf(firstEvent, "{not json", secondEvent))

        assertEquals(listOf("first", "second"), read().events.map { it.key })
    }

    @Test
    fun read_leavesOutAnEventWithoutAKey_andSaysSo() {
        storeAsTheOfficialSdk(events = listOf(firstEvent, """{"count":1,"timestamp":1700000000005}""", secondEvent))

        assertEquals(listOf("first", "second"), read().events.map { it.key })
        assertEquals(
            listOf("[OfficialSdkStorage] An event the official SDK stored can not be read and is not migrated"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
    }

    /** The queue of this SDK does not give up an entry without text, which would hold every request after it back. */
    @Test
    fun read_leavesOutAnEntryOfTheRequestQueueWithoutText() {
        storeAsTheOfficialSdk(requests = listOf(requests[0], "", requests[1]))

        assertEquals(requests, read().requests)
    }

    @Test
    fun read_ofADeviceIdWithoutText_takesItAsMissing() {
        storeAsTheOfficialSdk(deviceId = "")

        val data = read()

        assertNull(data.deviceId)
        assertNull(data.deviceIdType)
        assertEquals(requests, data.requests)
    }

    /** A config for the test app key and URL whose requests go to a test server. */
    private fun config(): CountlyConfig {
        val config = CountlyConfig(application, TestUtils.commonAppKey, TestUtils.commonURL).enableManualSessionControl()
        config.httpEngineOverride = TestServer().engine
        return config
    }

    @Test
    fun initWithTheOption_takesTheOfficialSdksData() {
        storeAsTheOfficialSdk()

        val countly = Countly().init(config().enableMigrationFromOfficialSdk())
        try {
            assertEquals("official-id", countly.deviceId().getID())
            assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
            assertEquals(requests, countly.countlyStore!!.getRequests().take(2))
            assertEquals(listOf("first", "second"), countly.countlyStore!!.getEventList().map { it.key })
            assertFalse(official.contains("CONNECTIONS"))
            assertFalse(official.contains("EVENTS"))
        } finally {
            countly.halt()
        }
    }

    /** A halt erases what the instance stored, so that the next init is a new user: the official SDK's ID does not come back. */
    @Test
    fun initAfterAHalt_doesNotTakeTheOfficialSdksDeviceIdAgain() {
        storeAsTheOfficialSdk()
        Countly().init(config().enableMigrationFromOfficialSdk()).halt()

        val countly = Countly().init(config().enableMigrationFromOfficialSdk())
        try {
            assertNotEquals("official-id", countly.deviceId().getID())
            assertEquals(emptyList(), countly.countlyStore!!.getRequests().filter { "official-id" in it })
        } finally {
            countly.halt()
        }
    }

    @Test
    fun initWithoutTheOption_leavesTheOfficialSdksStorage() {
        storeAsTheOfficialSdk()

        val countly = Countly().init(config())
        try {
            assertNotEquals("official-id", countly.deviceId().getID())
            assertEquals(requests.joinToString(":::"), official.getString("CONNECTIONS", null))
            assertEquals(setOf("SCHEMA_VERSION", "ly.count.android.api.DeviceId.id", "ly.count.android.api.DeviceId.type", "CONNECTIONS", "EVENTS"), official.all.keys)
        } finally {
            countly.halt()
        }
    }
}
