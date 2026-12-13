// Tests for the sample's launch options: the server, app key, proxy, autorun switch, native crash switch and view
// tour switch a launch can carry, read from the process arguments the desktop and iOS apps receive.
package ly.count.kmp.sample

import kotlin.test.Test
import kotlin.test.assertEquals

class LaunchOptionsTest {
    @Test
    fun noArguments_givesNoOptions() {
        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = false), parseLaunchOptions(emptyList()))
    }

    @Test
    fun readsEveryOption() {
        val options = parseLaunchOptions(
            listOf(
                "--server", "http://localhost:8080", "--app-key", "key-1", "--proxy", "socks5://127.0.0.1:9050",
                "--autorun", "--native-crash", "--view-tour",
            ),
        )

        assertEquals(
            LaunchOptions(
                serverUrl = "http://localhost:8080",
                appKey = "key-1",
                autorun = true,
                nativeCrash = true,
                viewTour = true,
                proxy = "socks5://127.0.0.1:9050",
            ),
            options,
        )
    }

    /** An empty proxy is a value of its own: it replaces a saved proxy with none. */
    @Test
    fun emptyProxy_isRead() {
        val options = parseLaunchOptions(listOf("--proxy", "", "--autorun"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = true, nativeCrash = false, proxy = ""), options)
    }

    @Test
    fun viewTourAlone_asksForNothingElse() {
        val options = parseLaunchOptions(listOf("--view-tour"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = false, viewTour = true), options)
    }

    @Test
    fun autorunAlone_asksForNoNativeCrash() {
        val options = parseLaunchOptions(listOf("--autorun"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = true, nativeCrash = false), options)
    }

    @Test
    fun nativeCrashAlone_asksForNoAutorun() {
        val options = parseLaunchOptions(listOf("--native-crash"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = true), options)
    }

    @Test
    fun ignoresOtherArguments() {
        val options = parseLaunchOptions(listOf("/path/to/app", "-NSDocumentRevisionsDebugMode", "YES", "--app-key", "key-1"))

        assertEquals(LaunchOptions(serverUrl = null, appKey = "key-1", autorun = false, nativeCrash = false), options)
    }

    @Test
    fun optionWithoutAValue_isIgnored() {
        assertEquals(LaunchOptions(serverUrl = null, appKey = null, autorun = false, nativeCrash = false), parseLaunchOptions(listOf("--server")))
    }
}
