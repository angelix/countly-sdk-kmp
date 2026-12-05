// Tests how the screen size for the resolution metric is read from the app's Context on each API
// level, without reading WindowManager from a non-visual context where StrictMode reports it.
package ly.count.kmp.sdk

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.StrictMode
import android.os.strictmode.Violation
import android.util.DisplayMetrics
import android.view.Display
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

// SDK 35 is the newest Android level Robolectric runs on the JDK 17 toolchain; 36 and up need Java 21.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UtilsDeviceTests {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun defaultDisplayRealSize(): String {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return "${metrics.widthPixels}x${metrics.heightPixels}"
    }

    /**
     * Without an Activity, the metrics are the default display's real size, and nothing reads
     * WindowManager from the Application context.
     */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun getDisplayMetrics_withoutActivity_reportsDisplayWithoutIncorrectContextUse() {
        val violations = CopyOnWriteArrayList<Violation>()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectIncorrectContextUse().penaltyListener(Runnable::run) { violations += it }.build())
        try {
            val metrics = UtilsDevice.getDisplayMetrics(context)

            assertEquals("1233x2673", "${metrics.widthPixels}x${metrics.heightPixels}")
            assertEquals(defaultDisplayRealSize(), "${metrics.widthPixels}x${metrics.heightPixels}")
            assertEquals(emptyList(), violations.map { it.toString() })

            // reading WindowManager from the Application context is what StrictMode reports
            context.getSystemService(Context.WINDOW_SERVICE)
            assertEquals(1, violations.size)
        } finally {
            StrictMode.setVmPolicy(StrictMode.VmPolicy.LAX)
        }
    }

    /** Before API 30 there is no such check, so the context's WindowManager gives the display's real size. */
    @Test
    @Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
    fun getDisplayMetrics_beforeApi30_readsTheContextsWindowManager() {
        val metrics = UtilsDevice.getDisplayMetrics(context)

        assertEquals("1233x2673", "${metrics.widthPixels}x${metrics.heightPixels}")
    }

    /** When no display can be resolved, the context's resource metrics are returned. */
    @Test
    fun getDisplayMetrics_withoutDisplay_fallsBackToResourceMetrics() {
        context.resources.displayMetrics.apply {
            widthPixels = 111
            heightPixels = 222
            density = 1.5f
        }
        val noDisplay = AlteredContext(context, missingServices = setOf(Context.DISPLAY_SERVICE))

        val metrics = UtilsDevice.getDisplayMetrics(noDisplay)

        assertEquals(111, metrics.widthPixels)
        assertEquals(222, metrics.heightPixels)
        assertEquals(1.5f, metrics.density)
    }
}
