// Reads the screen size for the resolution metric from the Context the SDK is given, the app's:
// the default display's real size, without the display cutout where Android reports one.
package ly.count.kmp.sdk

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager

internal object UtilsDevice {
    /**
     * Returns the screen metrics used for the resolution metric. Reads them through the
     * WindowManager that [obtainWindowManager] resolves, and through DisplayManager when it
     * resolves none.
     *
     * @param context context the metrics are requested with, usually the Application context
     * @return the resolved metrics
     */
    fun getDisplayMetrics(context: Context): DisplayMetrics {
        val wm = obtainWindowManager(context)
        val metrics = DisplayMetrics()

        if (wm == null) {
            applyDisplayMetrics(context, metrics)
        } else {
            applyDefaultDisplayRealMetrics(wm, metrics)
        }
        return metrics
    }

    /**
     * Resolves the WindowManager of [context]. From API 30, StrictMode reports reading
     * WindowManager from a non-visual context such as the Application, so null is returned there.
     * Older versions have no such check, so the given context is used there.
     *
     * @return the WindowManager to read metrics from, or null on API 30+
     */
    fun obtainWindowManager(context: Context): WindowManager? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) context.getSystemService(Context.WINDOW_SERVICE) as WindowManager? else null

    /**
     * Fills the metrics with the default display's real size, read through DisplayManager, which
     * is not a visual service and can be used from the Application context. The display cutout's
     * safe insets are subtracted. Falls back to the context's resource metrics when the display
     * can not be resolved.
     *
     * @param context context to resolve DisplayManager and resources from
     * @param outMetrics metrics to fill
     */
    @Suppress("DEPRECATION")
    fun applyDisplayMetrics(context: Context, outMetrics: DisplayMetrics) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager?
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display == null) {
            outMetrics.setTo(context.resources.displayMetrics)
            return
        }
        display.getRealMetrics(outMetrics)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val displayCutout = display.cutout
            if (displayCutout != null) {
                outMetrics.widthPixels -= displayCutout.safeInsetLeft + displayCutout.safeInsetRight
                outMetrics.heightPixels -= displayCutout.safeInsetTop + displayCutout.safeInsetBottom
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyDefaultDisplayRealMetrics(wm: WindowManager, outMetrics: DisplayMetrics) {
        wm.defaultDisplay.getRealMetrics(outMetrics)
    }
}
