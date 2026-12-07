// Tests for what an SDK instance does for the platform's push code: the default instance keeps its push consent in the
// push storage and tells the push code of it at init and at each change, records the action of a notification tapped
// before the SDK was initialized, and records a push action it is handed. A named instance has no push. Ported from
// the Countly Android SDK's MultiInstanceTests where they have a counterpart there.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PushConsentTests {
    private val pushConsent = arrayOf(Countly.CountlyFeatureNames.push)

    /** What the platform's push code was told, in order. */
    private val heard = mutableListOf<Boolean>()

    @AfterTest
    fun tearDown() {
        Countly.pushConsentListener = null
        Countly.haltAllInstances()
        Countly.listInstances().filter { it != Countly.DEFAULT_NAME }.forEach { Countly.removeInstance(it) }
    }

    private fun listen() {
        Countly.pushConsentListener = { heard += it }
    }

    /** A config whose instance keeps its push values in [push]. */
    private fun TestScope.config(push: KeyValueStorage = InMemoryKeyValueStorage()): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler).also { it.pushStorageOverride = push }

    private fun storedConsent(push: KeyValueStorage): String? = push.getString(STORED_CONSENT_KEY)

    /** The push action events in the requests [countly] has queued. */
    private fun pushActions(countly: Countly): List<JSONObject> =
        ModuleEventsTests.eventsInRQ(countly).filter { it.getString("key") == InternalEvents.pushActionEventKey }

    /** A store over [push] as the default instance has it. */
    private fun storeOver(push: KeyValueStorage): CountlyStore = CountlyStore(InMemoryKeyValueStorage(), ModuleLog(), pushStorage = push)

    /** Without required consent the push code finds the consent given, also before the next init. */
    @Test
    fun initWithoutRequiredConsent_storesPushConsentTrue() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        listen()

        val countly = Countly().init(config(push))

        assertTrue(CountlyStore.getConsentPushNoInit(push))
        assertEquals(listOf(true), heard)
        countly.halt()
    }

    @Test
    fun disableStoringDefaultPushConsent_storesNothingAtInit_butTellsTheListener() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        listen()

        val countly = Countly().init(config(push).disableStoringDefaultPushConsent())

        assertEquals(null, storedConsent(push))
        assertEquals(listOf(true), heard)
        countly.halt()
    }

    /** With required consent the stored value follows the user's: an init without push consent takes it back. */
    @Test
    fun initWithRequiredConsent_storesThePushConsentItHas() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        val countly = Countly().init(config(push))
        assertTrue(CountlyStore.getConsentPushNoInit(push))
        countly.stop()

        countly.init(config(push).setRequiresConsent(true))
        assertEquals("false", storedConsent(push))
        countly.stop()

        countly.init(config(push).setRequiresConsent(true).setConsentEnabled(pushConsent))
        assertTrue(CountlyStore.getConsentPushNoInit(push))
        countly.halt()
    }

    @Test
    fun pushConsentChange_isStoredAndToldToTheListener() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        listen()
        val countly = Countly().init(config(push).setRequiresConsent(true).setConsentEnabled(pushConsent))
        assertEquals(listOf(true), heard)

        countly.consent().removeConsent(pushConsent)
        assertFalse(CountlyStore.getConsentPushNoInit(push))
        assertEquals(listOf(true, false), heard)

        countly.consent().giveConsent(pushConsent)
        assertTrue(CountlyStore.getConsentPushNoInit(push))
        assertEquals(listOf(true, false, true), heard)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events))
        assertEquals(listOf(true, false, true), heard, "another feature's consent is not the push code's")
        countly.halt()
    }

    /**
     * Push belongs to the default instance. A named instance stores no push consent, so that its init does not give
     * back the consent the default instance's user took away, and tells the push code nothing.
     */
    @Test
    fun namedInstance_neitherStoresNorTellsItsPushConsent() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        storeOver(push).setConsentPush(false)
        listen()

        Countly.instance("instB").init(config(push))
        assertEquals("false", storedConsent(push), "initialising a named instance must not give the push consent back")

        val requiring = Countly.instance("instC").init(config(push).setRequiresConsent(true))
        requiring.consent().giveConsent(pushConsent)
        assertEquals("false", storedConsent(push))
        assertEquals(emptyList(), heard)
    }

    @Test
    fun halt_clearsTheStoredPushConsent_aNamedInstancesHaltDoesNot() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        val countly = Countly().init(config(push))
        val named = Countly.instance("instB").init(config(push))

        named.halt()
        assertEquals("true", storedConsent(push))

        countly.halt()
        assertEquals(null, storedConsent(push))
    }

    /** The action of a notification that was tapped while the SDK was not initialized is recorded at the next init. */
    @Test
    fun cachedPushAction_isRecordedAtInitAndCleared() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.cachePushData("msgIdA", "0", push)

        val countly = Countly().init(config(push))

        val event = pushActions(countly).single()
        assertEquals(1, event.getInt("count"))
        val segmentation = event.getJSONObject("segmentation")
        assertEquals("a", segmentation.getString("p"))
        assertEquals("msgIdA", segmentation.getString("i"))
        assertEquals("0", segmentation.get("b"))
        assertContentEquals(arrayOf<String?>(null, null), storeOver(push).getCachedPushData())
        countly.halt()
    }

    /** A named instance that is initialized first neither records nor clears the default instance's push action. */
    @Test
    fun cachedPushAction_isLeftToTheDefaultInstance() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.cachePushData("msgIdA", "0", push)

        val named = Countly.instance("instB").init(config(push))
        assertEquals(emptyList(), pushActions(named))
        assertContentEquals(arrayOf<String?>("msgIdA", "0"), storeOver(push).getCachedPushData())

        val countly = Countly().init(config(push))
        assertEquals(1, pushActions(countly).size)
        assertContentEquals(arrayOf<String?>(null, null), storeOver(push).getCachedPushData())
        countly.halt()
    }

    @Test
    fun cachedPushAction_withHalfItsValues_isClearedNotRecorded() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.cachePushData("msgIdA", null, push)

        val countly = Countly().init(config(push))

        assertEquals(emptyList(), pushActions(countly))
        assertContentEquals(arrayOf<String?>(null, null), storeOver(push).getCachedPushData())
        countly.halt()
    }

    /** With consent required, the action is recorded when the config gives the push consent, which init then has. */
    @Test
    fun cachedPushAction_withRequiredConsentGivenInTheConfig_isRecorded() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.cachePushData("msgIdA", "2", push)

        val countly = Countly().init(config(push).setRequiresConsent(true).setConsentEnabled(pushConsent))

        assertEquals("2", pushActions(countly).single().getJSONObject("segmentation").get("b"))
        assertContentEquals(arrayOf<String?>(null, null), storeOver(push).getCachedPushData())
        countly.halt()
    }

    /** With consent required and not given in the config, the action is dropped: a consent given after init is too late. */
    @Test
    fun cachedPushAction_withRequiredConsentNotGivenAtInit_isDroppedAndCleared() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.cachePushData("msgIdA", "0", push)

        val countly = Countly().init(config(push).setRequiresConsent(true))
        countly.consent().giveConsent(pushConsent)

        assertEquals(emptyList(), pushActions(countly))
        assertContentEquals(arrayOf<String?>(null, null), storeOver(push).getCachedPushData())
        countly.halt()
    }

    /**
     * The push code stores its provider, and a tapped notification its action, before the app's first init. That is no
     * sign of an earlier run: the instance starts as on a new install, under the device ID the app gives.
     */
    @Test
    fun defaultInstance_keepsSuppliedDeviceId_whenPushDataWasStoredBeforeTheFirstInit() = runCountlyTest {
        val push = InMemoryKeyValueStorage()
        CountlyStore.storeMessagingProvider(1, push)
        CountlyStore.cachePushData("msgIdA", "0", push)

        val countly = Countly().init(config(push))

        assertEquals(TestUtils.commonDeviceId, countly.deviceId().getID())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, countly.deviceId().getType())
        assertEquals(DATA_SCHEMA_VERSIONS, countly.countlyStore!!.getDataSchemaVersion())
        val requests = TestUtils.getCurrentRQ(countly)
        assertTrue(requests.isNotEmpty())
        assertTrue(requests.all { it["device_id"] == TestUtils.commonDeviceId })
        countly.halt()
    }

    @Test
    fun recordPushAction_recordsTheEventWithItsPlatform() = runCountlyTest {
        val countly = Countly().init(config())

        assertTrue(countly.recordPushAction("msgIdB", 2, InternalEvents.pushActionPlatformIos))
        assertTrue(countly.recordPushAction("msgIdC", "1", InternalEvents.pushActionPlatformAndroid))

        val (onIos, onAndroid) = pushActions(countly).map { it.getJSONObject("segmentation") }
        assertEquals("i", onIos.getString("p"))
        assertEquals("msgIdB", onIos.getString("i"))
        assertIs<Number>(onIos.get("b"))
        assertEquals(2, onIos.getInt("b"))
        assertEquals("a", onAndroid.getString("p"))
        assertEquals("msgIdC", onAndroid.getString("i"))
        assertEquals("1", onAndroid.get("b"))
        countly.halt()
    }

    @Test
    fun recordPushAction_withoutPushConsent_recordsNothing() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true))

        assertTrue(countly.recordPushAction("msgIdB", 2, InternalEvents.pushActionPlatformIos), "the instance took the action, so it is not kept for later")

        assertEquals(emptyList(), pushActions(countly))
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        countly.halt()
    }

    @Test
    fun recordPushAction_beforeInit_returnsFalse() = runCountlyTest {
        val countly = Countly()
        assertFalse(countly.recordPushAction("msgIdB", "0", InternalEvents.pushActionPlatformAndroid))

        countly.init(config())
        countly.halt()
        assertFalse(countly.recordPushAction("msgIdB", "0", InternalEvents.pushActionPlatformAndroid))
    }

    @Test
    fun setPushIntentAddMetadata_setsItsFlag() {
        val config = CountlyConfig()
        assertFalse(config.pushIntentAddMetadata)

        assertTrue(config.setPushIntentAddMetadata(true).pushIntentAddMetadata)
        assertFalse(config.setPushIntentAddMetadata(false).pushIntentAddMetadata)
    }

    private companion object {
        const val STORED_CONSENT_KEY = "ly.count.kmp.sdk.messaging.consent"
    }
}
