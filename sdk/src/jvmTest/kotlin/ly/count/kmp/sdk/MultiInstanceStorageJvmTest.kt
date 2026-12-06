// Tests for several instances over the JVM's file storage, where the SDK picks each instance's file by its namespace:
// the shared instance keeps the default file and a named one its own, data an earlier SDK left in the default file is
// kept, and one config initialising two instances gives each its own stored state and internal limits. Ported from
// the Countly Android SDK's MultiInstanceTests, whose instances keep their data in SharedPreferences files the same way.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONObject
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class MultiInstanceStorageJvmTest {
    private val directory = Files.createTempDirectory("countly-kmp-multi-instance-test").toFile()
    private val context = PlatformContext(directory.path)

    @AfterTest
    fun tearDown() {
        Countly.haltAllInstances()
        Countly.listInstances().filter { it != Countly.DEFAULT_NAME }.forEach { Countly.removeInstance(it) }
        directory.deleteRecursively()
    }

    /** A config for [appKey] and [deviceId] with manual sessions, whose instance keeps its data in the test's directory. */
    private fun TestScope.config(appKey: String, deviceId: String?): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler, deviceId = deviceId).setAppKey(appKey).enableManualSessionControl()
        config.platformContext = context
        config.storageOverride = null
        return config
    }

    /** The store over what the file of [namespace] holds now, read from the file. */
    private fun storeInFile(namespace: String): CountlyStore {
        flushOpenStorages()
        return CountlyStore(openPropertiesStorage(storageFile(context, namespace, TestUtils.commonAppKey), ModuleLog()), ModuleLog())
    }

    private fun requestsIn(store: CountlyStore): List<Map<String, String>> = store.getRequests().map(TestUtils::requestParams)

    /** The shared instance writes the default file and a named instance only its own. */
    @Test
    fun defaultUsesTheDefaultFile_namedIsIsolatedAtFileLevel() = runCountlyTest {
        val def = Countly.sharedInstance().init(config(APP_KEY_A, DEVICE_A))
        def.sessions().beginSession()
        val named = Countly.instance("instFile").init(config(APP_KEY_B, DEVICE_B))
        named.sessions().beginSession()

        val rqDefault = requestsIn(storeInFile(""))
        assertTrue(rqDefault.any { "begin_session" in it })
        assertTrue(rqDefault.all { it["app_key"] == APP_KEY_A }, "the default file must hold only the shared instance's requests")

        val rqNamed = requestsIn(storeInFile(CountlyStore.sanitizeNamespace("instFile")))
        assertTrue(rqNamed.any { "begin_session" in it })
        assertTrue(rqNamed.all { it["app_key"] == APP_KEY_B }, "the named file must hold only the named instance's requests")
    }

    /** The shared instance reads the device ID and requests that an earlier run left in the default file. */
    @Test
    fun defaultInstance_readsDataStoredBeforeInit_noDataLoss() = runCountlyTest {
        val earlierStorage = openPropertiesStorage(storageFile(context, "", TestUtils.commonAppKey), ModuleLog())
        val earlierRun = CountlyStore(earlierStorage, ModuleLog())
        earlierRun.setDeviceID("stored_device")
        earlierRun.addRequest("app_key=$APP_KEY_A&device_id=stored_device&stored_marker=1", false)
        earlierStorage.flush()

        val def = Countly.sharedInstance().init(config(APP_KEY_A, null))

        assertEquals("", def.storageNamespace)
        assertEquals("stored_device", def.countlyStore!!.getDeviceID())
        assertTrue(TestUtils.getCurrentRQ(def).any { "stored_marker" in it }, "a request queued before the init must survive it")
    }

    /** SDK behavior settings stored for one instance lower only that instance's limits, not another's from the same config. */
    @Test
    fun internalLimits_serverSettingsOfOneInstanceDoNotRetruncateAnother() = runCountlyTest {
        val instB = openPropertiesStorage(storageFile(context, CountlyStore.sanitizeNamespace("instB"), TestUtils.commonAppKey), ModuleLog())
        CountlyStore(instB, ModuleLog()).setServerConfig(JSONObject().put("t", 1L).put("v", 1).put("c", JSONObject().put("lkl", 5)).toString())
        instB.flush()

        val shared = config(APP_KEY_A, DEVICE_A)
        shared.sdkInternalLimits.setMaxKeyLength(40)

        val withServerLimit = Countly.instance("instB").init(shared)
        val withoutServerLimit = Countly.instance("instFresh").init(shared)

        assertEquals(5, withServerLimit.sdkInternalLimits.maxKeyLength, "the instance whose stored settings lower the limit must use the server value")
        assertEquals(40, withoutServerLimit.sdkInternalLimits.maxKeyLength, "the other instance must keep the developer's limit, not take the server's")
        assertEquals(40, shared.sdkInternalLimits.maxKeyLength, "and the developer's own config must be left untouched")
    }

    /**
     * One config initialising two instances: the second initialises, the instances do not share their internal limits,
     * a value the developer changes between the two inits is used, and the first instance is otherwise untouched.
     */
    @Test
    fun sharedConfigObject_secondInstanceInitialisesWithIsolatedState() = runCountlyTest {
        val shared = config(APP_KEY_A, DEVICE_A)
            .setRequiresConsent(true)
            .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions))
        shared.sdkInternalLimits.setMaxKeyLength(40)

        val def = Countly.sharedInstance().init(shared)
        assertTrue(def.isInitialized(), "the first instance initialises normally")
        def.sessions().beginSession()

        shared.setDeviceId(DEVICE_B)
        val named = Countly.instance("instCfgA").init(shared)

        assertTrue(named.isInitialized(), "a second instance must initialise from a shared config")
        assertEquals(CountlyStore.sanitizeNamespace("instCfgA"), named.storageNamespace)
        assertEquals(DEVICE_B, storeInFile(CountlyStore.sanitizeNamespace("instCfgA")).getDeviceID(), "the device id set before the second init must be used")
        assertEquals(DEVICE_A, storeInFile("").getDeviceID(), "the first instance keeps its own device id")

        assertNotSame(def.sdkInternalLimits, named.sdkInternalLimits, "instances must not share the limits they read on every event")
        named.sdkInternalLimits.setMaxKeyLength(7)
        assertEquals(40, def.sdkInternalLimits.maxKeyLength, "changing one instance's limits must not touch the other's")

        assertTrue(def.isInitialized())
        assertEquals(APP_KEY_A, def.moduleRequestQueue!!.baseInfoProvider.getAppKey())
        val rqDefault = TestUtils.getCurrentRQ(def)
        assertEquals(1, rqDefault.count { "begin_session" in it })
        assertTrue(rqDefault.all { it["app_key"] == APP_KEY_A })
        assertNotNull(def.moduleConsent)
        assertTrue(def.moduleConsent!!.requiresConsent, "the first instance keeps the consent requirement it was configured with")
        assertTrue(named.moduleConsent!!.requiresConsent, "the second instance takes the consent requirement the config carries")
    }

    /** With one config initialising two instances, the timer of each sends what its own queue holds. */
    @Test
    fun sharedConfigObject_eachTimerSendsItsOwnQueue() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/i", status = 500)
        val shared = TestUtils.createBaseConfig(testScheduler, server, DEVICE_A).setAppKey(APP_KEY_A).enableManualSessionControl()
        shared.platformContext = context
        shared.storageOverride = null
        val def = Countly.sharedInstance().init(shared)
        Countly.instance("instTimer").init(shared)
        def.requestQueue().addDirectRequest(mapOf("queued" to "default"))
        runCurrent()
        server.respond("/i")

        advanceTimeBy(def.timerPeriodMs)
        runCurrent()

        assertEquals(2, server.received.count { it.params["queued"] == "default" }, "the default instance's request must be sent again on its timer")
    }

    private companion object {
        const val APP_KEY_A = "appKeyA"
        const val APP_KEY_B = "appKeyB"
        const val DEVICE_A = "deviceA"
        const val DEVICE_B = "deviceB"
    }
}
