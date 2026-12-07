// A stand-in for the instance ID class of Huawei's push kit in the host tests, with the two methods the SDK calls by
// name to ask for a push token. It gives its token for the stand-in configuration's app ID and counts how often it
// was asked.
package com.huawei.hms.aaid

import android.content.Context
import com.huawei.agconnect.config.AGConnectServicesConfig
import java.util.concurrent.atomic.AtomicInteger

class HmsInstanceId private constructor() {
    fun getToken(appId: String, scope: String): String {
        tokenRequests.incrementAndGet()
        return if (appId == AGConnectServicesConfig.APP_ID && scope == "HCM") token else ""
    }

    companion object {
        const val TOKEN = "hms-token"

        /** The token the push kit gives; a test can take it away. */
        @Volatile
        var token: String = TOKEN

        /** How often a token was asked for. */
        val tokenRequests = AtomicInteger()

        @JvmStatic
        fun getInstance(context: Context): HmsInstanceId = HmsInstanceId()
    }
}
