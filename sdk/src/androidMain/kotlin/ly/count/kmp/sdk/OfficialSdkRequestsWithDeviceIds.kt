// Gives the requests that an official Countly Android SDK queued before its data layout 4 the device IDs they are
// sent under. Before that layout a request named a device ID only where the ID changed, and the SDK added the
// current one when it sent the request; from layout 4 on, and in this SDK, every queued request names its own.
// Which ID a request gets follows the Countly Android SDK's migration from layout 3 to 4.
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
 *
 * A queued request names its IDs URL-encoded, and the official SDK encoded the stored ID when it added it to a
 * request it sent: the stored ID goes into the requests encoded, and the ID of a merge request is the device ID
 * decoded. Every other parameter of a request stays as it was queued.
 */
internal fun requestsWithDeviceIds(requests: List<String>, storedDeviceId: String): RequestsWithDeviceIds {
    val queued = requests.map { QueuedRequest(it) }
    var currentPointDeviceId = UtilsNetworking.urlEncodeString(storedDeviceId)
    var oldDeviceId = ""
    var overrideCache = currentPointDeviceId
    var deviceId = storedDeviceId
    var deviceIdOfAMergeRequest = false

    //the ID of the last merge request is not stored yet, so with one in the queue that is the latest device ID
    val lastChange = lastDeviceIdChange(queued, queued.size - 1)
    if (lastChange != null && lastChange.withMerge) {
        oldDeviceId = currentPointDeviceId
        currentPointDeviceId = lastChange.deviceId
        deviceId = UtilsNetworking.urlDecodeString(lastChange.deviceId)
        deviceIdOfAMergeRequest = true
    }

    for (a in queued.indices.reversed()) {
        val request = queued[a]
        val overrideId = request.value(PARAM_OVERRIDE_ID)
        val paramDeviceId = request.value(PARAM_DEVICE_ID)

        if (overrideId != null) {
            //a change without merge
            request.remove(PARAM_OVERRIDE_ID)
            if (overrideId != DeviceId.temporaryCountlyDeviceId) {
                //the ID in force before this request, kept for an earlier merge request to name as its old ID
                currentPointDeviceId = overrideId
                overrideCache = currentPointDeviceId

                //with a merge request before this one, the ID of that merge is in force here
                val earlierChange = lastDeviceIdChange(queued, a - 1)
                if (earlierChange != null && earlierChange.withMerge) {
                    oldDeviceId = overrideCache
                    currentPointDeviceId = earlierChange.deviceId
                }
            }
            request.put(PARAM_DEVICE_ID, currentPointDeviceId)
        } else if (paramDeviceId != null) {
            //a merge request
            if (paramDeviceId == DeviceId.temporaryCountlyDeviceId) {
                request.put(PARAM_DEVICE_ID, currentPointDeviceId)
            } else {
                //the old ID is that of the merge request before this one, or the one a change without merge left
                val earlierChange = lastDeviceIdChange(queued, a - 1)
                if (earlierChange != null) {
                    if (earlierChange.withMerge) {
                        oldDeviceId = earlierChange.deviceId
                    }
                } else {
                    oldDeviceId = overrideCache
                }

                currentPointDeviceId = oldDeviceId
                //the request names its device ID already
                request.put(PARAM_OLD_DEVICE_ID, oldDeviceId)
            }
        } else {
            request.put(PARAM_DEVICE_ID, currentPointDeviceId)
        }
    }

    return RequestsWithDeviceIds(queued.map { it.toString() }, deviceId, deviceIdOfAMergeRequest)
}

/**
 * A queued request as its "key=value" entries, each as it was queued: one with an empty value stays, as the
 * "location=" that the official SDK queues for a user without location, so that the server looks none up.
 */
private class QueuedRequest(request: String) {
    private val entries = request.split("&").filterTo(ArrayList()) { it.isNotEmpty() }

    /** The value the request names for [key], null when it names none or an empty one. */
    fun value(key: String): String? =
        entries.lastOrNull { it.startsWith("$key=") }?.substring(key.length + 1)?.takeIf { it.isNotEmpty() }

    fun remove(key: String) {
        entries.removeAll { it.startsWith("$key=") }
    }

    /** Names [value] for [key], where the request names one for it, or else at its end. */
    fun put(key: String, value: String) {
        val position = entries.indexOfFirst { it.startsWith("$key=") }
        remove(key)
        entries.add(if (position < 0) entries.size else position, "$key=$value")
    }

    override fun toString(): String = entries.joinToString("&")
}

/** A device ID that a request names, URL-encoded, and whether as a merge request does or as a change without merge. */
private class DeviceIdChange(val deviceId: String, val withMerge: Boolean)

/**
 * The last request of [requests] up to [index] that names a device ID other than the temporary one, as "device_id"
 * or as "override_id"; null when none does.
 */
private fun lastDeviceIdChange(requests: List<QueuedRequest>, index: Int): DeviceIdChange? {
    for (a in index downTo 0) {
        val deviceId = requests[a].value(PARAM_DEVICE_ID)
        val overrideId = requests[a].value(PARAM_OVERRIDE_ID)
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
