// Tests for consent: the known feature names, consent required or not at init, giving and removing consent,
// feature groups, the consent and location requests sent at init and the consent request on each change, and the
// hooks modules hear. Ported from
// the Countly Android SDK's ModuleConsentTests, reading the queued requests where upstream used a mock queue.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ModuleConsentTests {
    private val usedFeatureNames = arrayOf(
        Countly.CountlyFeatureNames.sessions,
        Countly.CountlyFeatureNames.events,
        Countly.CountlyFeatureNames.views,
        Countly.CountlyFeatureNames.location,
        Countly.CountlyFeatureNames.crashes,
        Countly.CountlyFeatureNames.attribution,
        Countly.CountlyFeatureNames.users,
        Countly.CountlyFeatureNames.push,
        Countly.CountlyFeatureNames.starRating,
        Countly.CountlyFeatureNames.remoteConfig,
        Countly.CountlyFeatureNames.apm,
        Countly.CountlyFeatureNames.feedback,
        Countly.CountlyFeatureNames.clicks,
        Countly.CountlyFeatureNames.scrolls,
        Countly.CountlyFeatureNames.content,
        Countly.CountlyFeatureNames.metrics,
    )

    private fun TestScope.consentConfig(requiresConsent: Boolean, givenConsent: Array<String>?): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler).setRequiresConsent(requiresConsent).setConsentEnabled(givenConsent)

    private fun TestScope.initWithConsent(requiresConsent: Boolean, givenConsent: Array<String>?): Countly =
        Countly().init(consentConfig(requiresConsent, givenConsent))

    /** The consent requests queued so far, as feature name to consent. */
    private fun consentRequests(countly: Countly): List<Map<String, Boolean>> =
        TestUtils.getCurrentRQ(countly, "consent=").map { TestUtils.consentOf(it) }

    /** The location parameters of every request queued so far that carries any. */
    private fun locationRequests(countly: Countly): List<Map<String, String>> =
        TestUtils.getCurrentRQ(countly).map { request -> request.filterKeys { it in setOf("country_code", "city", "location", "ip") } }.filter { it.isNotEmpty() }

    /** Make sure that all used feature names are valid */
    @Test
    fun usingValidFeatureList() {
        assertEquals(usedFeatureNames.toList(), ModuleConsent.validFeatureNames.toList())
    }

    /** Consent required and none given at init: every feature is without consent. */
    @Test
    fun enableConsentWithoutConsentGiven() = runCountlyTest {
        val countly = initWithConsent(true, null)
        for (feature in usedFeatureNames) {
            assertFalse(countly.consent().getConsent(feature))
        }
        countly.halt()
    }

    /** Consent required and given for every feature at init: every feature has consent. */
    @Test
    fun enableConsentGiveAll() = runCountlyTest {
        val countly = initWithConsent(true, usedFeatureNames)
        for (feature in usedFeatureNames) {
            assertTrue(countly.consent().getConsent(feature))
        }
        countly.halt()
    }

    /** giveAllConsents at init gives consent for every feature. */
    @Test
    fun enableConsentGiveAllThroughTheConfig() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setRequiresConsent(true).giveAllConsents())
        assertTrue(usedFeatureNames.all { countly.consent().getConsent(it) })
        countly.halt()
    }

    /** Removing all consent and giving it all again toggles every feature. */
    @Test
    fun enableConsentRemoveAfter() = runCountlyTest {
        val countly = initWithConsent(true, usedFeatureNames)

        countly.consent().removeConsentAll()
        assertTrue(usedFeatureNames.none { countly.consent().getConsent(it) })

        countly.consent().giveConsentAll()
        assertTrue(usedFeatureNames.all { countly.consent().getConsent(it) })
        countly.halt()
    }

    /** Every module, the queue and the config hold the consent module's provider as their consent provider. */
    @Test
    fun checkIfConsentProviderSet() = runCountlyTest {
        val countly = initWithConsent(true, null)
        for (module in countly.modules) {
            assertSame(countly.moduleConsent!!.consentProvider, module.consentProvider)
        }
        assertSame(countly.moduleConsent!!.consentProvider, countly.connectionQueue!!.consentProvider)
        assertSame(countly.moduleConsent!!.consentProvider, countly.config!!.consentProvider)
        countly.halt()
    }

    /** Giving consent one feature at a time: each given feature has consent, the rest do not. */
    @Test
    fun checkSettingConsentAfterInit() = runCountlyTest {
        val countly = initWithConsent(true, null)
        assertFalse(countly.moduleConsent!!.anyConsentGiven())

        for (a in usedFeatureNames.indices) {
            countly.consent().giveConsent(arrayOf(usedFeatureNames[a]))
            for (b in usedFeatureNames.indices) {
                assertEquals(b <= a, countly.consent().getConsent(usedFeatureNames[b]))
            }
        }

        assertTrue(countly.moduleConsent!!.anyConsentGiven())
        countly.halt()
    }

    /**
     * Without required consent nothing is sent for consent and every feature has consent, whatever the consent calls
     * say; they are recorded for when consent is required.
     */
    @Test
    fun initTimeNoConsentRequiredRQ() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(consentConfig(false, null).setLogListener(log))

        countly.consent().removeConsentAll()

        assertTrue(consentRequests(countly).isEmpty())
        assertTrue(usedFeatureNames.all { countly.consent().getConsent(it) })
        assertTrue(log.has(ModuleLog.LogLevel.Info, "[ModuleConsent] setConsentInternal, Consent is not required, recording the values for when it is"))
        countly.halt()
    }

    /** Consent required and none given: init sends a consent request with every feature false, and erases the location. */
    @Test
    fun initTimeNoConsentGivenRQ() = runCountlyTest {
        val countly = initWithConsent(true, null)

        assertEquals(listOf(usedFeatureNames.associateWith { false }), consentRequests(countly))
        assertEquals(listOf(mapOf("location" to "")), locationRequests(countly))
        countly.halt()
    }

    /**
     * Consent required and some given, the location's not among them: init sends a consent request with exactly those
     * features true, and erases the location.
     */
    @Test
    fun initTimeSetConsentRQ_2() = runCountlyTest {
        val initialConsent = arrayOf(Countly.CountlyFeatureNames.clicks, Countly.CountlyFeatureNames.push, Countly.CountlyFeatureNames.users, Countly.CountlyFeatureNames.feedback)
        val countly = initWithConsent(true, initialConsent)

        assertEquals(listOf(usedFeatureNames.associateWith { it in initialConsent }), consentRequests(countly))
        TestUtils.validateRequiredParams(TestUtils.getCurrentRQ(countly, "consent=").single())
        assertEquals(listOf(mapOf("location" to "")), locationRequests(countly))
        countly.halt()
    }

    /**
     * Consent required and given for the location among others, without a location set: init sends the consent
     * request and no location request.
     */
    @Test
    fun initTimeSetConsentRQ_3() = runCountlyTest {
        val initialConsent = arrayOf(
            Countly.CountlyFeatureNames.clicks,
            Countly.CountlyFeatureNames.push,
            Countly.CountlyFeatureNames.users,
            Countly.CountlyFeatureNames.feedback,
            Countly.CountlyFeatureNames.location,
        )
        val countly = initWithConsent(true, initialConsent)

        assertEquals(listOf(usedFeatureNames.associateWith { it in initialConsent }), consentRequests(countly))
        assertTrue(locationRequests(countly).isEmpty())
        countly.halt()
    }

    /**
     * Consent required and given for the location among others, with a location set: init sends the consent request
     * and a request with that location, as the sessions consent is not given.
     */
    @Test
    fun initTimeSetConsentRQ_4() = runCountlyTest {
        val initialConsent = arrayOf(
            Countly.CountlyFeatureNames.attribution,
            Countly.CountlyFeatureNames.starRating,
            Countly.CountlyFeatureNames.users,
            Countly.CountlyFeatureNames.feedback,
            Countly.CountlyFeatureNames.location,
        )
        val countly = Countly().init(consentConfig(true, initialConsent).setLocation("qw", "Böston 墨尔本", "123.9009", "qwe890"))

        assertEquals(listOf(usedFeatureNames.associateWith { it in initialConsent }), consentRequests(countly))
        assertEquals(listOf(mapOf("country_code" to "qw", "city" to "Böston 墨尔本", "location" to "123.9009", "ip" to "qwe890")), locationRequests(countly))
        countly.halt()
    }

    /** A change sends the whole consent state; a call that changes nothing sends it too, as upstream does. */
    @Test
    fun consentChangesAreSent() = runCountlyTest {
        val countly = initWithConsent(true, null)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events))
        countly.consent().setConsent(arrayOf(Countly.CountlyFeatureNames.events), false)
        countly.consent().setConsent(arrayOf(Countly.CountlyFeatureNames.events), false)

        val requests = consentRequests(countly)
        assertEquals(4, requests.size)
        assertEquals(true, requests[1]["events"])
        assertEquals(false, requests[2]["events"])
        assertEquals(requests[2], requests[3])
        assertEquals(usedFeatureNames.toSet(), requests[2].keys)
        countly.halt()
    }

    /** Null and unknown feature names are ignored with a warning and a w402 each. */
    @Test
    fun invalidFeatureNamesAreIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(consentConfig(true, null).setLogListener(log))

        countly.consent().giveConsent(null)
        countly.consent().giveConsent(arrayOf("not_a_feature", Countly.CountlyFeatureNames.views))

        assertTrue(countly.consent().getConsent(Countly.CountlyFeatureNames.views))
        assertFalse(countly.consent().getConsent("not_a_feature"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConsent] setConsentInternal, Calling setConsent with null featureNames!"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConsent] setConsentInternal, Given feature: [not_a_feature] is not a valid name, ignoring it"))
        assertEquals(2, TestUtils.logCode(countly, "w402"))
        countly.halt()
    }

    /** A feature group sets consent for all of its features; an unknown group does nothing. */
    @Test
    fun featureGroups() = runCountlyTest {
        val countly = initWithConsent(true, null)
        countly.consent().createFeatureGroup("group", arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.crashes))

        countly.consent().setConsentFeatureGroup("group", true)
        countly.consent().setConsentFeatureGroup("unknown", true)

        assertEquals(setOf("events", "crashes"), usedFeatureNames.filter { countly.consent().getConsent(it) }.toSet())
        countly.halt()
    }

    /** Modules hear which consent will change and then that it changed, with the change's source. */
    @Test
    fun modulesHearConsentChanges() = runCountlyTest {
        val countly = Countly()
        val config = consentConfig(true, arrayOf(Countly.CountlyFeatureNames.events))
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.views))

        assertEquals(
            listOf("initFinished", "consentWillChange [views] true", "onConsentChanged [views] true ChangeConsentCall"),
            recording.calls,
        )
        countly.halt()
    }

    /** A device ID change without merge removes all consent, and sends no consent request for that removal. */
    @Test
    fun deviceIdChangeWithoutMergeRemovesConsentQuietly() = runCountlyTest {
        val countly = initWithConsent(true, usedFeatureNames)

        countly.deviceId().changeWithoutMerge("other")

        assertTrue(usedFeatureNames.none { countly.consent().getConsent(it) })
        assertEquals(1, consentRequests(countly).size)
        countly.halt()
    }
}
