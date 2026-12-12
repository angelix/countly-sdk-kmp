// Checks that the JVM, which has no push, has no push storage, and that the default instance runs without one.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushStorageJvmTest {
    private val pushConsent = arrayOf(Countly.CountlyFeatureNames.push)

    @AfterTest
    fun tearDown() {
        Countly.pushConsentListener = null
    }

    @Test
    fun storage_isAbsent() {
        assertNull(createPushStorage(testPlatformContext()))
    }

    @Test
    fun defaultInstance_withoutPushStorage_stillTellsItsPushConsent() = runCountlyTest {
        val heard = mutableListOf<Boolean>()
        Countly.pushConsentListener = { heard += it }
        val config = TestUtils.createBaseConfig(testScheduler).setRequiresConsent(true)
        config.pushStorageOverride = null

        val countly = Countly().init(config)
        countly.consent().giveConsent(pushConsent)
        countly.halt()

        assertEquals(listOf(false, true), heard)
    }
}
