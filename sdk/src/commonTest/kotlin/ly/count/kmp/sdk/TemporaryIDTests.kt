// Tests for requests queued under the temporary device ID before init: init replaces that ID with the
// device ID it settles on. Ported from the Countly Android SDK's TemporaryIDTests.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals

class TemporaryIDTests {
    private val storage = InMemoryKeyValueStorage()
    private val store = CountlyStore(storage, ModuleLog())

    /**
     * Queues two requests under the temporary ID and a merge request under another ID, and stores [did] of type
     * [dType]. Returns the requests init should leave: the temporary ID replaced by [replaceDid], the rest as they were.
     */
    private fun createInitialTmpIDState(did: String, dType: DeviceIdType, replaceDid: String): List<String> {
        val req1 = "aa=45&device_id=" + DeviceId.temporaryCountlyDeviceId
        val req2 = "12=qw&device_id=55&old_device_id=$did"
        val req3 = "68=45&device_id=" + DeviceId.temporaryCountlyDeviceId + "&ff=bb"
        store.addRequest(req1, false)
        store.addRequest(req2, false)
        store.addRequest(req3, false)
        store.setDeviceID(did)
        store.setDeviceIDType(dType.toString())
        assertEquals(listOf(req1, req2, req3), store.getRequests().toList())

        val tag = "&device_id=" + DeviceId.temporaryCountlyDeviceId
        return listOf(req1.replace(tag, "&device_id=$replaceDid"), req2, req3.replace(tag, "&device_id=$replaceDid"))
    }

    private fun TestScope.config(): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler, deviceId = null).also { it.storageOverride = storage }

    /** A stored ID and no ID at init: the temporary ID in queued requests becomes the stored ID. */
    @Test
    fun rqWithTempInitWithNoID() = runCountlyTest {
        val expected = createInitialTmpIDState("abc", DeviceIdType.OPEN_UDID, "abc")

        val countly = Countly().init(config())

        assertEquals(expected, store.getRequests().toList())
        countly.halt()
    }

    /** A stored ID and temporary ID mode at init: the stored ID wins, and replaces the temporary ID in queued requests. */
    @Test
    fun rqWithTempInitWithTemp() = runCountlyTest {
        val expected = createInitialTmpIDState("abc", DeviceIdType.OPEN_UDID, "abc")

        val countly = Countly().init(config().enableTemporaryDeviceIdMode())

        assertEquals(expected, store.getRequests().toList())
        countly.halt()
    }

    /** A stored ID and a custom ID at init: the stored ID wins, and replaces the temporary ID in queued requests. */
    @Test
    fun rqWithTempInitWithCustomID() = runCountlyTest {
        val expected = createInitialTmpIDState("abc", DeviceIdType.OPEN_UDID, "abc")

        val countly = Countly().init(config().setDeviceId("a123d"))

        assertEquals(expected, store.getRequests().toList())
        countly.halt()
    }

    /** A stored ID with characters a URL encodes replaces the temporary ID whole, as the server reads the request. */
    @Test
    fun rqWithTempInitWithNoID_storedIdWithCharactersToEncode() = runCountlyTest {
        val storedId = "a+b&c=d%e #f"
        store.addRequest("aa=45&device_id=" + DeviceId.temporaryCountlyDeviceId + "&ff=bb", false)
        store.setDeviceID(storedId)
        store.setDeviceIDType(DeviceIdType.DEVELOPER_SUPPLIED.toString())

        val countly = Countly().init(config())

        assertEquals(mapOf("aa" to "45", "device_id" to storedId, "ff" to "bb"), TestUtils.requestParams(store.getRequests().single()))
        countly.halt()
    }
}
