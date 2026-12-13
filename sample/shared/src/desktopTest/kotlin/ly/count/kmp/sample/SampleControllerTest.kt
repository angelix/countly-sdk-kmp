// Tests for the sample's controller against the real SDK on the JVM: starting and halting the shared
// instance, the state the screens show, and actions refused while the SDK is not running. The SDK
// stores into a temporary directory and reports to a server that is not there.
package ly.count.kmp.sample

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.DeviceIdType
import ly.count.kmp.sdk.setStorageDirectory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SampleControllerTest {
    //each test's own directory, under the build directory, which a clean removes; no test deletes it, as the SDK
    //may still be writing its last changes to it in the background after the halt
    private val storage: File = Files.createTempDirectory(
        Files.createDirectories(Path.of("build", "tmp", "sampleControllerTest")),
        "sample-controller",
    ).toFile()
    private val settings = SampleSettings(
        serverUrl = "http://localhost:1",
        appKey = "sample-test-key",
        deviceId = "",
        requireConsent = false,
        loggingEnabled = false,
        proxy = "",
    )

    @AfterTest
    fun tearDown() {
        Countly.sharedInstance().halt()
    }

    //the SDK's background work may log after the sample's last note
    private fun lastNote(controller: SampleController): String =
        controller.log.lines.value.last { it.message.startsWith("[Sample]") }.message

    @Test
    fun actionBeforeStart_isRefusedWithALogLine() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.recordEvent("purchase", "")

        assertTrue(lastNote(controller).contains("Start the SDK first"))
    }

    @Test
    fun start_initialisesTheSdk() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings)

        assertTrue(controller.running.value)
        assertTrue(Countly.sharedInstance().isInitialized())
    }

    @Test
    fun start_withInvalidSettings_isRefused() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(appKey = ""))

        assertFalse(controller.running.value)
        assertTrue(lastNote(controller).contains("The app key is empty."))
    }

    @Test
    fun start_withDeviceId_usesIt() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(deviceId = "device-7"))

        assertEquals("device-7", controller.deviceIdState.value?.id)
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, controller.deviceIdState.value?.type)
    }

    @Test
    fun start_withAProxy_givesItToTheSdk() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(proxy = "socks5://127.0.0.1:9"))

        assertEquals("socks5://127.0.0.1:9", Countly.sharedInstance().requestQueue().getProxy())
    }

    @Test
    fun start_withABlankProxy_setsNone() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(proxy = " "))

        assertNull(Countly.sharedInstance().requestQueue().getProxy())
    }

    @Test
    fun setProxy_changesTheRunningSdksProxy_andNotesWhatTheSdkReports() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        controller.start(settings)

        controller.setProxy("not ready")

        assertEquals("not ready", Countly.sharedInstance().requestQueue().getProxy())
        assertEquals("[Sample] The SDK's proxy: not ready", lastNote(controller))

        controller.setProxy("")

        assertNull(Countly.sharedInstance().requestQueue().getProxy())
        assertEquals("[Sample] The SDK's proxy: none", lastNote(controller))
    }

    @Test
    fun setProxy_beforeStart_isRefused() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.setProxy("127.0.0.1:9")

        assertTrue(lastNote(controller).contains("Start the SDK first"))
    }

    @Test
    fun startWhileRunning_isRefused() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        controller.start(settings)

        controller.start(settings)

        assertTrue(controller.running.value)
        assertTrue(lastNote(controller).contains("already running"))
    }

    @Test
    fun halt_stopsTheSdk_andStartInitialisesAfresh() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        controller.start(settings.copy(deviceId = "device-7"))

        controller.halt()

        assertFalse(controller.running.value)
        assertNull(controller.deviceIdState.value)

        controller.start(settings.copy(deviceId = "device-8"))

        assertTrue(controller.running.value)
        assertEquals("device-8", controller.deviceIdState.value?.id)
    }

    @Test
    fun runEveryAction_beforeStart_isRefused() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.runEveryAction()

        assertTrue(lastNote(controller).contains("Start the SDK first"))
    }

    @Test
    fun runEveryAction_runsEachFeaturesAction() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        controller.start(settings)

        controller.runEveryAction()

        val sampleLines = controller.log.lines.value.map { it.message }.filter { it.startsWith("[Sample]") }
        assertEquals(emptyList(), sampleLines.filter { it.contains("Failed") || it.contains("Start the SDK first") })
        listOf(
            "Began a session.", "Recorded the event purchase.", "Ended the timed event level.", "Stopped the view Settings.",
            "Recorded a handled exception.", "Saved the user profile.", "Set the location.", "Ended the trace image_processing.",
            "Recorded a network trace for api_profile.", "Asked the server for the remote config values.",
            "Asked the SDK to send its stored requests.",
        ).forEach { expected -> assertTrue(sampleLines.any { it.endsWith(expected) }, "missing: $expected") }
    }

    @Test
    fun launch_withAutorun_savesTheSettingsAndStarts() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        //saved with console logging off: the first launch's default turns it on
        val store = SettingsStore(MapSettings()).apply { save(settings.copy(serverUrl = "http://localhost:2")) }

        controller.launch(LaunchOptions(serverUrl = "http://localhost:1", appKey = "launch-key", autorun = true, nativeCrash = false), store)

        assertEquals("launch-key", store.load().appKey)
        assertEquals("http://localhost:1", store.load().serverUrl)
        assertTrue(controller.running.value)
    }

    @Test
    fun launch_withoutAutorun_onlySavesTheSettings() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings())

        controller.launch(LaunchOptions(serverUrl = null, appKey = "launch-key", autorun = false, nativeCrash = false), store)

        assertEquals("launch-key", store.load().appKey)
        assertEquals(defaultServerUrl, store.load().serverUrl)
        assertFalse(controller.running.value)
    }

    @Test
    fun launch_withAProxy_savesItAndStartsWithIt() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings()).apply { save(settings) }

        controller.launch(LaunchOptions(serverUrl = null, appKey = null, autorun = true, nativeCrash = false, proxy = "127.0.0.1:9"), store)

        assertEquals("127.0.0.1:9", store.load().proxy)
        assertEquals("127.0.0.1:9", Countly.sharedInstance().requestQueue().getProxy())
    }

    @Test
    fun launch_withoutAProxy_keepsTheSavedOne() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings()).apply { save(settings.copy(proxy = "127.0.0.1:9")) }

        controller.launch(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = false), store)

        assertEquals("127.0.0.1:9", store.load().proxy)
    }

    /** The desktop has no native code of the sample's to crash in: the launch starts the SDK and says so. */
    @Test
    fun launch_withANativeCrash_startsTheSdk_andSaysThatTheDesktopHasNone() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings()).apply { save(settings) }

        controller.launch(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = true), store)

        assertTrue(controller.running.value)
        assertTrue(lastNote(controller).contains("no native crash"), lastNote(controller))
    }

    /** The tour of screens is the iOS app's own; the launch starts the SDK for it. */
    @Test
    fun launch_withAViewTour_startsTheSdk() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings()).apply { save(settings) }

        controller.launch(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = false, viewTour = true), store)

        assertTrue(controller.running.value)
    }

    @Test
    fun crashNatively_onTheDesktop_saysThatThereIsNone() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.crashNatively()

        assertTrue(lastNote(controller).contains("no native crash"), lastNote(controller))
    }

    @Test
    fun start_requiringConsent_givesNoConsent() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(requireConsent = true))

        assertEquals(false, controller.consents.value[Countly.CountlyFeatureNames.events])

        controller.giveAllConsent()

        assertEquals(true, controller.consents.value[Countly.CountlyFeatureNames.events])
    }

    @Test
    fun start_withConsoleLoggingOff_turnsOffAnEarlierStartsConsoleLogging() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        val console = captureConsole {
            controller.start(settings.copy(loggingEnabled = true))
            controller.halt()
            controller.start(settings.copy(loggingEnabled = false))
        }

        assertTrue(console.contains(INIT_LINE), "the first start logs to the console")
        assertFalse(Countly.sharedInstance().isLoggingEnabled())
    }

    /** Runs [block] with the console's output and error streams going to a string, and returns that string. */
    private fun captureConsole(block: () -> Unit): String {
        val captured = ByteArrayOutputStream()
        val stream = PrintStream(captured, true, Charsets.UTF_8)
        val out = System.out
        val err = System.err
        System.setOut(stream)
        System.setErr(stream)
        try {
            block()
        } finally {
            System.setOut(out)
            System.setErr(err)
        }
        return captured.toString(Charsets.UTF_8)
    }

    // The tests below run the controller's scope on a dispatcher that runs a coroutine only when the test calls
    // runCurrent, as a screen's main thread runs one only once it has handled a click.

    @Test
    fun log_keepsTheSdkLinesOfAStartMadeAtOnce() = runTest {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings)
        runCurrent()

        assertTrue(controller.log.lines.value.any { it.message.contains(INIT_LINE) })
    }

    @Test
    fun log_keepsEveryLineOfALongBurst() = runTest {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        runCurrent()

        controller.start(settings)
        controller.runEveryAction()
        runCurrent()

        assertTrue(controller.log.lines.value.any { it.message.contains(INIT_LINE) })
    }

    @Test
    fun log_putsTheSampleNoteAfterTheSdkLinesOfItsAction() = runTest {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        runCurrent()
        controller.start(settings)
        runCurrent()

        controller.recordEvent("purchase", "")
        runCurrent()

        val messages = controller.log.lines.value.map { it.message }
        val eventLine = messages.indexOfFirst { it.contains(EVENT_LINE) }
        val eventNote = messages.indexOfFirst { it == "[Sample] Recorded the event purchase." }
        assertTrue(eventLine in 0 until eventNote, "event line at $eventLine, note at $eventNote in $messages")
    }

    @Test
    fun afterAWait_runsTheActionOnlyWhenTheWaitIsOver() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        var ran = false

        controller.afterAWait(5_000) { ran = true }

        advanceTimeBy(4_999)
        assertFalse(ran)
        advanceTimeBy(2)
        assertTrue(ran)
    }

    private companion object {
        /** A line the SDK logs on every init. */
        const val INIT_LINE = "[Init] Initializing Countly"

        /** A line the SDK logs when it records the event purchase. */
        const val EVENT_LINE = "[ModuleEvents] recordEventInternal, key:[purchase]"
    }
}
