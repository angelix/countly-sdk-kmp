// The Android sample's native crash: the test crash of Countly's native library, whose crash catcher, set up by the
// app at its start, writes the dump the SDK reports at its next start.
package ly.count.kmp.sample

import ly.count.android.sdknative.CountlyNative

internal actual val nativeCrash: (() -> Unit)? = { CountlyNative.crash() }
