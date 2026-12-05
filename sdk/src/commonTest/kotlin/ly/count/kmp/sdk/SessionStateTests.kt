// Tests for the observable session state the SDK offers on top of upstream's API: whether a session is running,
// following the app's own calls with manual session control, the app's foreground with automatic session tracking,
// and the instance's teardown.
//
// The dispatcher's screen count is process-wide: each test stops every screen it starts before it asserts.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionStateTests {
    /** An instance from the base config, changed by [configure], joined to the lifecycle dispatcher. */
    private fun TestScope.joinedInstance(configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.configure()
        val countly = Countly().init(config)
        //where the platform reports the lifecycle by itself, init joined the instance already; joining again changes nothing
        CountlyLifecycleDispatcher.register(countly)
        return countly
    }

    @Test
    fun isRunningFollowsBeginAndEnd() = runCountlyTest {
        val countly = joinedInstance { enableManualSessionControl() }
        val sessions = countly.sessions()
        assertFalse(sessions.isRunning.value)

        sessions.beginSession()
        assertTrue(sessions.isRunning.value)

        sessions.endSession()
        assertFalse(sessions.isRunning.value)
        countly.halt()
    }

    /** With automatic session tracking a session runs while a screen of the app is started. */
    @Test
    fun isRunningFollowsForegroundInAutomaticMode() = runCountlyTest {
        val countly = joinedInstance()
        val sessions = countly.sessions()
        val runningBeforeStart = sessions.isRunning.value

        CountlyLifecycleDispatcher.screenStarted(null)
        val runningInForeground = sessions.isRunning.value
        CountlyLifecycleDispatcher.screenStopped(null)

        assertFalse(runningBeforeStart)
        assertTrue(runningInForeground)
        assertFalse(sessions.isRunning.value)
        countly.halt()
    }

    /** Halting the instance leaves no session running for whoever still holds the sessions. */
    @Test
    fun isRunningIsFalseAfterHalt() = runCountlyTest {
        val countly = joinedInstance { enableManualSessionControl() }
        val sessions = countly.sessions()
        sessions.beginSession()

        countly.halt()

        assertFalse(sessions.isRunning.value)
    }
}
