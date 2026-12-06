// Tests for the lifecycle dispatcher with a screen count that is not exact, as on Android when the app keeps the SDK's
// init provider out, where an instance that joins starts its count from what the platform reports of the app instead
// of from the dispatcher's. They run on the JVM, where the dispatcher's count is not exact and a test can stand in for
// the platform's report.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class LifecycleDispatcherInexactCountJvmTest {
    private val main = AppScreen("com.example.MainActivity", "MainActivity")

    /**
     * A stop under way while its instance is stopped and initialised again reaches the new run: its count started from
     * the app being in the foreground, not from the dispatcher's count, so only the stop the report carries takes the
     * stopped screen out of it.
     */
    @Test
    fun aStopUnderWayAcrossStopAndInit_reachesTheNewRun() = runCountlyTest {
        val target = Countly()
        val targetConfig = TestUtils.createBaseConfig(testScheduler)
        val first = Countly()
        val firstConfig = TestUtils.createBaseConfig(testScheduler)
        firstConfig.testModuleListener = RestartOnStop(first, firstConfig, target, targetConfig)
        first.init(firstConfig)
        CountlyLifecycleDispatcher.register(first)
        target.init(targetConfig)
        CountlyLifecycleDispatcher.register(target)

        CountlyLifecycleDispatcher.screenStarted(main)
        CountlyLifecycleDispatcher.screenStopped(main)
        val countAfterStop = target.getActivityCount()
        first.halt()
        target.halt()

        assertEquals(0, countAfterStop)
    }

    /**
     * A module that, on the first screen stop it hears, stops [target] and initialises it again with [targetConfig]
     * while the platform still reports the app in the foreground, as Android does for a moment after the last stop.
     */
    private class RestartOnStop(
        cly: Countly,
        config: CountlyConfig,
        private val target: Countly,
        private val targetConfig: CountlyConfig,
    ) : ModuleBase(cly, config) {
        private var restarted = false

        override fun onActivityStopped(updatedActivityCount: Int) {
            if (!restarted) {
                restarted = true
                target.stop()
                target.init(targetConfig)
                CountlyLifecycleDispatcher.register(target)
                //the count init starts from where the platform reports the app in the foreground
                target.seedActivityCount(1)
            }
        }
    }
}
