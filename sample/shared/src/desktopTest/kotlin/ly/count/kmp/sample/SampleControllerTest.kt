// Tests for the sample's controller against the real SDK on the JVM: starting and halting the shared
// instance, the state the screens show, and actions refused while the SDK is not running. The SDK
// stores into a temporary directory and reports to a server that is not there.
package ly.count.kmp.sample

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.DeviceIdType
import ly.count.kmp.sdk.setStorageDirectory
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SampleControllerTest {
    private val storage: File = Files.createTempDirectory("sample-controller").toFile()
    private val settings = SampleSettings(
        serverUrl = "http://localhost:1",
        appKey = "sample-test-key",
        deviceId = "",
        requireConsent = false,
        loggingEnabled = false,
    )

    @AfterTest
    fun tearDown() {
        Countly.sharedInstance().halt()
        storage.deleteRecursively()
    }

    private fun lastLine(controller: SampleController): String = controller.log.lines.value.last().message

    @Test
    fun actionBeforeStart_isRefusedWithALogLine() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.recordEvent("purchase", "")

        assertTrue(lastLine(controller).contains("Start the SDK first"))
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
        assertTrue(lastLine(controller).contains("The app key is empty."))
    }

    @Test
    fun start_withDeviceId_usesIt() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(deviceId = "device-7"))

        assertEquals("device-7", controller.deviceIdState.value?.id)
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, controller.deviceIdState.value?.type)
    }

    @Test
    fun startWhileRunning_isRefused() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        controller.start(settings)

        controller.start(settings)

        assertTrue(controller.running.value)
        assertTrue(lastLine(controller).contains("already running"))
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

        assertTrue(lastLine(controller).contains("Start the SDK first"))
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
        val store = SettingsStore(MapSettings())

        controller.launch(LaunchOptions(serverUrl = "http://localhost:1", appKey = "launch-key", autorun = true), store)

        assertEquals("launch-key", store.load().appKey)
        assertEquals("http://localhost:1", store.load().serverUrl)
        assertTrue(controller.running.value)
    }

    @Test
    fun launch_withoutAutorun_onlySavesTheSettings() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }
        val store = SettingsStore(MapSettings())

        controller.launch(LaunchOptions(serverUrl = null, appKey = "launch-key", autorun = false), store)

        assertEquals("launch-key", store.load().appKey)
        assertEquals(defaultServerUrl, store.load().serverUrl)
        assertFalse(controller.running.value)
    }

    @Test
    fun start_requiringConsent_givesNoConsent() = runTest(UnconfinedTestDispatcher()) {
        val controller = SampleController(backgroundScope) { it.setStorageDirectory(storage.path) }

        controller.start(settings.copy(requireConsent = true))

        assertEquals(false, controller.consents.value[Countly.CountlyFeatureNames.events])

        controller.giveAllConsent()

        assertEquals(true, controller.consents.value[Countly.CountlyFeatureNames.events])
    }
}
