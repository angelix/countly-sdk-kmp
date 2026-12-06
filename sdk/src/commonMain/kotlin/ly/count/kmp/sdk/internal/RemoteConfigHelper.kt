// Helpers of the remote config module: the downloaded values as RCData, the key lists a download names, the A/B test
// variants and experiments the server answers with, and the conversions between the values as stored and the values
// the SDK hands out, where objects and arrays are kotlinx JSON.
package ly.count.kmp.sdk.internal

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.ExperimentInformation
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.ModuleRemoteConfig
import ly.count.kmp.sdk.RCData
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import ly.count.kmp.sdk.internal.json.toJSONArray
import ly.count.kmp.sdk.internal.json.toJSONObject
import ly.count.kmp.sdk.internal.json.toJsonArray
import ly.count.kmp.sdk.internal.json.toJsonObject

internal object RemoteConfigHelper {
    /**
     * The values of a download answer, each as a value of the current user. [L] is the logger of the instance these
     * downloaded values belong to, so a parse failure is reported to that instance's log listener.
     */
    fun DownloadedValuesIntoMap(jsonObject: JSONObject?, L: ModuleLog): Map<String, RCData> {
        val ret = LinkedHashMap<String, RCData>()

        if (jsonObject == null) {
            return ret
        }

        for (key in jsonObject.keys()) {
            try {
                val value = jsonObject.get(key)
                ret[key] = RCData(publicValue(value), true)
            } catch (e: Exception) {
                L.e("[RemoteConfigValueStore] Failed merging new remote config values")
            }
        }

        return ret
    }

    /**
     * Decide which keys to use
     * Useful if both 'keysExcept' and 'keysOnly' set
     *
     * @return the keys to include, then the keys to exclude, each as a JSON array, or null when not used
     */
    fun prepareKeysIncludeExclude(keysOnly: Array<String>?, keysExcept: Array<String>?, L: ModuleLog): Array<String?> {
        val res = arrayOfNulls<String>(2) //0 - include, 1 - exclude

        try {
            if (keysOnly != null && keysOnly.isNotEmpty()) {
                //include list takes precedence
                //if there is at least one item, use it
                val includeArray = JSONArray()
                for (key in keysOnly) {
                    includeArray.put(key)
                }
                res[0] = includeArray.toString()
            } else if (keysExcept != null && keysExcept.isNotEmpty()) {
                //include list was not used, use the exclude list
                val excludeArray = JSONArray()
                for (key in keysExcept) {
                    excludeArray.put(key)
                }
                res[1] = excludeArray.toString()
            }
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] prepareKeysIncludeExclude, Failed at preparing keys, [$ex]")
        }

        return res
    }

    /**
     * Converts A/B testing variants fetched from the server (JSONObject) into a map
     *
     * @param variantsObj - JSON Object fetched from the server
     * @return the names of each key's variants, by the key; keys whose value is not an array are left out
     */
    fun convertVariantsJsonToMap(variantsObj: JSONObject, L: ModuleLog): Map<String, Array<String>> {
        val resultMap = LinkedHashMap<String, Array<String>>()
        val tempVariantColl = ArrayList<String>(5)

        try {
            for (key in variantsObj.keys()) {
                val value = variantsObj.get(key)

                if (value !is JSONArray) {
                    //we only care about json arrays, all other values are skipped
                    continue
                }

                tempVariantColl.clear()

                for (j in 0 until value.length()) {
                    val variantObject = value.optJSONObject(j)

                    //skip for null values
                    if (variantObject == null || variantObject.isNull(ModuleRemoteConfig.variantObjectNameKey)) {
                        continue
                    }

                    tempVariantColl.add(variantObject.optString(ModuleRemoteConfig.variantObjectNameKey))
                }

                //write the filtered array to map
                resultMap[key] = tempVariantColl.toTypedArray()
            }
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] convertVariantsJsonToMap, failed parsing:[$ex]")
            return LinkedHashMap()
        }

        return resultMap
    }

    /**
     * Converts A/B testing info fetched from the server (JSONObject) into a map
     *
     * @param experimentObj - JSON Object fetched from the server, its array of experiments under "jsonArray"
     * @return the experiments by their IDs; none when any of them can not be read
     */
    fun convertExperimentInfoJsonToMap(experimentObj: JSONObject, L: ModuleLog): Map<String, ExperimentInformation> {
        val experimentInfoMap = LinkedHashMap<String, ExperimentInformation>()
        L.i("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, parsing:[$experimentObj]")

        if (!experimentObj.has("jsonArray")) {
            L.e("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, no json array found ")
            return experimentInfoMap
        }

        val jsonArray = experimentObj.optJSONArray("jsonArray")

        L.i("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, array:[$jsonArray]")

        if (jsonArray == null) {
            return experimentInfoMap
        }

        try {
            for (i in 0 until jsonArray.length()) {
                val jsonObject = jsonArray.getJSONObject(i)
                L.i("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, object:[$jsonObject]")
                val expID = jsonObject.getString("id")
                val expName = jsonObject.getString("name")
                val expDescription = jsonObject.getString("description")
                val currentVariant = jsonObject.optString("currentVariant")

                val variantsObject = jsonObject.getJSONObject("variants")
                val variantsMap = LinkedHashMap<String, Map<String, Any?>>()

                for (variantName in variantsObject.keys()) {
                    val variantDetails = variantsObject.getJSONObject(variantName)
                    L.i("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, details:[$variantDetails]")
                    val variantMap = LinkedHashMap<String, Any?>()

                    for (key in variantDetails.keys()) {
                        variantMap[key] = publicValue(variantDetails.get(key))
                    }

                    variantsMap[variantName] = variantMap
                }

                val experimentInfo = ExperimentInformation(expID, expName, expDescription, currentVariant, variantsMap)
                experimentInfoMap[expID] = experimentInfo
            }
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, failed parsing:[$ex]")
            return LinkedHashMap()
        }

        L.i("[ModuleRemoteConfig] convertExperimentInfoJsonToMap, conversion result:[$experimentInfoMap]")
        return experimentInfoMap
    }

    /** The value the SDK hands out for a stored [value]: kotlinx JSON for objects, arrays and JSON null. */
    fun publicValue(value: Any?): Any? = when {
        value === JSONObject.NULL -> JsonNull
        value is JSONObject -> value.toJsonObject()
        value is JSONArray -> value.toJsonArray()
        else -> value
    }

    /** The value stored for a [value] the SDK hands out. */
    fun storedValue(value: Any?): Any? = when (value) {
        is JsonNull -> JSONObject.NULL
        is JsonObject -> value.toJSONObject()
        is JsonArray -> value.toJSONArray()
        else -> value
    }
}
