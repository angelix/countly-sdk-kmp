// What the platform's official Countly SDK stored, for an app that moves from it to this SDK: the Countly Android
// SDK's SharedPreferences on Android, the Countly iOS SDK's queue file and user defaults on iOS. The JVM has no
// official SDK whose storage this SDK reads.
package ly.count.kmp.sdk

/**
 * What an official SDK stored, as this SDK keeps it: the device ID with its type, both null when it stored none, the
 * queued requests from the earliest on, each naming its device ID, and the events not yet in a request.
 */
internal class OfficialSdkData(
    val deviceId: String?,
    val deviceIdType: DeviceIdType?,
    val requests: List<String>,
    val events: List<Event>,
)

/** The key under which this SDK notes in an official SDK's storage that it migrated what the storage held. */
internal const val OFFICIAL_SDK_MIGRATED_KEY = "ly.count.kmp.sdk.migrated"

/** The storage of the platform's official Countly SDK. */
internal interface OfficialSdkStorage {
    /**
     * What the official SDK stored. Null when nothing is to be taken at this init: the storage was migrated already
     * ([markMigrated]), or it can not be read yet, as before the device's first unlock. [customDeviceIdProvided] says
     * whether the config gives a device ID, which tells the type of a stored ID that has none.
     */
    fun read(customDeviceIdProvided: Boolean): OfficialSdkData?

    /**
     * Removes the queues and notes in the storage that it was migrated, so that nothing sends the queues a second
     * time and no later [read] gives the storage's data again. The device ID stays, for the official SDK. False
     * when the note could not be written, so that a later process finds the storage as it was.
     */
    fun markMigrated(): Boolean
}

/** The storage of the platform's official Countly SDK in this app, null where there is none to read. */
internal expect fun createOfficialSdkStorage(context: PlatformContext, L: ModuleLog): OfficialSdkStorage?
