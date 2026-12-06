// The sample's setup form values: the server and app to report to and how to start the SDK, kept
// between launches in a key-value store and checked before the SDK starts.
package ly.count.kmp.sample

import com.russhwolf.settings.Settings

/** The server URL each platform's sample suggests on its first launch. */
expect val defaultServerUrl: String

/** What the setup form holds. A blank [deviceId] lets the SDK generate one. */
data class SampleSettings(
    val serverUrl: String,
    val appKey: String,
    val deviceId: String,
    val requireConsent: Boolean,
    val loggingEnabled: Boolean,
)

/** Keeps the setup form's values in [settings] between launches. */
class SettingsStore(private val settings: Settings) {
    /** The saved values, or the first launch's defaults when nothing was saved. */
    fun load(): SampleSettings = SampleSettings(
        serverUrl = settings.getString(SERVER_URL, defaultServerUrl),
        appKey = settings.getString(APP_KEY, ""),
        deviceId = settings.getString(DEVICE_ID, ""),
        requireConsent = settings.getBoolean(REQUIRE_CONSENT, false),
        loggingEnabled = settings.getBoolean(LOGGING_ENABLED, true),
    )

    /** Saves [value] for the next launch. */
    fun save(value: SampleSettings) {
        settings.putString(SERVER_URL, value.serverUrl)
        settings.putString(APP_KEY, value.appKey)
        settings.putString(DEVICE_ID, value.deviceId)
        settings.putBoolean(REQUIRE_CONSENT, value.requireConsent)
        settings.putBoolean(LOGGING_ENABLED, value.loggingEnabled)
    }

    private companion object {
        const val SERVER_URL = "serverUrl"
        const val APP_KEY = "appKey"
        const val DEVICE_ID = "deviceId"
        const val REQUIRE_CONSENT = "requireConsent"
        const val LOGGING_ENABLED = "loggingEnabled"
    }
}

/** The problems that keep [value] from starting the SDK, one sentence each; empty when it can start. */
fun validate(value: SampleSettings): List<String> = buildList {
    val url = value.serverUrl.trim()
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
        add("The server URL must start with http:// or https://.")
    }
    if (value.appKey.isBlank()) {
        add("The app key is empty.")
    }
}
