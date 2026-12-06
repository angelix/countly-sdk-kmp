// The remote config values as they are stored: one JSON object holding, for each key, its value and whether it was
// downloaded for the current user. Reads them from and writes them to their stored text, merges downloaded values
// in, marks them as cached or clears them, and hands them out as RCData in the types the SDK exposes.
package ly.count.kmp.sdk.internal

import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.RCData
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject

/**
 * The stored remote config values. [L] is the logger of the Countly instance that owns them: remote config values
 * are customer data, so this store's diagnostics must reach that instance's log listener and not another instance's.
 */
internal class RemoteConfigValueStore private constructor(
    var values: JSONObject,
    val valuesCanBeCached: Boolean,
    private val L: ModuleLog,
) {
    //  Structure of the JSON objects we will have
    //   {
    //      "key": {
    //          "v": "value",
    //          "c": 0
    //      }
    //   }

    //========================================
    // CLEANSING
    //========================================

    /** Marks every value as cached, an earlier user's, when values can be cached, and clears them otherwise. */
    fun cacheClearValues() {
        if (!valuesCanBeCached) {
            clearValues()
            return
        }

        for (key in values.keys().asSequence().toList()) {
            val value = values.optJSONObject(key)

            if (value == null) {
                val badVal = values.opt(key)
                L.w("[RemoteConfigValueStore] cacheClearValues, stored entry was not a JSON object, key:[$key] value:[$badVal]")
                continue
            }

            try {
                value.put(keyCacheFlag, cacheValCached)
                values.put(key, value)
            } catch (e: Exception) {
                L.e("[RemoteConfigValueStore] cacheClearValues, Failed caching remote config values, $e")
            }
        }
    }

    fun clearValues() {
        values = JSONObject()
    }

    //========================================
    // MERGING
    //========================================

    /** Stores [newValues] as values of the current user, after removing every stored value when [fullUpdate]. */
    fun mergeValues(newValues: Map<String, RCData>, fullUpdate: Boolean) {
        L.v("[RemoteConfigValueStore] mergeValues, stored values C:" + values.length() + "provided values C:" + newValues.size)

        if (fullUpdate) {
            clearValues()
        }

        for ((key, data) in newValues) {
            val newObj = JSONObject()
            try {
                newObj.put(keyValue, RemoteConfigHelper.storedValue(data.value))
                newObj.put(keyCacheFlag, cacheValFresh)
                values.put(key, newObj)
            } catch (e: Exception) {
                L.e("[RemoteConfigValueStore] Failed merging remote config values")
            }
        }
        L.v("[RemoteConfigValueStore] merging done:$values")
    }

    //========================================
    // GET VALUES
    //========================================

    /** The value of [key]; a null value of the current user when there is none. */
    fun getValue(key: String): RCData {
        val res = RCData(null, true)
        try {
            val rcObj = values.optJSONObject(key) ?: return res
            res.value = RemoteConfigHelper.publicValue(rcObj.get(keyValue))
            res.isCurrentUsersData = rcObj.getInt(keyCacheFlag) != cacheValCached
            return res
        } catch (ex: Exception) {
            L.e("[RemoteConfigValueStore] Got JSON exception while calling 'getValue': $ex")
        }
        return res
    }

    /** Every stored value, by key, in the order they are stored; entries that can not be read are left out. */
    fun getAllValues(): Map<String, RCData> {
        val ret = LinkedHashMap<String, RCData>()

        for (key in values.keys()) {
            try {
                val rcObj = values.optJSONObject(key) ?: continue
                val rcObjVal = RemoteConfigHelper.publicValue(rcObj.opt(keyValue))
                val rcObjCache = rcObj.getInt(keyCacheFlag)
                ret[key] = RCData(rcObjVal, rcObjCache != cacheValCached)
            } catch (ex: Exception) {
                L.e("[RemoteConfigValueStore] Got JSON exception while calling 'getAllValues': $ex")
            }
        }

        return ret
    }

    //========================================
    // SERIALIZATION, DESERIALIZATION
    //========================================

    fun dataToString(): String = values.toString()

    companion object {
        const val keyValue: String = "v"
        const val keyCacheFlag: String = "c"
        const val cacheValCached: Int = 0
        const val cacheValFresh: Int = 1

        /**
         * The values stored as [storageString]; none when it is null, empty or not JSON. [L] is the logger of the
         * instance that owns these values, so their diagnostics never reach another instance's log listener.
         */
        fun dataFromString(storageString: String?, valuesShouldBeCached: Boolean, L: ModuleLog): RemoteConfigValueStore {
            if (storageString.isNullOrEmpty()) {
                return RemoteConfigValueStore(JSONObject(), valuesShouldBeCached, L)
            }

            val values = try {
                JSONObject(storageString)
            } catch (e: JSONException) {
                L.e("[RemoteConfigValueStore] Couldn't decode RemoteConfigValueStore successfully: $e")
                JSONObject()
            }
            return RemoteConfigValueStore(values, valuesShouldBeCached, L)
        }
    }
}
