// A recorded event as the event queue holds it, and its JSON form: the form events are stored in and
// sent to the server in.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject

/**
 * An event in the event queue. Two events are equal when their key, timestamp, hour, day of week,
 * IDs and segmentation are equal; count, sum and duration are not compared.
 */
internal class Event() {
    var key: String? = null
    var segmentation: MutableMap<String, Any>? = null
    var count: Int = 0
    var sum: Double = 0.0
    var dur: Double = 0.0
    var timestamp: Long = 0L
    var hour: Int = 0
    var dow: Int = 0
    var id: String? = null
    var pvid: String? = null
    var cvid: String? = null
    var peid: String? = null

    /** Start of a timed event on [UtilsTime.monotonicTimeMs]. Not serialized. */
    var monotonicStartMs: Long = 0L

    constructor(key: String, timestamp: Long, hour: Int, dow: Int) : this() {
        this.key = key
        this.timestamp = timestamp
        this.hour = hour
        this.dow = dow
    }

    /**
     * Returns the event's JSON form. Arrays and lists in the segmentation become JSON arrays, and an
     * empty segmentation is left out. When the sum is NaN or infinite the sum and duration are left
     * out and a warning is logged to [L], the logger of the instance that owns this event.
     */
    fun toJSON(L: ModuleLog): JSONObject {
        val json = JSONObject()
        try {
            json.put(KEY_KEY, key)
            json.put(COUNT_KEY, count)
            json.put(TIMESTAMP_KEY, timestamp)
            json.put(HOUR_KEY, hour)
            json.put(DAY_OF_WEEK_KEY, dow)

            //set the ID's only if they are not 'null'
            json.putOpt(ID_KEY, id)
            json.putOpt(PV_ID_KEY, pvid)
            json.putOpt(CV_ID_KEY, cvid)
            json.putOpt(PE_ID_KEY, peid)

            val segmentation = segmentation
            if (!segmentation.isNullOrEmpty()) {
                //we only write to the segmentation key if it contains at least one entry
                //we don't want to write an empty object
                val jobj = JSONObject()
                for ((segmentationKey, value) in segmentation) {
                    jobj.put(segmentationKey, jsonValueOf(value))
                }
                json.put(SEGMENTATION_KEY, jobj)
            }

            // we put in the sum last, the only reason that a JSONException would be thrown
            // would be if sum is NaN or infinite, so in that case, at least we will return
            // a JSON object with the rest of the fields populated
            json.put(SUM_KEY, sum)

            //set duration only if it has any useful value
            if (dur > 0) {
                json.put(DUR_KEY, dur)
            }
        } catch (e: JSONException) {
            L.w("Got exception converting an Event to JSON", e)
        }
        return json
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Event) {
            return false
        }
        return key == other.key &&
            timestamp == other.timestamp &&
            hour == other.hour &&
            dow == other.dow &&
            id == other.id &&
            pvid == other.pvid &&
            cvid == other.cvid &&
            peid == other.peid &&
            segmentation == other.segmentation
    }

    override fun hashCode(): Int =
        (key?.hashCode() ?: 1) xor
            (segmentation?.hashCode() ?: 1) xor
            (id?.hashCode() ?: 1) xor
            (pvid?.hashCode() ?: 1) xor
            (cvid?.hashCode() ?: 1) xor
            (peid?.hashCode() ?: 1) xor
            (if (timestamp != 0L) timestamp.toInt() else 1)

    companion object {
        const val SEGMENTATION_KEY = "segmentation"
        const val KEY_KEY = "key"
        const val COUNT_KEY = "count"
        const val SUM_KEY = "sum"
        const val DUR_KEY = "dur"
        const val TIMESTAMP_KEY = "timestamp"
        const val DAY_OF_WEEK_KEY = "dow"
        const val HOUR_KEY = "hour"
        const val ID_KEY = "id"
        const val PV_ID_KEY = "pvid"
        const val CV_ID_KEY = "cvid"
        const val PE_ID_KEY = "peid"

        /**
         * Builds an event from its JSON form. Segmentation values that are null or of an unsupported
         * type are skipped, and the segmentation keeps the JSON's key order. Returns null when the
         * key is missing, null or empty, or when the JSON cannot be read, which is logged to [L].
         */
        fun fromJSON(json: JSONObject, L: ModuleLog): Event? {
            var event: Event? = Event()
            try {
                event!!.apply {
                    if (!json.isNull(KEY_KEY)) {
                        key = json.getString(KEY_KEY)
                    }
                    count = json.optInt(COUNT_KEY)
                    sum = json.optDouble(SUM_KEY, 0.0)
                    dur = json.optDouble(DUR_KEY, 0.0)
                    timestamp = json.optLong(TIMESTAMP_KEY)
                    hour = json.optInt(HOUR_KEY)
                    dow = json.optInt(DAY_OF_WEEK_KEY)

                    // the parsed ID's might not be set or it might be set as null
                    if (!json.isNull(ID_KEY)) {
                        id = json.getString(ID_KEY)
                    }
                    if (!json.isNull(PV_ID_KEY)) {
                        pvid = json.getString(PV_ID_KEY)
                    }
                    if (!json.isNull(CV_ID_KEY)) {
                        cvid = json.getString(CV_ID_KEY)
                    }
                    if (!json.isNull(PE_ID_KEY)) {
                        peid = json.getString(PE_ID_KEY)
                    }

                    if (!json.isNull(SEGMENTATION_KEY)) {
                        //we would also enter here if segmentation was set to an empty object
                        segmentation = segmentationFromJSON(json.getJSONObject(SEGMENTATION_KEY))
                    }
                }
            } catch (e: JSONException) {
                L.w("Got exception converting JSON to an Event", e)
                event = null
            }

            //if the event doesn't even have a key, return 'null' since it's not a valid event
            return event?.takeIf { !it.key.isNullOrEmpty() }
        }

        /** The supported values of [segm], or null when there are none. */
        private fun segmentationFromJSON(segm: JSONObject): MutableMap<String, Any>? {
            //we only create the map if we would write to it
            var segmentation: MutableMap<String, Any>? = null
            for (segmentationKey in segm.keys()) {
                if (segm.isNull(segmentationKey)) {
                    continue
                }
                val value = segm.get(segmentationKey)
                if (UtilsInternalLimits.isSupportedDataType(value)) {
                    if (segmentation == null) {
                        segmentation = LinkedHashMap()
                    }
                    segmentation[segmentationKey] = value
                }
            }
            return segmentation
        }

        /** [value] as a JSON value: arrays and lists become [JSONArray], anything else stays as it is. */
        private fun jsonValueOf(value: Any): Any = when (value) {
            is List<*> -> JSONArray(value)
            is Array<*>, is IntArray, is LongArray, is DoubleArray, is FloatArray,
            is BooleanArray, is ShortArray, is ByteArray, is CharArray -> JSONArray(array = value)
            else -> value
        }
    }
}
