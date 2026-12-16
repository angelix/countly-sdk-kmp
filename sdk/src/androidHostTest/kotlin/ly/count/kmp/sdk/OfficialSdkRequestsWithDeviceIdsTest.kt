// Tests that the requests an official Countly Android SDK queued before its data layout 4, which name a device ID
// only where it changes, each get the device ID they are sent under. Ported from the Countly Android SDK's
// MigrationHelperTests, the cases of its migration from layout 3 to 4.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfficialSdkRequestsWithDeviceIdsTest {
    private val L = ModuleLog()
    private val mockParams = listOf("app_key" to "asdsad", "sdk_version" to "445", "sdk_name" to "dfdfs", "timestamp" to "24234")
    private val temporaryId = DeviceId.temporaryCountlyDeviceId

    /** Where a request names its device ID. */
    private enum class At { START, MIDDLE, END }

    /**
     * A request with the mock parameters that names, at [at], the device ID [deviceId], the device ID before a merge
     * [oldId] and the device ID of a change without merge [overrideId], those that are given.
     */
    private fun request(deviceId: String? = null, at: At = At.END, oldId: String? = null, overrideId: String? = null): String {
        val ids = listOfNotNull(deviceId?.let { "device_id=$it" }, oldId?.let { "old_device_id=$it" }, overrideId?.let { "override_id=$it" })
        val params = mockParams.map { (key, value) -> "$key=$value" }
        val parts = when (at) {
            At.START -> ids + params
            At.MIDDLE -> params.take(2) + ids + params.drop(2)
            At.END -> params + ids
        }
        return parts.joinToString("&")
    }

    /** Checks that [actual] holds the parameters of each of [expected], request by request. */
    private fun assertRequests(expected: List<String>, actual: List<String>) {
        assertEquals(expected.map { Utils.splitIntoParams(it, L) }, actual.map { Utils.splitIntoParams(it, L) })
    }

    @Test
    fun emptyQueue_staysEmpty_andTheDeviceIdIsTheStoredOne() {
        val result = requestsWithDeviceIds(emptyList(), "123", L)

        assertEquals(emptyList(), result.requests)
        assertEquals("123", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /** Stored ID 123 and three requests: all get that ID. */
    @Test
    fun requestsWithoutADeviceId_getTheStoredOne() {
        val result = requestsWithDeviceIds(listOf(request(), request(), request()), "123", L)

        assertRequests(listOf(request("123"), request("123"), request("123")), result.requests)
        assertEquals("123", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /** The stored ID is the temporary one and three requests: all get the temporary ID. */
    @Test
    fun requestsWithoutADeviceId_getTheStoredTemporaryId() {
        val result = requestsWithDeviceIds(listOf(request(), request(), request()), temporaryId, L)

        assertRequests(listOf(request(temporaryId), request(temporaryId), request(temporaryId)), result.requests)
        assertEquals(temporaryId, result.deviceId)
    }

    /**
     * Stored ID 789. 3 requests, 1 merge (device ID 123), 3 requests, 1 merge (device ID 456), 3 requests become
     * 3 requests (789), 1 merge (123, old 789), 3 requests (123), 1 merge (456, old 123), 3 requests (456). The SDK
     * goes on with 456, the ID of the last merge, which it had not stored yet.
     */
    @Test
    fun mergeRequests_nameTheIdBeforeThem_andTheRequestsAfterThemTheirs() {
        val queued = listOf(
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request("123", At.MIDDLE),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request("456", At.MIDDLE),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
        )

        val result = requestsWithDeviceIds(queued, "789", L)

        assertRequests(
            listOf(
                request("789"), request("789"), request("789"),
                request("123", oldId = "789"),
                request("123"), request("123"), request("123"),
                request("456", oldId = "123"),
                request("456"), request("456"), request("456"),
            ),
            result.requests,
        )
        assertEquals("456", result.deviceId)
        assertTrue(result.deviceIdOfAMergeRequest)
    }

    /**
     * Stored ID 456. 3 requests, 1 merge (123), 2 requests, 2 requests of the temporary ID become 3 requests (456),
     * 1 merge (123, old 456), 2 requests (123), 2 requests (123).
     */
    @Test
    fun temporaryIdRequestsAfterAMerge_getTheMergedId() {
        val queued = listOf(
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request("123", At.MIDDLE),
            request(null, At.START), request(null, At.MIDDLE),
            request(temporaryId, At.END), request(temporaryId, At.END),
        )

        val result = requestsWithDeviceIds(queued, "456", L)

        assertRequests(
            listOf(
                request("456"), request("456"), request("456"),
                request("123", oldId = "456"),
                request("123"), request("123"), request("123"), request("123"),
            ),
            result.requests,
        )
        assertEquals("123", result.deviceId)
    }

    /** Stored ID 123. 1 request, 1 request of the temporary ID, 1 request: all get 123. */
    @Test
    fun temporaryIdRequest_getsTheStoredId() {
        val result = requestsWithDeviceIds(listOf(request(), request(temporaryId, At.MIDDLE), request()), "123", L)

        assertRequests(listOf(request("123"), request("123"), request("123")), result.requests)
        assertEquals("123", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /**
     * Stored ID NEW_ID. 3 requests, 1 change without merge (override 123), 3 requests, 1 merge (456), 3 requests,
     * 1 change without merge (override 789), 3 requests, 1 request of the temporary ID become 3 requests (123),
     * 1 (123), 3 requests (789), 1 merge (456, old 789), 3 requests (456), 1 (456), 3 requests (NEW_ID), 1 (NEW_ID).
     */
    @Test
    fun changesWithoutMergeAroundAMerge() {
        val queued = listOf(
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request(at = At.MIDDLE, overrideId = "123"),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request("456", At.MIDDLE),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request(at = At.MIDDLE, overrideId = "789"),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request(temporaryId, At.MIDDLE),
        )

        val result = requestsWithDeviceIds(queued, "NEW_ID", L)

        assertRequests(
            listOf(
                request("123"), request("123"), request("123"),
                request("123"),
                request("789"), request("789"), request("789"),
                request("456", oldId = "789"),
                request("456"), request("456"), request("456"),
                request("456"),
                request("NEW_ID"), request("NEW_ID"), request("NEW_ID"),
                request("NEW_ID"),
            ),
            result.requests,
        )
        assertEquals("NEW_ID", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /**
     * Stored ID NEW_ID. 3 requests, 1 change without merge (override 123), 3 requests, 1 merge (456), 3 requests
     * become 3 requests (123), 1 (123), 3 requests (NEW_ID), 1 merge (456, old NEW_ID), 3 requests (456).
     */
    @Test
    fun aChangeWithoutMergeBeforeAMerge() {
        val queued = listOf(
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request(at = At.MIDDLE, overrideId = "123"),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
            request("456", At.MIDDLE),
            request(null, At.START), request(null, At.MIDDLE), request(null, At.END),
        )

        val result = requestsWithDeviceIds(queued, "NEW_ID", L)

        assertRequests(
            listOf(
                request("123"), request("123"), request("123"),
                request("123"),
                request("NEW_ID"), request("NEW_ID"), request("NEW_ID"),
                request("456", oldId = "NEW_ID"),
                request("456"), request("456"), request("456"),
            ),
            result.requests,
        )
        assertEquals("456", result.deviceId)
        assertTrue(result.deviceIdOfAMergeRequest)
    }

    /**
     * Stored ID 789. 1 request, 1 of the temporary ID, 1 request, 1 change without merge (override 123), the same
     * again with override 456, then 1 request, 1 of the temporary ID, 1 request become 4 requests (123), 4 requests
     * (456), 3 requests (789).
     */
    @Test
    fun changesWithoutMerge_nameTheIdOfTheRequestsBeforeThem() {
        val queued = listOf(
            request(null, At.START), request(temporaryId, At.MIDDLE), request(null, At.END),
            request(at = At.START, overrideId = "123"),
            request(null, At.START), request(temporaryId, At.START), request(null, At.END),
            request(at = At.START, overrideId = "456"),
            request(null, At.START), request(temporaryId, At.END), request(null, At.END),
        )

        val result = requestsWithDeviceIds(queued, "789", L)

        assertRequests(
            listOf(
                request("123"), request("123"), request("123"), request("123"),
                request("456"), request("456"), request("456"), request("456"),
                request("789"), request("789"), request("789"),
            ),
            result.requests,
        )
        assertEquals("789", result.deviceId)
    }

    /**
     * Stored ID 789. 1 request, 1 of the temporary ID, 1 request, 1 merge (123), 1 request, 1 of the temporary ID,
     * 1 request, 1 change without merge (override 456), 1 request, 1 of the temporary ID, 1 request become 3 requests
     * (456), 1 merge (123, old 456), 3 requests (123), 1 (123), 3 requests (789).
     */
    @Test
    fun aMergeBeforeAChangeWithoutMerge() {
        val queued = listOf(
            request(null, At.START), request(temporaryId, At.MIDDLE), request(null, At.END),
            request("123", At.START),
            request(null, At.START), request(temporaryId, At.START), request(null, At.END),
            request(at = At.END, overrideId = "456"),
            request(null, At.START), request(temporaryId, At.END), request(null, At.END),
        )

        val result = requestsWithDeviceIds(queued, "789", L)

        assertRequests(
            listOf(
                request("456"), request("456"), request("456"),
                request("123", oldId = "456"),
                request("123"), request("123"), request("123"),
                request("123"),
                request("789"), request("789"), request("789"),
            ),
            result.requests,
        )
        assertEquals("789", result.deviceId)
    }

    /**
     * Stored ID NEW_ID. As [aMergeBeforeAChangeWithoutMerge], followed by 1 merge (789), 1 request, 1 of the
     * temporary ID, 1 request: 3 requests (456), 1 merge (123, old 456), 3 requests (123), 1 (123), 3 requests
     * (NEW_ID), 1 merge (789, old NEW_ID), 3 requests (789).
     */
    @Test
    fun aMergeAChangeWithoutMergeAndAMerge() {
        val queued = listOf(
            request(null, At.START), request(temporaryId, At.MIDDLE), request(null, At.END),
            request("123", At.START),
            request(null, At.START), request(temporaryId, At.START), request(null, At.END),
            request(at = At.END, overrideId = "456"),
            request(null, At.START), request(temporaryId, At.END), request(null, At.END),
            request("789", At.START),
            request(null, At.START), request(temporaryId, At.START), request(null, At.END),
        )

        val result = requestsWithDeviceIds(queued, "NEW_ID", L)

        assertRequests(
            listOf(
                request("456"), request("456"), request("456"),
                request("123", oldId = "456"),
                request("123"), request("123"), request("123"),
                request("123"),
                request("NEW_ID"), request("NEW_ID"), request("NEW_ID"),
                request("789", oldId = "NEW_ID"),
                request("789"), request("789"), request("789"),
            ),
            result.requests,
        )
        assertEquals("789", result.deviceId)
        assertTrue(result.deviceIdOfAMergeRequest)
    }
}
