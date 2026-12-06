// Tests for the lifecycle dispatcher with an exact screen count, as Android and iOS keep it, where an instance that
// joins starts from the dispatcher's count. They run on the JVM, where no platform makes the count exact, so a test
// can make it exact and set it back.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LifecycleDispatcherExactCountJvmTest {
    private val main = AppScreen("com.example.MainActivity", "MainActivity")

    @BeforeTest
    fun makeTheCountExact() {
        CountlyLifecycleDispatcher.restartCount(exact = true)
    }

    @AfterTest
    fun setTheCountBack() {
        CountlyLifecycleDispatcher.restartCount(exact = false)
    }

    /**
     * A start under way while its instance is stopped and initialised again is counted once: the new run's count
     * starts from the dispatcher's, which holds the start, so the start the report still carries is not added to it.
     */
    @Test
    fun aStartUnderWayAcrossStopAndInit_isCountedOnce() = runCountlyTest {
        val target = Countly()
        val targetConfig = TestUtils.createBaseConfig(testScheduler)
        val first = Countly()
        val firstConfig = TestUtils.createBaseConfig(testScheduler)
        firstConfig.testModuleListener = RestartOnStart(first, firstConfig, target, targetConfig)
        first.init(firstConfig)
        CountlyLifecycleDispatcher.register(first)
        target.init(targetConfig)
        CountlyLifecycleDispatcher.register(target)

        CountlyLifecycleDispatcher.screenStarted(main)
        val countWhileStarted = target.getActivityCount()
        CountlyLifecycleDispatcher.screenStopped(main)
        val countAfterStop = target.getActivityCount()
        first.halt()
        target.halt()

        assertEquals(1, countWhileStarted)
        assertEquals(0, countAfterStop)
    }

    /** A module that, on the first screen start it hears, stops [target] and initialises it again with [targetConfig]. */
    private class RestartOnStart(
        cly: Countly,
        config: CountlyConfig,
        private val target: Countly,
        private val targetConfig: CountlyConfig,
    ) : ModuleBase(cly, config) {
        private var restarted = false

        override fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) {
            if (!restarted) {
                restarted = true
                target.stop()
                target.init(targetConfig)
                //where the platform reports the lifecycle by itself, init joined the instance already
                CountlyLifecycleDispatcher.register(target)
            }
        }
    }
}
