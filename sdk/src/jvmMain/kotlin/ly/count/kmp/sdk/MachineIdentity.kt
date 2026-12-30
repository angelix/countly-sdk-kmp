// Reads the model and the manufacturer of the machine the JVM runs on, which the JVM does not tell: on macOS the model
// from sysctl, on Linux both from the firmware's DMI tables, on Windows both from the registry's copy of the BIOS's
// tables. JvmMetricProvider reports them as the device and its manufacturer.
package ly.count.kmp.sdk

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The [model] and the [manufacturer] of a machine, each null when it could not be read. */
internal data class MachineIdentity(val model: String?, val manufacturer: String?)

/**
 * Reads the identity of the machine whose operating system is named [osName], the JVM's `os.name`. [readFile] gives
 * the text of a file and [runCommand] the standard output of a command, each null when it fails.
 */
internal fun readMachineIdentity(
    osName: String? = System.getProperty("os.name"),
    readFile: (String) -> String? = ::fileText,
    runCommand: (List<String>) -> String? = ::commandOutput,
): MachineIdentity =
    when {
        osName == null -> MachineIdentity(null, null)
        osName.startsWith("Mac") ->
            MachineIdentity(runCommand(listOf("/usr/sbin/sysctl", "-n", "hw.model")).usable(), "Apple")
        osName.startsWith("Linux") ->
            MachineIdentity(readFile("$DMI_DIRECTORY/product_name").usable(), readFile("$DMI_DIRECTORY/sys_vendor").usable())
        osName.startsWith("Windows") -> {
            val bios = runCommand(listOf(registryProgram(), "query", BIOS_REGISTRY_KEY))
            MachineIdentity(registryValue(bios, "SystemProductName"), registryValue(bios, "SystemManufacturer"))
        }
        else -> MachineIdentity(null, null)
    }

/** The text of the file at [path], or null when it can not be read. */
internal fun fileText(path: String): String? =
    try {
        File(path).readText()
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

/**
 * The standard output of [command], or null when it can not be started, ends with a failure, or has not ended within
 * [COMMAND_TIMEOUT_SECONDS]. The output is read after the command ends, which suits the few lines the commands here
 * print.
 */
internal fun commandOutput(command: List<String>): String? =
    try {
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else if (process.exitValue() != 0) {
            null
        } else {
            process.inputStream.bufferedReader().use { it.readText() }
        }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        null
    }

/** Windows's reg.exe, from the system directory, so that no program of the same name elsewhere runs in its place. */
private fun registryProgram(): String = (System.getenv("SystemRoot") ?: "C:\\Windows") + "\\System32\\reg.exe"

/** The value of the string [name] in [output], what `reg query` prints for a key, or null when it holds none. */
private fun registryValue(output: String?, name: String): String? =
    output?.lineSequence()
        ?.mapNotNull { Regex("""^\s*${Regex.escape(name)}\s+REG_SZ\s+(.*)$""").find(it.trimEnd('\r')) }
        ?.firstOrNull()
        ?.groupValues
        ?.get(1)
        .usable()

/** The text without the space around it, or null when nothing else is left. */
private fun String?.usable(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private const val DMI_DIRECTORY = "/sys/devices/virtual/dmi/id"
private const val BIOS_REGISTRY_KEY = "HKLM\\HARDWARE\\DESCRIPTION\\System\\BIOS"
private const val COMMAND_TIMEOUT_SECONDS = 2L
