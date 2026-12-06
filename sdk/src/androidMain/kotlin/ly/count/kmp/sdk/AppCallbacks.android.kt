// The main thread on Android: the main looper's thread, where the Android SDK calls the app's callbacks.
package ly.count.kmp.sdk

import android.os.Handler
import android.os.Looper

internal actual fun runOnMainThread(block: () -> Unit) {
    //the main looper is missing only where Android itself is, as in unit tests without a device
    val mainLooper = Looper.getMainLooper()
    if (mainLooper == null || Looper.myLooper() === mainLooper) {
        block()
    } else {
        Handler(mainLooper).post(block)
    }
}
