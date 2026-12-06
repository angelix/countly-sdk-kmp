// Attribution: the direct attribution of the campaign that brought the user, and the indirect attribution of the
// user's advertising IDs, given in the config or recorded after init. Each is checked, the invalid values dropped with
// a warning, and sent through the request queue, which checks the attribution consent.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject

/** The attribution module of an SDK instance; the app reaches it through [Attribution]. */
public class ModuleAttribution internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    //interface for SDK users
    internal val attributionInterface: Attribution

    init {
        L.v("[ModuleAttribution] Initialising")

        attributionInterface = Attribution()
    }

    internal fun recordDirectAttributionInternal(campaignType: String?, campaignData: String?) {
        L.d("[ModuleAttribution] recordDirectAttributionInternal, campaign id:[$campaignType], user id:[$campaignData]")

        if (campaignType.isNullOrEmpty()) {
            L.w("[ModuleAttribution] recordDirectAttributionInternal, provided campaign type value is not valid. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        if (campaignData.isNullOrEmpty()) {
            L.w("[ModuleAttribution] recordDirectAttributionInternal, provided campaign data value is not valid. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        if (campaignType != "countly" && campaignType != "_special_test") {
            //stop execution if the type is not "countly"
            //this is a temporary exception
            L.w("[ModuleAttribution] recordDirectAttributionInternal, recording direct attribution with a type other than 'countly' is currently not supported. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        if (campaignType == "_special_test") {
            reportSpecialTestAttribution(campaignData)
        }

        if (campaignType == "countly") {
            reportCountlyAttribution(campaignData)
        }
    }

    /** Sends the campaign ID and campaign user of [campaignData], a JSON object with "cid" and an optional "cuid". */
    internal fun reportCountlyAttribution(campaignData: String) {
        val jObj = try {
            JSONObject(campaignData)
        } catch (e: JSONException) {
            L.w("[ModuleAttribution] recordDirectAttributionInternal, recording direct attribution data is not in the correct format. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        if (!jObj.has("cid")) {
            L.w("[ModuleAttribution] recordDirectAttributionInternal, direct attribution can't be recorded because the data does not contain the 'cid' value. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        val campaignId = try {
            jObj.getString("cid")
        } catch (e: JSONException) {
            L.e("[ModuleAttribution] recordDirectAttributionInternal, encountered issue while accessing 'cid'. Execution will be aborted.")
            return
        }

        if (campaignId.isEmpty()) {
            L.w("[ModuleAttribution] recordDirectAttributionInternal, 'cid' value can't be empty string. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        var campaignUserId: String? = null

        if (jObj.has("cuid")) {
            campaignUserId = try {
                jObj.getString("cuid")
            } catch (e: JSONException) {
                L.e("[ModuleAttribution] recordDirectAttributionInternal, encountered issue while accessing 'cuid'. Execution will be aborted.")
                return
            }

            if (campaignUserId.isEmpty()) {
                L.w("[ModuleAttribution] recordDirectAttributionInternal, 'cuid' value can't be empty string. value will be ignored.")
                healthTracker.recordLogCode("w700")
                campaignUserId = null
            }
        }

        requestQueueProvider.sendDirectAttributionCampaign(campaignId, campaignUserId)
    }

    internal fun reportSpecialTestAttribution(attributionData: String) {
        requestQueueProvider.sendDirectAttributionTest(attributionData)
    }

    internal fun recordIndirectAttributionInternal(attributionId: Map<String, String?>?) {
        L.d("[ModuleAttribution] recordIndirectAttributionInternal, attribution id:[$attributionId]")

        if (attributionId.isNullOrEmpty()) {
            L.w("[ModuleAttribution] recordIndirectAttributionInternal, provided id values are not valid. Execution will be aborted.")
            healthTracker.recordLogCode("w700")
            return
        }

        val jObj = JSONObject()
        for (entry in attributionId.entries) {
            // a map from Java code can hold a null key
            val key: String? = entry.key
            val value = entry.value

            if (key.isNullOrEmpty()) {
                L.w("[ModuleAttribution] recordIndirectAttributionInternal, provided key is not valid [$key].")
                healthTracker.recordLogCode("w700")
                continue
            }

            if (value.isNullOrEmpty()) {
                L.w("[ModuleAttribution] recordIndirectAttributionInternal, for the key[$key] the provided value is not valid [$value].")
                healthTracker.recordLogCode("w700")
                continue
            }

            jObj.put(key, value)
        }

        if (jObj.length() == 0) {
            L.w("[ModuleAttribution] recordIndirectAttributionInternal, no valid attribution values were provided")
            healthTracker.recordLogCode("w700")
            return
        }

        val attributionObj = jObj.toString()

        requestQueueProvider.sendIndirectAttribution(attributionObj)
    }

    override fun initFinished(config: CountlyConfig) {
        //check if any indirect attribution value is set
        val iaAttributionValues = config.iaAttributionValues
        if (iaAttributionValues != null) {
            if (iaAttributionValues.isEmpty()) {
                L.w("[ModuleAttribution] provided attribution ID for indirect attribution is empty string.")
                healthTracker.recordLogCode("w700")
            } else {
                recordIndirectAttributionInternal(iaAttributionValues)
            }
        }

        //checking if any direct attribution value is set
        val daCampaignType = config.daCampaignType
        val daCampaignData = config.daCampaignData
        if (daCampaignData != null || daCampaignType != null) {
            if (daCampaignType.isNullOrEmpty()) {
                L.w("[ModuleAttribution] Can't record direct attribution can't be recorded with an invalid campaign id.")
                healthTracker.recordLogCode("w700")
            } else {
                if (daCampaignData != null && daCampaignData.isEmpty()) {
                    L.w("[ModuleAttribution] For direct attribution the provided Campaign user ID can't be empty string.")
                    healthTracker.recordLogCode("w700")
                }
                recordDirectAttributionInternal(daCampaignType, daCampaignData)
            }
        }
    }

    //the module holds nothing that outlives its instance's run
    override fun halt() {
    }

    /** Recording the user's direct and indirect attribution. */
    public inner class Attribution internal constructor() {
        /**
         * Report direct user attribution
         *
         * @param campaignType the type of the campaign: "countly"
         * @param campaignData the campaign's data: a JSON object with the campaign ID as "cid" and, optionally, the
         * campaign user ID as "cuid"
         */
        public fun recordDirectAttribution(campaignType: String?, campaignData: String?) {
            synchronized(_cly.lock) {
                L.i("[Attribution] calling 'recordCampaign'")
                if (!isLiveHandle("[Attribution] recordDirectAttribution")) {
                    return
                }

                recordDirectAttributionInternal(campaignType, campaignData)
            }
        }

        /**
         * Report indirect user attribution
         *
         * @param attributionValues the user's IDs by their type, such as [AttributionIndirectKey.AdvertisingID]
         */
        public fun recordIndirectAttribution(attributionValues: Map<String, String?>?) {
            synchronized(_cly.lock) {
                L.i("[Attribution] calling 'recordIndirectAttribution'")
                if (!isLiveHandle("[Attribution] recordIndirectAttribution")) {
                    return
                }

                recordIndirectAttributionInternal(attributionValues)
            }
        }
    }
}
