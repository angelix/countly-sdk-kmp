// A stand-in for the app configuration of Huawei's services in the host tests, with the two methods the SDK calls by
// name to read the app ID it asks a push token for.
package com.huawei.agconnect.config

import android.content.Context

class AGConnectServicesConfig private constructor() {
    fun getString(path: String): String = if (path == "client/app_id") appId else ""

    companion object {
        const val APP_ID = "app-id"

        /** The app ID the configuration holds; a test can take it away. */
        @Volatile
        var appId: String = APP_ID

        @JvmStatic
        fun fromContext(context: Context): AGConnectServicesConfig = AGConnectServicesConfig()
    }
}
