// Tells the SDK when the desktop app comes to and leaves the foreground, as the window gains and loses
// focus, keeping each start matched by one stop so the SDK's count of visible windows stays right.
package ly.count.kmp.sample.desktop

/** Reports foreground changes through [onStart] and [onStop], once per change. */
class ForegroundReporter(private val onStart: () -> Unit, private val onStop: () -> Unit) {
    private var started = false

    /** Reports [foreground] if it changed; a stopped SDK forgot the last start, so nothing is reported to it. */
    fun update(foreground: Boolean, sdkRunning: Boolean) {
        when {
            !sdkRunning -> started = false
            foreground && !started -> {
                onStart()
                started = true
            }
            !foreground && started -> {
                onStop()
                started = false
            }
        }
    }
}
