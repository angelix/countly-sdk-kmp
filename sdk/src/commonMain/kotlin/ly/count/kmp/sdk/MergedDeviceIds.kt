// The device IDs the server was asked to merge into another during a run, to find the ID a user is known under now
// from one it had before. The gathered SDK logs use it: a batch taken before a merge and queued after it goes out
// under the ID its user was merged into, as the server knows the other no more.
package ly.count.kmp.sdk

/** Follows a device ID through the merges noted with [merge]. Not thread safe: what uses it guards it. */
internal class MergedDeviceIds {
    /** Each merged device ID with the ID it was merged into. */
    private val mergedInto = HashMap<String, String>()

    /** Notes that the user of [mergedDeviceId] is merged into [deviceId]. */
    fun merge(mergedDeviceId: String, deviceId: String) {
        //the ID merged into is the user's from here on, whatever it was merged into before
        mergedInto.remove(deviceId)
        mergedInto[mergedDeviceId] = deviceId
    }

    /** The ID that the user of [deviceId] is known under after the merges noted so far. */
    fun current(deviceId: String?): String? {
        var current = deviceId
        while (true) {
            current = mergedInto[current] ?: return current
        }
    }

    /** Forgets every merge. */
    fun clear() {
        mergedInto.clear()
    }
}
