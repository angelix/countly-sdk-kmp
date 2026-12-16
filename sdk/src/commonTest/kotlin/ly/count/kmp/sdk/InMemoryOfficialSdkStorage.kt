// The storage of an official Countly SDK held in memory, for the tests of the migration from it: what a test says
// the official SDK stored, whether it can be read, and what the migration did to it.
package ly.count.kmp.sdk

internal class InMemoryOfficialSdkStorage(
    var deviceId: String? = null,
    var deviceIdType: DeviceIdType? = null,
    var requests: List<String> = emptyList(),
    var events: List<Event> = emptyList(),
) : OfficialSdkStorage {
    /** Whether the storage can be read; false stands for a device that was not unlocked yet. */
    var readable = true

    /** What reading the storage fails with, when set. */
    var readFailure: Exception? = null

    /** Runs when the migration marks the storage as migrated, before the storage removes its queues. */
    var beforeMarkedMigrated: () -> Unit = {}

    /** Whether the storage can be marked as migrated; false stands for a storage whose write fails. */
    var markCanBeWritten = true

    /** Whether the migration marked the storage as migrated. */
    var migrated = false
        private set

    /** How many times the storage was read. */
    var readCount = 0
        private set

    /** Whether the last read was told that the config gives a device ID. */
    var customDeviceIdProvided: Boolean? = null
        private set

    override fun read(customDeviceIdProvided: Boolean): OfficialSdkData? {
        readCount++
        this.customDeviceIdProvided = customDeviceIdProvided
        readFailure?.let { throw it }
        if (migrated || !readable) {
            return null
        }
        return OfficialSdkData(deviceId, deviceIdType, requests, events)
    }

    override fun markMigrated(): Boolean {
        beforeMarkedMigrated()
        if (!markCanBeWritten) {
            return false
        }
        requests = emptyList()
        events = emptyList()
        migrated = true
        return true
    }
}
