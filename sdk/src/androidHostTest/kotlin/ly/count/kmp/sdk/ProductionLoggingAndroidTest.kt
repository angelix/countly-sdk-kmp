// Tests for keeping the SDK's console logging off in an app's production build when the config asks for it with
// disableSDKLoggingInProduction: a build is a production build when the app is not debuggable.
package ly.count.kmp.sdk

import android.app.Application
import android.content.pm.ApplicationInfo
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductionLoggingAndroidTest {
    /** The app, built as a production build: not debuggable. */
    private fun productionApp(): Application = RuntimeEnvironment.getApplication().also {
        it.applicationInfo.flags = it.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE.inv()
    }

    /** Console logging the app turned on before init goes off at an init that disables it in production. */
    @Test
    fun loggingTurnedOnBeforeInit_goesOffInAProductionBuild() = runCountlyTest {
        val app = productionApp()
        val countly = Countly()
        countly.setLoggingEnabled(true)

        countly.init(TestUtils.createBaseConfig(testScheduler).setContext(app).setApplication(app).disableSDKLoggingInProduction())

        assertFalse(countly.isLoggingEnabled())
        countly.halt()
    }
}
