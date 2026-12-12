// A stand-in for the class of Countly's sdk-native library in the host tests. The SDK has no dependency on that
// library: it only reads the dumps the library writes. `initNative` is there for the documentation's sample, which
// starts the library's crash catcher.
package ly.count.android.sdknative

import android.content.Context

object CountlyNative {
    fun initNative(context: Context): Boolean = true
}
