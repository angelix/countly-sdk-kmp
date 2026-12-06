// Tests for DeviceId, the device ID value: developer-supplied, generated and temporary IDs, their
// types, how a stored ID outlives later inits, and the fallback for a stored ID without a known type.
// Ported from the Countly Android SDK's DeviceIdTests; its session duration scenario needs the whole
// SDK and runs with the user profile tests.
package ly.count.kmp.sdk

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.uuid.Uuid

class DeviceIdTests {
    private lateinit var store: CountlyStore

    private var currentOpenUDIDValue = "xxyyxx"
    private val openUDIDProvider = OpenUDIDProvider { currentOpenUDIDValue }

    /** For a DeviceId that must use a given or stored ID rather than generate one. */
    private val noIdGenerated = OpenUDIDProvider { fail("no device ID should be generated") }

    private val errors = mutableListOf<String>()
    private val log = ModuleLog().apply {
        SetListener { message, level -> if (level == ModuleLog.LogLevel.Error) errors += message }
    }

    @BeforeTest
    fun setUp() {
        store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
        store.clear()
    }

    /**
     * Expecting exception to be thrown when initialising with a bad value
     * Hinting to be dev supplied but empty string
     */
    @Test
    fun constructorCustom_fail_1() {
        assertFailsWith<IllegalStateException> { DeviceId("", store, log, noIdGenerated) }
    }

    /**
     * Checking temporary device ID mode is correctly recognised after init if set with "setId"
     * This would make sure that temp ID mode is verified mainly with the id string value
     */
    @Test
    fun temporaryIdModeEnabled_1() {
        val did = DeviceId("dsd", store, log, noIdGenerated)
        assertFalse(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.OPEN_UDID, DeviceId.temporaryCountlyDeviceId)
        assertTrue(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.DEVELOPER_SUPPLIED, "ff")
        assertEquals("ff", did.getCurrentId())
        assertFalse(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.DEVELOPER_SUPPLIED, DeviceId.temporaryCountlyDeviceId)
        assertTrue(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.DEVELOPER_SUPPLIED, "12")
        assertEquals("12", did.getCurrentId())
        assertFalse(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.DEVELOPER_SUPPLIED, "34")
        assertEquals("34", did.getCurrentId())
        assertFalse(did.isTemporaryIdModeEnabled())

        did.setId(DeviceIdType.TEMPORARY_ID, DeviceId.temporaryCountlyDeviceId)
        assertTrue(did.isTemporaryIdModeEnabled())
    }

    /**
     * Checking setting temporary device ID mode during init
     */
    @Test
    fun temporaryIdModeEnabled_2() {
        val did2 = DeviceId(DeviceId.temporaryCountlyDeviceId, store, log, noIdGenerated)
        assertTrue(did2.isTemporaryIdModeEnabled())
    }

    /**
     * Validating that the correct type is returned after initialization
     */
    @Test
    fun getType() {
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, DeviceId("dsd", store, log, noIdGenerated).getType())
        store.clear()

        assertEquals(DeviceIdType.TEMPORARY_ID, DeviceId(DeviceId.temporaryCountlyDeviceId, store, log, noIdGenerated).getType())
        store.clear()

        assertEquals(DeviceIdType.OPEN_UDID, DeviceId(null, store, log, OpenUDIDProvider { "abc" }).getType())
        store.clear()
    }

    /**
     * Validating that getId returns the expected value
     */
    @Test
    fun getId() {
        val did1 = DeviceId("abc", store, log, noIdGenerated)
        assertEquals("abc", did1.getCurrentId())

        store.clear()

        val did2 = DeviceId(DeviceId.temporaryCountlyDeviceId, store, log, noIdGenerated)
        assertEquals(DeviceId.temporaryCountlyDeviceId, did2.getCurrentId())

        store.clear()

        currentOpenUDIDValue = "ppp1"
        val did3 = DeviceId(null, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did3.getCurrentId())
    }

    /**
     * Validating 'changeToId' with developer supplied values
     */
    @Test
    fun changeToCustomIdAndEnterTempIDMode() {
        val did = DeviceId("abc", store, log, noIdGenerated)
        assertEquals("abc", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())

        did.changeToCustomId("123")
        assertEquals("123", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())

        did.enterTempIDMode()
        assertEquals(DeviceId.temporaryCountlyDeviceId, did.getCurrentId())
        assertEquals(DeviceIdType.TEMPORARY_ID, did.getType())

        did.changeToCustomId("aaa")
        assertEquals("aaa", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())
    }

    /** Every ID and type the DeviceId takes is written to storage, where the next init finds it. */
    @Test
    fun idAndTypeAreStored() {
        val did = DeviceId("abc", store, log, noIdGenerated)
        assertEquals("abc", store.getDeviceID())
        assertEquals("DEVELOPER_SUPPLIED", store.getDeviceIDType())

        did.enterTempIDMode()
        assertEquals(DeviceId.temporaryCountlyDeviceId, store.getDeviceID())
        assertEquals("TEMPORARY_ID", store.getDeviceIDType())

        did.changeToCustomId("123")
        assertEquals("123", store.getDeviceID())
        assertEquals("DEVELOPER_SUPPLIED", store.getDeviceIDType())

        store.clear()
        DeviceId(null, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, store.getDeviceID())
        assertEquals("OPEN_UDID", store.getDeviceIDType())
    }

    /**
     * Validate if the values are stored and retrieved correctly
     * It should remember the previously set value and should not change during future init's
     *
     * First provided ID is developer supplied
     */
    @Test
    fun initWithDifferentValuesStartingDevID() {
        store.clear()

        var did = DeviceId("abc", store, log, noIdGenerated)
        assertEquals("abc", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())

        did = DeviceId("123", store, log, noIdGenerated)
        assertEquals("abc", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())

        did = DeviceId(null, store, log, noIdGenerated)
        assertEquals("abc", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())

        did = DeviceId(DeviceId.temporaryCountlyDeviceId, store, log, noIdGenerated)
        assertEquals("abc", did.getCurrentId())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, did.getType())
    }

    /**
     * Validate if the values are stored and retrieved correctly
     * It should remember the previously set value and should not change during future init's
     *
     * First provided ID is OpenUDID generated
     */
    @Test
    fun initWithDifferentValuesStartingOpenUDID() {
        currentOpenUDIDValue = "nmb"
        var did = DeviceId(null, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())

        did = DeviceId("123", store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())

        did = DeviceId(null, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())

        did = DeviceId(DeviceId.temporaryCountlyDeviceId, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())
    }

    /**
     * Initially acquired openUDID value should remain stable
     * If during the second init it would generate a different value, it should still use the first one.
     */
    @Test
    fun reinitOpenUDID_differentValue() {
        currentOpenUDIDValue = "nmb"
        val initialValue = currentOpenUDIDValue

        //init the first time and openUDID returns one value
        var did = DeviceId(null, store, log, openUDIDProvider)
        assertEquals(currentOpenUDIDValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())

        //init the second time and openUDID returns a different value
        currentOpenUDIDValue = "zxc"
        did = DeviceId(null, store, log, openUDIDProvider)
        assertEquals(initialValue, did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())
    }

    /**
     * A stored device ID type the SDK does not know, such as ADVERTISING_ID, falls back to the OPEN_UDID type
     */
    @Test
    fun unknownStoredType_AdvertisingID_fallsBackToOpenUdid() {
        store.clear()

        store.setDeviceID("xxx")
        store.setDeviceIDType("ADVERTISING_ID")

        val did = DeviceId("123", store, log, openUDIDProvider)
        assertEquals("xxx", did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())
        assertEquals("OPEN_UDID", store.getDeviceIDType())
        assertEquals(
            listOf(
                "[DeviceId-int] device ID type can't be determined, [ADVERTISING_ID]",
                "[DeviceId-int] init, device id type currently is 'null', falling back to OPEN_UDID",
            ),
            errors,
        )
    }

    /**
     * In case a device ID type becomes 'null', there should be a fallback to the OPEN_UDID type
     */
    @Test
    fun missingStoredType_fallsBackToOpenUdid() {
        store.clear()
        store.setDeviceID("xxx")

        val did = DeviceId("123", store, log, openUDIDProvider)
        assertEquals("xxx", did.getCurrentId())
        assertEquals(DeviceIdType.OPEN_UDID, did.getType())
        assertEquals(listOf("[DeviceId-int] init, device id type currently is 'null', falling back to OPEN_UDID"), errors)
    }

    /** The SDK's own IDs are random UUIDs. */
    @Test
    fun generatedIdsAreRandomUuids() {
        val first = OpenUDIDProvider.random.getUUID()
        val second = OpenUDIDProvider.random.getUUID()

        assertEquals(first, Uuid.parse(first).toString())
        assertNotEquals(first, second)
    }
}
