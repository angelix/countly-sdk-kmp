// The sample's Android application: it owns the SDK controller and the saved setup for the process's
// life, so an activity recreated on rotation finds the same controller and log.
package ly.count.kmp.sample.android

import android.app.Application
import com.russhwolf.settings.SharedPreferencesSettings
import kotlinx.coroutines.MainScope
import ly.count.kmp.sample.SampleController
import ly.count.kmp.sample.SettingsStore
import ly.count.kmp.sdk.setApplication

class SampleApplication : Application() {
    lateinit var controller: SampleController
        private set
    lateinit var store: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        controller = SampleController(MainScope()) { config -> config.setApplication(this) }
        store = SettingsStore(SharedPreferencesSettings(getSharedPreferences("sample", MODE_PRIVATE)))
    }
}
