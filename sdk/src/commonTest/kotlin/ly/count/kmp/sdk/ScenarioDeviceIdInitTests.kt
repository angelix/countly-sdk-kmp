// Tests for the device ID an init ends with, for each combination of what an earlier init stored (nothing, a custom
// ID, the temporary ID) and what the config provides (nothing, a custom ID, temporary ID mode, both), and of the
// config asking to clear the stored ID. Ported from the Countly Android SDK's ScenarioDeviceIdInitTests: as there, the
// earlier and the follow-up instance keep their data in one storage, the app's.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class ScenarioDeviceIdInitTests {
    private val storage = InMemoryKeyValueStorage()
    private val countlyStore = CountlyStore(storage, ModuleLog())

    /** The instances a test initialised; halted after it, so none stays joined to the process-wide lifecycle dispatcher. */
    private val instances = mutableListOf<Countly>()

    @AfterTest
    fun tearDown() {
        instances.forEach { it.halt() }
    }

    /** A config without a device ID whose instance keeps its data in the test's storage. */
    private fun TestScope.config(): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler, deviceId = null)
        config.storageOverride = storage
        return config
    }

    /** A new instance initialised from [config]. */
    private fun init(config: CountlyConfig): Countly = Countly().init(config).also { instances += it }

    private fun assertDeviceId(expectedId: String, expectedType: DeviceIdType, countly: Countly) {
        assertEquals(expectedId, countly.deviceId().getID())
        assertEquals(expectedType, countly.deviceId().getType())
    }

    //first init

    /** A first init given nothing generates an ID. */
    @Test
    fun firstInitProvidedNothing() = runCountlyTest {
        val countly = init(config())

        assertNotNull(countly.deviceId().getID())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
    }

    /** A first init given a custom ID uses it. */
    @Test
    fun firstInitProvidedCustomId() = runCountlyTest {
        val countly = init(config().setDeviceId("qwe123"))

        assertDeviceId("qwe123", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** A first init in temporary ID mode enters it. */
    @Test
    fun firstInitProvidedTempId() = runCountlyTest {
        val countly = init(config().enableTemporaryDeviceIdMode())

        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, countly)
    }

    //followup init, previously a custom ID

    /** A stored custom ID is kept when the follow-up init provides nothing. */
    @Test
    fun followupInitPrevCustomProvidedNothing() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config())

        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** A stored custom ID is kept over another custom ID. */
    @Test
    fun followupInitPrevCustomProvidedCustomId() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().setDeviceId("zxc"))

        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** A stored custom ID is kept over temporary ID mode. */
    @Test
    fun followupInitPrevCustomProvidedTempId() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().enableTemporaryDeviceIdMode())

        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** A stored custom ID is kept over another custom ID with temporary ID mode. */
    @Test
    fun followupInitPrevCustomProvidedCustomIdTempId() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().enableTemporaryDeviceIdMode().setDeviceId("890"))

        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    //followup init, previously a generated ID

    /** A generated ID is kept when the follow-up init provides nothing. */
    @Test
    fun followupInitPrevNothingProvidedNothing() = runCountlyTest {
        val initialId = init(config()).deviceId().getID()

        val countly = init(config())

        assertDeviceId(initialId, DeviceIdType.OPEN_UDID, countly)
    }

    /** A generated ID is kept over a custom ID. */
    @Test
    fun followupInitPrevNothingProvidedCustomId() = runCountlyTest {
        val initialId = init(config()).deviceId().getID()

        val countly = init(config().setDeviceId("1qwe"))

        assertDeviceId(initialId, DeviceIdType.OPEN_UDID, countly)
    }

    /** A generated ID is kept over temporary ID mode. */
    @Test
    fun followupInitPrevNothingProvidedTempId() = runCountlyTest {
        val initialId = init(config()).deviceId().getID()

        val countly = init(config().enableTemporaryDeviceIdMode())

        assertDeviceId(initialId, DeviceIdType.OPEN_UDID, countly)
    }

    /** A generated ID is kept over a custom ID with temporary ID mode. */
    @Test
    fun followupInitPrevNothingProvidedCustomIdTempId() = runCountlyTest {
        val initialId = init(config()).deviceId().getID()

        val countly = init(config().enableTemporaryDeviceIdMode().setDeviceId("1qwe"))

        assertDeviceId(initialId, DeviceIdType.OPEN_UDID, countly)
    }

    //followup init, previously the temporary ID

    /** Temporary ID mode is kept when the follow-up init provides nothing. */
    @Test
    fun followupInitPrevTempIdProvidedNothing() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config())

        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, countly)
    }

    /** A custom ID ends temporary ID mode. */
    @Test
    fun followupInitPrevTempIdProvidedCustomId() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config().setDeviceId("uio"))

        assertDeviceId("uio", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** Temporary ID mode is kept when the follow-up init asks for it again. */
    @Test
    fun followupInitPrevTempIdProvidedTempId() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config().enableTemporaryDeviceIdMode())

        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, countly)
    }

    /** A custom ID with temporary ID mode ends temporary ID mode: the custom ID wins. */
    @Test
    fun followupInitPrevTempIdProvidedCustomIdTempId() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config().enableTemporaryDeviceIdMode().setDeviceId("frt"))

        assertDeviceId("frt", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    //followup init that clears the stored ID

    /** Clearing the stored custom ID lets a new custom ID in. */
    @Test
    fun followupInitClearStoredIdProvidedCustomId() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().enableClearStoredDeviceId().setDeviceId("zxc"))

        assertDeviceId("zxc", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** Clearing a stored generated ID with nothing provided generates a new one. */
    @Test
    fun followupInitClearStoredIdProvidedNothing() = runCountlyTest {
        val initialId = init(config()).deviceId().getID()

        val countly = init(config().enableClearStoredDeviceId())

        assertNotEquals(initialId, countly.deviceId().getID())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
    }

    /** Clearing the stored temporary ID with nothing provided generates an ID. */
    @Test
    fun followupInitClearStoredIdPrevTempIdProvidedNothing() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config().enableClearStoredDeviceId())

        assertNotEquals(DeviceId.temporaryCountlyDeviceId, countly.deviceId().getID())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
    }

    /** Clearing a stored custom ID in temporary ID mode enters temporary ID mode. */
    @Test
    fun followupInitClearStoredIdProvidedTempId() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().enableClearStoredDeviceId().enableTemporaryDeviceIdMode())

        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, countly)
    }

    /** Clearing on a first init, with nothing stored, uses the custom ID provided. */
    @Test
    fun firstInitClearStoredIdProvidedCustomId() = runCountlyTest {
        val countly = init(config().enableClearStoredDeviceId().setDeviceId("qwe123"))

        assertDeviceId("qwe123", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** Clearing the stored temporary ID lets a custom ID in. */
    @Test
    fun followupInitClearStoredIdPrevTempIdProvidedCustomId() = runCountlyTest {
        assertDeviceId(DeviceId.temporaryCountlyDeviceId, DeviceIdType.TEMPORARY_ID, init(config().enableTemporaryDeviceIdMode()))

        val countly = init(config().enableClearStoredDeviceId().setDeviceId("uio"))

        assertDeviceId("uio", DeviceIdType.DEVELOPER_SUPPLIED, countly)
    }

    /** Clearing a stored custom ID with nothing provided generates an ID. */
    @Test
    fun followupInitClearStoredIdPrevCustomProvidedNothing() = runCountlyTest {
        assertDeviceId("hjk", DeviceIdType.DEVELOPER_SUPPLIED, init(config().setDeviceId("hjk")))

        val countly = init(config().enableClearStoredDeviceId())

        assertNotEquals("hjk", countly.deviceId().getID())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
    }

    /** Requests queued under the temporary ID are given the custom ID that replaces the cleared one. */
    @Test
    fun followupInitClearStoredIdRetagsQueuedTempIdRequests() = runCountlyTest {
        countlyStore.addRequest("aa=45&device_id=" + DeviceId.temporaryCountlyDeviceId, false)
        countlyStore.setDeviceID(DeviceId.temporaryCountlyDeviceId)
        countlyStore.setDeviceIDType(DeviceIdType.TEMPORARY_ID.toString())

        val countly = init(config().enableClearStoredDeviceId().setDeviceId("uio"))

        assertEquals("uio", countly.deviceId().getID())
        assertContentEquals(arrayOf("aa=45&device_id=uio"), countlyStore.getRequests())
    }
}
