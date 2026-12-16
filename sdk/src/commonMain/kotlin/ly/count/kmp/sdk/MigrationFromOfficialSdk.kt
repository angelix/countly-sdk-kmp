// The migration from the platform's official Countly SDK, for an app that moves from it to this SDK: the store takes
// the device ID, the queued requests and the recorded events that the official SDK stored.
package ly.count.kmp.sdk

/**
 * Takes what [official] holds into this store: its device ID, unless the store has one of its own, and its requests
 * and events, before the queued ones. [customDeviceIdProvided] says whether the config gives a device ID.
 *
 * Each step leaves out what the store already holds, and the official storage is marked last, once storage holds
 * what was taken: after a process that ended in the middle, the next call takes the rest and nothing twice. Storage
 * that can not be read changes nothing, and neither failure reaches the caller.
 *
 * When storage could not write what was taken, or the official storage its mark, the official storage keeps its
 * data, so that no process ends with the data in neither. The next call takes it again, and leaves out only what
 * the store holds then: a request that was sent meanwhile is sent a second time.
 */
internal fun CountlyStore.migrateFromOfficialSdk(official: OfficialSdkStorage, customDeviceIdProvided: Boolean, L: ModuleLog) {
    //what was taken could not be told from the requests the queue holds, nor be written before the official queues go
    if (requestQueueNotReadYet()) {
        L.w("[MigrationFromOfficialSdk] The request queue can not be read yet, the official SDK's data is left for the next init")
        return
    }
    val data = try {
        official.read(customDeviceIdProvided)
    } catch (e: Exception) {
        L.e("[MigrationFromOfficialSdk] The official SDK's storage could not be read, nothing of it is migrated, [$e]")
        return
    } ?: return

    val deviceId = data.deviceId
    val deviceIdType = data.deviceIdType
    val takesDeviceId = getDeviceID() == null && deviceId != null && deviceIdType != null
    if (takesDeviceId) {
        setDeviceID(deviceId)
        setDeviceIDType(deviceIdType.name)
    }
    addBeforeQueuedRequests(data.requests)
    addBeforeQueuedEvents(data.events)
    //what was taken outlives the process before the official SDK's storage gives its queues up
    if (!flush()) {
        L.w("[MigrationFromOfficialSdk] What was taken could not be written to storage, the official SDK's data is left for the next init")
        return
    }
    val marked = try {
        official.markMigrated()
    } catch (e: Exception) {
        L.e("[MigrationFromOfficialSdk] The official SDK's storage could not be marked as migrated, the next init tries again, [$e]")
        return
    }
    if (!marked) {
        L.w("[MigrationFromOfficialSdk] The official SDK's storage could not be marked as migrated, the next init tries again")
        return
    }
    L.i("[MigrationFromOfficialSdk] Took the official SDK's data: its device ID [$takesDeviceId], requests [${data.requests.size}], events [${data.events.size}]")
}
