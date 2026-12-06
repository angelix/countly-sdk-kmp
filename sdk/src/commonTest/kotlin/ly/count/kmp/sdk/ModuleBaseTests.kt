// Tests for the modules an instance runs: which modules init adds, in which order, and that each hook the
// SDK calls reaches every module. Ported from the Countly Android SDK's ModuleBaseTests; the lifecycle hooks
// are covered where the platform lifecycle is.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ModuleBaseTests {
    /**
     * Init adds the configuration, request queue, consent, device ID, crash, events, user profile, views, ratings,
     * sessions, remote config, APM, location, feedback, attribution, connection test and health check modules, in that
     * order.
     */
    @Test
    fun checkup() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertEquals(
            listOf(
                countly.moduleConfiguration,
                countly.moduleRequestQueue,
                countly.moduleConsent,
                countly.moduleDeviceId,
                countly.moduleCrash,
                countly.moduleEvents,
                countly.moduleUserProfile,
                countly.moduleViews,
                countly.moduleRatings,
                countly.moduleSessions,
                countly.moduleRemoteConfig,
                countly.moduleAPM,
                countly.moduleLocation,
                countly.moduleFeedback,
                countly.moduleAttribution,
                countly.moduleConnectionTest,
                countly.moduleHealthCheck,
            ),
            countly.modules,
        )
        countly.halt()
    }

    /** A test module joins last, hears initFinished at the end of init, and halt when the instance halts. */
    @Test
    fun testModuleListener_joinsLastAndHearsInitAndHalt() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording

        countly.init(config)
        assertSame(recording, countly.modules.last())
        assertSame<ModuleBase?>(countly.moduleHealthCheck, countly.modules[countly.modules.size - 2])
        assertEquals(18, countly.modules.size)
        assertEquals(listOf("initFinished"), recording.calls)

        countly.halt()
        assertEquals(listOf("initFinished", "halt"), recording.calls)
    }

    /** Each module copies the instance's providers when it is built, and init hands the later ones over. */
    @Test
    fun modulesShareTheInstanceProviders() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        for (module in countly.modules) {
            assertSame(countly.L, module.L)
            assertSame(countly.moduleConsent!!.consentProvider, module.consentProvider)
            assertSame(countly.moduleDeviceId!!.deviceIdProvider, module.deviceIdProvider)
            assertSame<StorageProvider?>(countly.countlyStore, module.storageProvider)
        }
        assertSame(countly.moduleConsent!!.consentProvider, countly.connectionQueue!!.consentProvider)
        assertSame(countly.moduleConsent!!.consentProvider, countly.config!!.consentProvider)
        assertTrue(countly.moduleRequestQueue!!.requestQueueProvider === countly.connectionQueue)
        countly.halt()
    }

    /** Each module the SDK makes releases what it holds on a halt or stop without an error. */
    @Test
    fun sdkModulesHalt_withoutAnError() = runCountlyTest {
        val countly = Countly()
        val log = LogRecorder()
        countly.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))
        countly.stop()
        countly.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        countly.halt()

        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Error).filter { it.startsWith("[Countly] tearDown, halting [") })
    }

    /** A module whose halt throws is logged, and the other modules still halt. */
    @Test
    fun failingModuleHalt_doesNotStopTheTeardown() = runCountlyTest {
        val countly = Countly()
        val log = LogRecorder()
        val config = TestUtils.createBaseConfig(testScheduler).setLogListener(log)
        config.testModuleListener = object : ModuleBase(countly, config) {
            override fun halt() = throw IllegalStateException("halt failure")
        }
        countly.init(config)

        countly.halt()

        assertTrue(countly.modules.isEmpty())
        assertTrue(log.messages(ModuleLog.LogLevel.Error).any { it.startsWith("[Countly] tearDown, halting [") && it.contains("halt failure") })
    }
}
