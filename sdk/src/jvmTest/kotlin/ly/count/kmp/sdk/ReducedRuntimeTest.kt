// Tests the SDK on a Java runtime that holds only some of the JDK's modules, as an app packaged with jlink or jpackage
// has. The machine's memory is told by the module jdk.management, which such a runtime holds only when the app names
// it: without it the SDK leaves the memory out. A JDK holds every module, so each test runs a scenario of
// ReducedRuntimeScenarios in a JVM of its own that is limited to the modules the test names.
package ly.count.kmp.sdk

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReducedRuntimeTest {
    private val directory = Files.createTempDirectory("countly-kmp-reduced-runtime-test").toFile()

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    /** The module jdk.management tells the machine's memory. */
    @Test
    fun withTheModuleJdkManagement_theMemoryIsRead() {
        val output = runWithModules("jdk.management", ReducedRuntimeScenarios.MEMORY_METRICS)

        assertTrue(Regex("total: \\d+, current: \\d+").matches(output.trim()), "printed [$output]")
    }

    /** With java.management alone there is an operating system's bean, which does not tell the machine's memory. */
    @Test
    fun withoutTheModuleJdkManagement_theMemoryIsNull() {
        val output = runWithModules("java.management", ReducedRuntimeScenarios.MEMORY_METRICS)

        assertEquals("total: null, current: null", output.trim())
    }

    /** Without java.management there is no operating system's bean. */
    @Test
    fun withoutTheManagementModules_theMemoryIsNull() {
        val output = runWithModules("java.base", ReducedRuntimeScenarios.MEMORY_METRICS)

        assertEquals("total: null, current: null", output.trim())
    }

    /** An exception the app handled is queued without the memory, which each crash report carries where it is told. */
    @Test
    fun withoutTheModuleJdkManagement_aHandledExceptionIsQueuedWithoutTheMemory() {
        val output = runWithModules("java.management", ReducedRuntimeScenarios.HANDLED_EXCEPTION)

        assertEquals("crash requests: 1, with memory: 0", output.trim())
    }

    /** The SDK starts and queues without java.management as well, which tells when the process started. */
    @Test
    fun withoutTheManagementModules_aHandledExceptionIsQueuedWithoutTheMemory() {
        val output = runWithModules("java.base", ReducedRuntimeScenarios.HANDLED_EXCEPTION)

        assertEquals("crash requests: 1, with memory: 0", output.trim())
    }

    /** Runs [scenario] of [ReducedRuntimeScenarios] in a JVM that holds [modules] and what they need, and returns what it printed. */
    private fun runWithModules(modules: String, scenario: String): String =
        runInOwnJvm(ReducedRuntimeScenarios::class.java, listOf(scenario, directory.path), File(directory, "$scenario.out"), listOf("--limit-modules", modules))
}
