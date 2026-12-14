// What a launch of the sample can carry: the server, app key and proxy to use, whether to start the SDK and run
// every action at once, whether to end with a native crash, and whether to show the tour of screens that the iOS
// app has for automatic view tracking. The desktop and iOS apps read them from their process arguments, the
// Android app from its launch intent; scripts use them to try each platform without touching the screen.
package ly.count.kmp.sample

/** The options of one launch; a null value keeps the saved setup's. */
data class LaunchOptions(
    val serverUrl: String?,
    val appKey: String?,
    val autorun: Boolean,
    val nativeCrash: Boolean,
    val viewTour: Boolean = false,
    val proxy: String? = null,
)

/**
 * Reads `--server <url>`, `--app-key <key>`, `--proxy <text>`, `--autorun`, `--native-crash` and `--view-tour`
 * from [arguments], ignoring everything else. An empty proxy text is read as it is: it means no proxy.
 */
fun parseLaunchOptions(arguments: List<String>): LaunchOptions {
    fun valueAfter(option: String): String? = arguments.indexOf(option)
        .takeIf { it >= 0 }
        ?.let { arguments.getOrNull(it + 1) }
        ?.takeUnless { it.startsWith("--") }
    return LaunchOptions(
        serverUrl = valueAfter("--server"),
        appKey = valueAfter("--app-key"),
        autorun = "--autorun" in arguments,
        nativeCrash = "--native-crash" in arguments,
        viewTour = "--view-tour" in arguments,
        proxy = valueAfter("--proxy"),
    )
}
