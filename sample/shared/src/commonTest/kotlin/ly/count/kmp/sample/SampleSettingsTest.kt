// Tests for the sample's setup form values: what a first launch shows, that a saved setup comes back
// on the next launch, and which typed values the form refuses before starting the SDK.
package ly.count.kmp.sample

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class SampleSettingsTest {
    private val usable = SampleSettings(
        serverUrl = "http://localhost:8080",
        appKey = "abc123",
        deviceId = "",
        requireConsent = false,
        loggingEnabled = true,
        proxy = "",
    )

    @Test
    fun load_beforeSave_givesTheDefaults() {
        val loaded = SettingsStore(MapSettings()).load()

        assertEquals(SampleSettings(defaultServerUrl, "", "", requireConsent = false, loggingEnabled = true, proxy = ""), loaded)
    }

    @Test
    fun saveThenLoad_roundTrips() {
        val settings = MapSettings()
        val saved = SampleSettings(
            "https://countly.example.com",
            "key-1",
            "device-7",
            requireConsent = true,
            loggingEnabled = false,
            proxy = "socks5://127.0.0.1:9050",
        )

        SettingsStore(settings).save(saved)

        assertEquals(saved, SettingsStore(settings).load())
    }

    @Test
    fun validate_acceptsHttpAndHttps() {
        assertEquals(emptyList(), validate(usable))
        assertEquals(emptyList(), validate(usable.copy(serverUrl = "https://countly.example.com")))
    }

    @Test
    fun validate_acceptsTrailingSlash() {
        assertEquals(emptyList(), validate(usable.copy(serverUrl = "http://localhost:8080/")))
    }

    @Test
    fun validate_rejectsMissingScheme() {
        assertEquals(1, validate(usable.copy(serverUrl = "localhost:8080")).size)
    }

    @Test
    fun validate_rejectsEmptyAppKey() {
        assertEquals(1, validate(usable.copy(appKey = " ")).size)
    }

    @Test
    fun validate_reportsBoth() {
        assertEquals(2, validate(usable.copy(serverUrl = "localhost:8080", appKey = "")).size)
    }
}
