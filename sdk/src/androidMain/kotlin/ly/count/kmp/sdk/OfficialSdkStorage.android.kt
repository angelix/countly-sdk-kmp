// The storage of the official Countly SDK on Android: the SharedPreferences file COUNTLY_STORE, where the Countly
// Android SDK keeps its device ID, its request queue and its event queue under the keys this SDK uses in its own
// file. The Android SDK's data layout has a version; in the layouts before 4 a queued request does not name its
// device ID, so those requests get theirs when they are read.
package ly.count.kmp.sdk

import android.content.Context
import android.content.SharedPreferences
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject

internal actual fun createOfficialSdkStorage(context: PlatformContext, L: ModuleLog): OfficialSdkStorage? =
    CountlyAndroidSdkStorage(context.context.getSharedPreferences(OFFICIAL_SDK_PREFERENCES_FILE, Context.MODE_PRIVATE), L)

/** The SharedPreferences file of the Countly Android SDK. */
private const val OFFICIAL_SDK_PREFERENCES_FILE = "COUNTLY_STORE"

/** The newest data layout of the Countly Android SDK that this SDK reads. */
private const val NEWEST_KNOWN_LAYOUT = 4

/** The layout from which every queued request names its device ID. */
private const val LAYOUT_OF_REQUESTS_WITH_DEVICE_IDS = 4

private const val KEY_LAYOUT = "SCHEMA_VERSION"
private const val KEY_DEVICE_ID = "ly.count.android.api.DeviceId.id"
private const val KEY_DEVICE_ID_TYPE = "ly.count.android.api.DeviceId.type"
private const val KEY_REQUESTS = "CONNECTIONS"
private const val KEY_EVENTS = "EVENTS"

/** The device ID type of the official SDK's versions that used the advertising ID as the device ID. */
private const val DEVICE_ID_TYPE_ADVERTISING_ID = "ADVERTISING_ID"

/** What the Countly Android SDK stored in [preferences]. */
private class CountlyAndroidSdkStorage(private val preferences: SharedPreferences, private val L: ModuleLog) : OfficialSdkStorage {
    override fun read(customDeviceIdProvided: Boolean): OfficialSdkData? {
        if (valueOrNull { preferences.getBoolean(OFFICIAL_SDK_MIGRATED_KEY, false) } == true) {
            return null
        }

        //a file without a version is from before the layouts had one
        val layout = valueOrNull { preferences.getInt(KEY_LAYOUT, 0) } ?: 0
        if (layout > NEWEST_KNOWN_LAYOUT) {
            L.w("[OfficialSdkStorage] The official SDK stored its data in the layout [$layout], which this SDK does not know, nothing of it is migrated")
            return null
        }

        var deviceId = stringOrNull(KEY_DEVICE_ID)?.takeIf { it.isNotEmpty() }
        var deviceIdType = deviceId?.let { deviceIdType(stringOrNull(KEY_DEVICE_ID_TYPE), customDeviceIdProvided) }

        //an entry without text is no request, and this SDK's queue would not give it up
        var requests = stringOrNull(KEY_REQUESTS).orEmpty().splitDroppingTrailingEmpty(CountlyStore.DELIMITER).filter { it.isNotEmpty() }
        if (layout < LAYOUT_OF_REQUESTS_WITH_DEVICE_IDS && requests.isNotEmpty()) {
            val storedDeviceId = deviceId
            if (storedDeviceId == null) {
                L.w("[OfficialSdkStorage] The official SDK stored [${requests.size}] requests without device IDs and no device ID to send them under, they are not migrated")
                requests = emptyList()
            } else {
                val withDeviceIds = requestsWithDeviceIds(requests, storedDeviceId)
                requests = withDeviceIds.requests
                if (withDeviceIds.deviceIdOfAMergeRequest) {
                    //the ID an app changes to with a merge is one it supplies
                    deviceId = withDeviceIds.deviceId
                    deviceIdType = DeviceIdType.DEVELOPER_SUPPLIED
                }
            }
        }

        return OfficialSdkData(deviceId, deviceIdType, requests, events())
    }

    override fun markMigrated(): Boolean =
        //one commit, so the file never holds the queues with the mark or neither
        preferences.edit().remove(KEY_REQUESTS).remove(KEY_EVENTS).putBoolean(OFFICIAL_SDK_MIGRATED_KEY, true).commit()

    /**
     * The type of a stored device ID whose stored type is [storedType]. A type this SDK does not have, as the
     * advertising ID the Android SDK gave up, is an ID the SDK generated. An ID without a type is from before the
     * Android SDK stored one: the app's own when the config gives a device ID, as the Android SDK took it.
     */
    private fun deviceIdType(storedType: String?, customDeviceIdProvided: Boolean): DeviceIdType = when (storedType) {
        null -> if (customDeviceIdProvided) DeviceIdType.DEVELOPER_SUPPLIED else DeviceIdType.OPEN_UDID
        DEVICE_ID_TYPE_ADVERTISING_ID -> DeviceIdType.OPEN_UDID
        else -> DeviceIdType.entries.firstOrNull { it.name == storedType } ?: DeviceIdType.OPEN_UDID
    }

    /** The events of the event queue; a text that is not an event, or an event without a key, is left out. */
    private fun events(): List<Event> =
        stringOrNull(KEY_EVENTS).orEmpty().splitDroppingTrailingEmpty(CountlyStore.DELIMITER).mapNotNull { eventJson ->
            val event = try {
                Event.fromJSON(JSONObject(eventJson), L)
            } catch (e: JSONException) {
                null
            }
            if (event == null) {
                L.w("[OfficialSdkStorage] An event the official SDK stored can not be read and is not migrated")
            }
            event
        }

    private fun stringOrNull(key: String): String? = valueOrNull { preferences.getString(key, null) }

    /** What [read] gives, null when the file holds a value of another type under the key: not one the official SDK stored. */
    private inline fun <T> valueOrNull(read: () -> T): T? =
        try {
            read()
        } catch (e: ClassCastException) {
            null
        }
}
