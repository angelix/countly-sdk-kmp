// The crash in native code the sample can end with, so the SDK's reporting of native crashes can be tried. Each
// platform has its own: the Android app crashes in Countly's native library, the iOS app writes to memory it does not
// own, and the desktop app has none.
package ly.count.kmp.sample

/** Ends the app with a crash in native code; null where the sample has no such code to crash in. */
internal expect val nativeCrash: (() -> Unit)?
