// Gives the requests that an official Countly Android SDK queued before its data layout 4 the device IDs they are
// sent under. Before that layout a request named a device ID only where the ID changed, and the SDK added the
// current one when it sent the request; from layout 4 on, and in this SDK, every queued request names its own. The
// Countly Android SDK's migration from layout 3 to 4, on a list of requests.
package ly.count.kmp.sdk

/**
 * [requests] each naming its device ID, and [deviceId], the one the SDK goes on with: the stored one, or, when
 * [deviceIdOfAMergeRequest], the ID of a queued merge request, which the official SDK stored only once it was sent.
 */
internal class RequestsWithDeviceIds(val requests: List<String>, val deviceId: String, val deviceIdOfAMergeRequest: Boolean)

private const val PARAM_DEVICE_ID = "device_id"
private const val PARAM_OVERRIDE_ID = "override_id"
private const val PARAM_OLD_DEVICE_ID = "old_device_id"

/**
 * [requests] of an official SDK whose stored device ID is [storedDeviceId], each with the device ID it is sent under.
 *
 * There are requests without a device ID, merge requests, which name the ID after the change as "device_id", and
 * requests of a change without merge, which name an ID as "override_id"; either may name the temporary ID. The queue
 * is walked from its end, where the stored ID holds, towards its start, and the ID in force moves at each change. A
 * merge request also gets the ID before it as "old_device_id", and an "override_id" becomes the "device_id".
 */
internal fun requestsWithDeviceIds(requests: List<String>, storedDeviceId: String, L: ModuleLog): RequestsWithDeviceIds {
    var currentPointDeviceId = storedDeviceId
    var oldDeviceId = ""
    var overrideCache = currentPointDeviceId
    var deviceIdOfAMergeRequest = false

    //the ID of the last merge request is not stored yet, so with one in the queue that is the latest device ID
    val lastChange = lastDeviceIdChange(requests, requests.size - 1, L)
    if (lastChange != null && lastChange.withMerge) {
        oldDeviceId = currentPointDeviceId
        currentPointDeviceId = lastChange.deviceId
        deviceIdOfAMergeRequest = true
    }
    val deviceId = currentPointDeviceId

    val withDeviceIds = requests.toMutableList()
    for (a in requests.indices.reversed()) {
        val params = LinkedHashMap(Utils.splitIntoParams(requests[a], L))
        val overrideId = params.remove(PARAM_OVERRIDE_ID)
        val paramDeviceId = params[PARAM_DEVICE_ID]

        if (overrideId != null) {
            //a change without merge
            if (overrideId != DeviceId.temporaryCountlyDeviceId) {
                //the ID in force before this request, kept for an earlier merge request to name as its old ID
                currentPointDeviceId = overrideId
                overrideCache = currentPointDeviceId

                //with a merge request before this one, the ID of that merge is in force here
                val earlierChange = lastDeviceIdChange(requests, a - 1, L)
                if (earlierChange != null && earlierChange.withMerge) {
                    oldDeviceId = overrideCache
                    currentPointDeviceId = earlierChange.deviceId
                }
            }
            params[PARAM_DEVICE_ID] = currentPointDeviceId
        } else if (paramDeviceId != null) {
            //a merge request
            if (paramDeviceId == DeviceId.temporaryCountlyDeviceId) {
                params[PARAM_DEVICE_ID] = currentPointDeviceId
            } else {
                //the old ID is that of the merge request before this one, or the one a change without merge left
                val earlierChange = lastDeviceIdChange(requests, a - 1, L)
                if (earlierChange != null) {
                    if (earlierChange.withMerge) {
                        oldDeviceId = earlierChange.deviceId
                    }
                } else {
                    oldDeviceId = overrideCache
                }

                currentPointDeviceId = oldDeviceId
                //the request names its device ID already
                params[PARAM_OLD_DEVICE_ID] = oldDeviceId
            }
        } else {
            params[PARAM_DEVICE_ID] = currentPointDeviceId
        }

        withDeviceIds[a] = Utils.combineParamsIntoRequest(params)
    }

    return RequestsWithDeviceIds(withDeviceIds, deviceId, deviceIdOfAMergeRequest)
}

/** A device ID that a request names, and whether as a merge request does or as a change without merge. */
private class DeviceIdChange(val deviceId: String, val withMerge: Boolean)

/**
 * The last request of [requests] up to [index] that names a device ID other than the temporary one, as "device_id"
 * or as "override_id"; null when none does.
 */
private fun lastDeviceIdChange(requests: List<String>, index: Int, L: ModuleLog): DeviceIdChange? {
    for (a in index downTo 0) {
        val params = Utils.splitIntoParams(requests[a], L)
        val deviceId = params[PARAM_DEVICE_ID]
        val overrideId = params[PARAM_OVERRIDE_ID]
        if (deviceId != null) {
            if (deviceId != DeviceId.temporaryCountlyDeviceId) {
                return DeviceIdChange(deviceId, true)
            }
        } else if (overrideId != null) {
            if (overrideId != DeviceId.temporaryCountlyDeviceId) {
                return DeviceIdChange(overrideId, false)
            }
        }
    }
    return null
}
