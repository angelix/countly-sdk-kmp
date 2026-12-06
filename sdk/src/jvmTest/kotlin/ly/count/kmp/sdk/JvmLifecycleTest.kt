// Tests for the lifecycle on the JVM, where nothing reports the app's lifecycle by itself: the app tells the SDK it
// came to or left the foreground with onStart and onStop, and a shutdown hook writes what the SDK holds only in
// memory to its files when the JVM exits.
package ly.count.kmp.sdk

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JvmLifecycleTest {
    private val directory = Files.createTempDirectory("countly-kmp-lifecycle-test").toFile()

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    /** onStart and onStop reach every module, with the screen count after the start or stop. */
    @Test
    fun onStartAndOnStopReachTheModules() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        countly.onStart()
        countly.onStop()

        assertEquals(listOf("onActivityStarted null 1", "onActivityStopped 0"), recording.calls.filter { it.startsWith("onActivity") })
        assertTrue(countly.hasBeenCalledOnStart())
        countly.halt()
    }

    /** Sessions are manual by default on the JVM: onStart begins no session, and the app begins its own. */
    @Test
    fun onStartBeginsNoSessionByDefault() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, platformSessionDefault = true))

        countly.onStart()
        assertEquals(0, TestUtils.getCurrentRQ(countly, "begin_session").size)

        countly.sessions().beginSession()
        assertEquals(1, TestUtils.getCurrentRQ(countly, "begin_session").size)
        countly.onStop()
        countly.halt()
    }

    /** With manual session control turned off, the first onStart begins a session and the balancing onStop ends it. */
    @Test
    fun disableManualSessionControl_onStartAndOnStopBeginAndEndTheSession() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).disableManualSessionControl())

        countly.onStart()
        assertEquals(1, TestUtils.getCurrentRQ(countly, "begin_session").size)

        countly.onStop()
        assertEquals(1, TestUtils.getCurrentRQ(countly, "end_session").size)
        countly.halt()
    }

    /** An onStop with no onStart before it is logged and reaches no module. */
    @Test
    fun onStopWithoutOnStartIsIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler).setLogListener(log)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        countly.onStop()

        assertTrue(log.has(ModuleLog.LogLevel.Error, "must call onStart before onStop"))
        assertEquals(emptyList(), recording.calls.filter { it.startsWith("onActivity") })
        countly.halt()
    }

    /** Before init, onStart and onStop are ignored with a warning. */
    @Test
    fun onStartAndOnStopBeforeInitAreIgnored() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        countly.onStart()
        countly.onStop()

        assertEquals(listOf("init must be called before onStart", "init must be called before onStop"), log.messages(ModuleLog.LogLevel.Warning))
    }

    /** Init registers the shutdown hook with the JVM, once however often the SDK is initialised. */
    @Test
    fun initRegistersTheShutdownHookOnce() = runCountlyTest {
        val first = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val second = Countly().init(TestUtils.createBaseConfig(testScheduler))

        //removing the hook succeeds only when it is registered; it is put back for the rest of the run
        assertTrue(Runtime.getRuntime().removeShutdownHook(JvmShutdownHook.thread))
        Runtime.getRuntime().addShutdownHook(JvmShutdownHook.thread)
        first.halt()
        second.halt()
    }

    /**
     * In explicit storage mode a request is held in memory until the caches are written. The shutdown hook writes
     * them, so the request is in the instance's file when the JVM is gone.
     */
    @Test
    fun theShutdownHookWritesTheCachesToTheFiles() = runCountlyTest {
        val name = "shutdownHook"
        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode().setStorageDirectory(directory.path)
        config.storageOverride = null
        val countly = Countly.instance(name).init(config)
        val file = storageFile(PlatformContext(directory.path), countly.storageNamespace, TestUtils.commonAppKey)
        countly.requestQueue().addDirectRequest(mapOf("written" to "at_exit"))
        assertTrue(storedRequests(file).none { it.contains("written=at_exit") })

        JvmShutdownHook.run()

        assertEquals(1, storedRequests(file).count { it.contains("written=at_exit") })
        Countly.removeInstance(name)
        //the stopped instance's last writes reach the file before the directory is deleted
        createKeyValueStorage(PlatformContext(directory.path), countly.storageNamespace, TestUtils.commonAppKey, ModuleLog()).flush()
    }

    /** The requests stored in [file], read through a storage of its own. */
    private fun storedRequests(file: java.io.File): List<String> =
        CountlyStore(openPropertiesStorage(file, ModuleLog()), ModuleLog()).getRequests().toList()
}
