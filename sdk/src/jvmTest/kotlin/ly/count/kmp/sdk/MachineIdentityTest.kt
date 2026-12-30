// Tests reading the model and the manufacturer of the machine the JVM runs on: from what each operating system gives,
// as files and command output stand in for it, and from this machine itself; and the readers of a file and of a
// command's output, which give null where they fail.
package ly.count.kmp.sdk

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class MachineIdentityTest {
    private val noFile: (String) -> String? = { null }
    private val noCommand: (List<String>) -> String? = { null }

    @Test
    fun macOs_modelFromSysctl_manufacturerApple() {
        val identity = readMachineIdentity(
            "Mac OS X",
            noFile,
            { command -> if (command == listOf("/usr/sbin/sysctl", "-n", "hw.model")) "Mac16,10\n" else null },
        )
        assertEquals(MachineIdentity("Mac16,10", "Apple"), identity)
    }

    @Test
    fun macOs_sysctlFails_noModel() {
        assertEquals(MachineIdentity(null, "Apple"), readMachineIdentity("Mac OS X", noFile, noCommand))
    }

    @Test
    fun linux_modelAndManufacturerFromTheDmiTables() {
        val files = mapOf(
            "/sys/devices/virtual/dmi/id/product_name" to "ThinkPad X1 Carbon Gen 11\n",
            "/sys/devices/virtual/dmi/id/sys_vendor" to "LENOVO\n",
        )
        assertEquals(
            MachineIdentity("ThinkPad X1 Carbon Gen 11", "LENOVO"),
            readMachineIdentity("Linux", { files[it] }, noCommand),
        )
    }

    @Test
    fun linux_noDmiTables_noModelOrManufacturer() {
        assertEquals(MachineIdentity(null, null), readMachineIdentity("Linux", noFile, noCommand))
    }

    @Test
    fun windows_modelAndManufacturerFromTheRegistry() {
        val output = "\r\nHKEY_LOCAL_MACHINE\\HARDWARE\\DESCRIPTION\\System\\BIOS\r\n" +
            "    BIOSVendor    REG_SZ    Microsoft Corporation\r\n" +
            "    SystemManufacturer    REG_SZ    Microsoft Corporation\r\n" +
            "    SystemProductName    REG_SZ    Surface Laptop 4\r\n" +
            "    SystemSKU    REG_SZ    Surface_Laptop_4_1952\r\n\r\n"
        var commands = 0
        val identity = readMachineIdentity(
            "Windows 11",
            noFile,
            { command ->
                commands++
                if (command.last() == "HKLM\\HARDWARE\\DESCRIPTION\\System\\BIOS" && command[1] == "query") output else null
            },
        )
        assertEquals(MachineIdentity("Surface Laptop 4", "Microsoft Corporation"), identity)
        assertEquals(1, commands, "one query of the registry gives both")
    }

    @Test
    fun windows_regRunsFromTheSystemDirectory() {
        var program: String? = null
        readMachineIdentity("Windows 10", noFile, { command -> program = command.first(); null })
        assertTrue(program!!.endsWith("\\System32\\reg.exe"), "program: $program")
    }

    @Test
    fun windows_registryFails_noModelOrManufacturer() {
        assertEquals(MachineIdentity(null, null), readMachineIdentity("Windows 11", noFile, noCommand))
    }

    @Test
    fun blankValues_areNull() {
        val files = mapOf(
            "/sys/devices/virtual/dmi/id/product_name" to " \n",
            "/sys/devices/virtual/dmi/id/sys_vendor" to "",
        )
        assertEquals(MachineIdentity(null, null), readMachineIdentity("Linux", { files[it] }, noCommand))
        assertEquals(MachineIdentity(null, "Apple"), readMachineIdentity("Mac OS X", noFile, { "\n" }))
    }

    @Test
    fun otherOrUnknownOs_noModelOrManufacturer() {
        assertEquals(MachineIdentity(null, null), readMachineIdentity("FreeBSD", { "x" }, { "x" }))
        assertEquals(MachineIdentity(null, null), readMachineIdentity(null, { "x" }, { "x" }))
    }

    /** On a Mac, the identity this machine has: a model such as Mac16,10 or MacBookPro18,3, made by Apple. */
    @Test
    fun thisMac_hasAModel() {
        assumeTrue(System.getProperty("os.name").startsWith("Mac"))
        val identity = readMachineIdentity()
        assertTrue(identity.model!!.matches(Regex("""[A-Za-z]+\d+,\d+""")), "model: ${identity.model}")
        assertEquals("Apple", identity.manufacturer)
    }

    @Test
    fun commandOutput_isItsStandardOutput() {
        assertEquals("hello\n", commandOutput(listOf("/bin/echo", "hello")))
    }

    @Test
    fun commandOutput_failingCommand_isNull() {
        assertNull(commandOutput(listOf("/usr/bin/false")))
    }

    @Test
    fun commandOutput_missingProgram_isNull() {
        assertNull(commandOutput(listOf("/no/such/program")))
    }

    @Test
    fun commandOutput_commandThatDoesNotEnd_isNull() {
        val started = System.nanoTime()
        assertNull(commandOutput(listOf("/bin/sleep", "30")))
        assertTrue(System.nanoTime() - started < 10_000_000_000L, "gave up on the command in time")
    }

    @Test
    fun fileText_isTheFilesText() {
        val file = Files.createTempFile("countly-kmp-test", ".txt").toFile()
        try {
            file.writeText("text\n")
            assertEquals("text\n", fileText(file.path))
        } finally {
            file.delete()
        }
    }

    @Test
    fun fileText_missingFile_isNull() {
        assertNull(fileText("/no/such/file"))
    }
}
