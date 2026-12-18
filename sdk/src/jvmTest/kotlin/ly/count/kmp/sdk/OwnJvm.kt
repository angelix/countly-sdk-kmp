// Runs a main of the test classes in a JVM of its own, for the tests of what only a real JVM shows: what happens
// around its exit, and what the SDK does on a Java runtime that holds only some of the JDK's modules.
package ly.count.kmp.sdk

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.fail

/**
 * Runs the main of [mainClass] with [arguments] in a JVM of its own, started with [jvmOptions] and the class path of
 * this JVM, and returns what it printed, which is kept in [output]; fails when it does not exit.
 */
internal fun runInOwnJvm(mainClass: Class<*>, arguments: List<String>, output: File, jvmOptions: List<String> = emptyList()): String {
    val java = File(System.getProperty("java.home"), "bin/java").path
    val command = listOf(java) + jvmOptions + listOf("-cp", System.getProperty("java.class.path"), mainClass.name) + arguments
    val process = ProcessBuilder(command)
        .redirectErrorStream(true)
        .redirectOutput(output)
        .start()
    if (!process.waitFor(30, TimeUnit.SECONDS)) {
        process.destroyForcibly().waitFor()
        fail("the JVM of $arguments did not exit, it printed [${output.readText()}]")
    }
    return output.readText()
}
