// Tests that the requests an official Countly Android SDK queued before its data layout 4, which name a device ID
// only where it changes, each get the device ID they are sent under. Ported from the Countly Android SDK's
// MigrationHelperTests, the cases of its migration from layout 3 to 4, with cases of their own for the parameters a
// request keeps and for device IDs that URL encoding changes.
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
        val result = requestsWithDeviceIds(emptyList(), "123")

        assertEquals(emptyList(), result.requests)
        assertEquals("123", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /** Stored ID 123 and three requests: all get that ID. */
    @Test
    fun requestsWithoutADeviceId_getTheStoredOne() {
        val result = requestsWithDeviceIds(listOf(request(), request(), request()), "123")

        assertRequests(listOf(request("123"), request("123"), request("123")), result.requests)
        assertEquals("123", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /** The stored ID is the temporary one and three requests: all get the temporary ID. */
    @Test
    fun requestsWithoutADeviceId_getTheStoredTemporaryId() {
        val result = requestsWithDeviceIds(listOf(request(), request(), request()), temporaryId)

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

        val result = requestsWithDeviceIds(queued, "789")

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

        val result = requestsWithDeviceIds(queued, "456")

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
        val result = requestsWithDeviceIds(listOf(request(), request(temporaryId, At.MIDDLE), request()), "123")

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

        val result = requestsWithDeviceIds(queued, "NEW_ID")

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

        val result = requestsWithDeviceIds(queued, "NEW_ID")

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

        val result = requestsWithDeviceIds(queued, "789")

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

        val result = requestsWithDeviceIds(queued, "789")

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

        val result = requestsWithDeviceIds(queued, "NEW_ID")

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

    /** The official SDK queues "location=" for a user without location, so that the server does not look one up. */
    @Test
    fun aParameterWithAnEmptyValue_staysInTheRequest() {
        val queued = listOf("app_key=asdsad&begin_session=1&location=&timestamp=24234")

        val result = requestsWithDeviceIds(queued, "123")

        assertEquals(listOf("app_key=asdsad&begin_session=1&location=&timestamp=24234&device_id=123"), result.requests)
    }

    @Test
    fun parameters_keepTheirOrder_aroundAMerge() {
        val queued = listOf("b=2&a=1", "b=2&device_id=456&a=1", "b=2&a=1")

        val result = requestsWithDeviceIds(queued, "123")

        assertEquals(listOf("b=2&a=1&device_id=123", "b=2&device_id=456&a=1&old_device_id=123", "b=2&a=1&device_id=456"), result.requests)
    }

    @Test
    fun parameters_keepTheirOrder_aroundAChangeWithoutMerge() {
        val queued = listOf("b=2&override_id=123&a=1", "b=2&a=1")

        val result = requestsWithDeviceIds(queued, "789")

        assertEquals(listOf("b=2&a=1&device_id=123", "b=2&a=1&device_id=789"), result.requests)
    }

    /** A queued request names its IDs URL-encoded; the stored ID is plain, and is encoded where a request gets it. */
    @Test
    fun aStoredDeviceIdWithReservedCharacters_isEncodedInTheRequests() {
        val result = requestsWithDeviceIds(listOf(request(), request("new")), "john doe+1&2@x.com")

        assertEquals(
            listOf(request("john+doe%2B1%262%40x.com"), request("new", oldId = "john+doe%2B1%262%40x.com")),
            result.requests,
        )
    }

    @Test
    fun aStoredDeviceIdWithReservedCharacters_staysTheDeviceIdAsStored() {
        val result = requestsWithDeviceIds(listOf(request()), "john doe+1&2@x.com")

        assertEquals("john doe+1&2@x.com", result.deviceId)
        assertFalse(result.deviceIdOfAMergeRequest)
    }

    /** The official SDK stored the ID of a merge request decoded, once the request was sent. */
    @Test
    fun theIdOfAMergeRequest_isTheDeviceIdDecoded_andStaysEncodedInTheRequests() {
        val result = requestsWithDeviceIds(listOf(request(), request("john%40example.com"), request()), "123")

        assertEquals("john@example.com", result.deviceId)
        assertTrue(result.deviceIdOfAMergeRequest)
        assertEquals(
            listOf(request("123"), request("john%40example.com", oldId = "123"), request("john%40example.com")),
            result.requests,
        )
    }
}
