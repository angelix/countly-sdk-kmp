// Tests for the sample's launch options: the server, app key and autorun switch a launch can carry,
// read from the process arguments the desktop and iOS apps receive.
package ly.count.kmp.sample

import kotlin.test.Test
import kotlin.test.assertEquals

class LaunchOptionsTest {
    @Test
    fun noArguments_givesNoOptions() {
        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false), parseLaunchOptions(emptyList()))
    }

    @Test
    fun readsEveryOption() {
        val options = parseLaunchOptions(listOf("--server", "http://localhost:8080", "--app-key", "key-1", "--autorun"))

        assertEquals(LaunchOptions(serverUrl = "http://localhost:8080", appKey = "key-1", autorun = true), options)
    }

    @Test
    fun ignoresOtherArguments() {
        val options = parseLaunchOptions(listOf("/path/to/app", "-NSDocumentRevisionsDebugMode", "YES", "--app-key", "key-1"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = "key-1", autorun = false), options)
    }

    @Test
    fun optionWithoutAValue_isIgnored() {
        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false), parseLaunchOptions(listOf("--server")))
    }
}
