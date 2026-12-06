// Tests for the device ID: setting it, changing it with and without merge, the temporary ID mode, and the
// handle's life. Ported from the Countly Android SDK's ModuleDeviceIdTests, with the change cases this
// task's modules can show.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModuleDeviceIdTests {
    private fun validateDeviceIdDeveloperSupplied(expectedDeviceId: String, countly: Countly) {
        assertEquals(expectedDeviceId, countly.deviceId().getID())
        assertEquals(DeviceIdType.DEVELOPER_SUPPLIED, countly.deviceId().getType())
    }

    private fun validateDeviceIdIsSdkGenerated(countly: Countly) {
        assertTrue(countly.deviceId().getID().isNotEmpty())
        assertEquals(DeviceIdType.OPEN_UDID, countly.deviceId().getType())
    }

    /** setID with the current developer supplied ID changes nothing. */
    @Test
    fun setID_sameCustom() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        validateDeviceIdDeveloperSupplied(TestUtils.commonDeviceId, countly)

        countly.deviceId().setID(TestUtils.commonDeviceId)

        validateDeviceIdDeveloperSupplied(TestUtils.commonDeviceId, countly)
        countly.halt()
    }

    /** setID with a new ID over a developer supplied one sets it. */
    @Test
    fun setID_custom() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.deviceId().setID("NEW_ID")

        validateDeviceIdDeveloperSupplied("NEW_ID", countly)
        countly.halt()
    }

    /** setID over a generated ID sets a developer supplied one; null, empty and the same ID change nothing. */
    @Test
    fun setID() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, deviceId = null))
        validateDeviceIdIsSdkGenerated(countly)

        countly.deviceId().setID("NEW_ID")
        validateDeviceIdDeveloperSupplied("NEW_ID", countly)
        countly.deviceId().setID(null)
        validateDeviceIdDeveloperSupplied("NEW_ID", countly)
        countly.deviceId().setID("")
        validateDeviceIdDeveloperSupplied("NEW_ID", countly)
        countly.deviceId().setID(countly.deviceId().getID())
        validateDeviceIdDeveloperSupplied("NEW_ID", countly)
        countly.halt()
    }

    /** setID over a generated ID merges: the queue gets a request that moves the old ID's data to the new one. */
    @Test
    fun setID_overGeneratedIdMerges() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, deviceId = null))
        val generated = countly.deviceId().getID()

        countly.deviceId().setID("NEW_ID")

        val merge = TestUtils.getCurrentRQ(countly, "old_device_id=").single()
        assertEquals(generated, merge["old_device_id"])
        assertEquals("NEW_ID", merge["device_id"])
        countly.halt()
    }

    /** A change with merge queues the merge request and tells the modules, without merge. */
    @Test
    fun changeWithMerge_queuesTheMergeAndNotifiesModules() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        countly.deviceId().changeWithMerge("merged")

        assertEquals("merged", countly.deviceId().getID())
        assertEquals(TestUtils.commonDeviceId, TestUtils.getCurrentRQ(countly, "old_device_id=").single()["old_device_id"])
        assertEquals(listOf("initFinished", "deviceIdChanged false"), recording.calls)
        countly.halt()
    }

    /** A change without merge sends no merge request and tells the modules. */
    @Test
    fun changeWithoutMerge_notifiesModules() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        countly.deviceId().changeWithoutMerge("other")

        assertEquals("other", countly.deviceId().getID())
        assertTrue(TestUtils.getCurrentRQ(countly, "old_device_id=").isEmpty())
        assertEquals("deviceIdChanged true", recording.calls.last())
        countly.halt()
    }

    /** Null IDs and the current ID are ignored by both changes; an empty ID with merge is ignored with a w601. */
    @Test
    fun invalidChangesAreIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        countly.deviceId().changeWithMerge(null)
        countly.deviceId().changeWithoutMerge(null)
        countly.deviceId().changeWithMerge("")
        countly.deviceId().changeWithMerge(TestUtils.commonDeviceId)
        countly.deviceId().changeWithoutMerge(TestUtils.commonDeviceId)

        validateDeviceIdDeveloperSupplied(TestUtils.commonDeviceId, countly)
        assertEquals(3, TestUtils.logCode(countly, "w601"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[DeviceId] changeDeviceIdWithMerge, provided device ID value was 'null'. Request will be ignored"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleDeviceId] changeDeviceIdWithoutMergeInternal, We are attempting to change the device ID to the same ID, request will be ignored"))
        countly.halt()
    }

    /** An empty ID without merge is ignored with a warning and a w601, so the stored ID stays the current one. */
    @Test
    fun changeWithoutMerge_emptyIdIsIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        countly.deviceId().changeWithoutMerge("")

        validateDeviceIdDeveloperSupplied(TestUtils.commonDeviceId, countly)
        assertEquals(TestUtils.commonDeviceId, countly.countlyStore!!.getDeviceID())
        assertEquals(1, TestUtils.logCode(countly, "w601"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleDeviceId] changeDeviceIdWithoutMergeInternal, provided device ID can't be empty string"))
        countly.halt()
    }

    /** Entering temporary ID mode and leaving it with a change: queued requests get the new ID. */
    @Test
    fun temporaryIdMode_enterAndExit() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.deviceId().enableTemporaryIdMode()
        assertEquals(DeviceIdType.TEMPORARY_ID, countly.deviceId().getType())
        countly.requestQueue().addDirectRequest(mapOf("while" to "temporary"))
        assertEquals(DeviceId.temporaryCountlyDeviceId, TestUtils.getCurrentRQ(countly, "while=").single()["device_id"])

        countly.deviceId().changeWithMerge("real")

        assertEquals(DeviceIdState("real", DeviceIdType.DEVELOPER_SUPPLIED), countly.deviceId().state.value)
        assertEquals("real", TestUtils.getCurrentRQ(countly, "while=").single()["device_id"])
        countly.halt()
    }

    /** A handle kept from before a halt is ignored with an error. */
    @Test
    fun staleHandleIsIgnored() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))
        val handle = countly.deviceId()
        countly.halt()
        countly.init(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        handle.changeWithoutMerge("ignored")

        assertEquals(TestUtils.commonDeviceId, countly.deviceId().getID())
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[DeviceId] changeWithoutMerge, this handle belongs to an instance that was stopped or halted since, the call is ignored. Use the instance's deviceId() again."))
        countly.halt()
    }
}
