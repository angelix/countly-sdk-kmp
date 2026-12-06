// Where the SDK calls the app's callbacks: on the main thread on Android and iOS, as the Android and iOS SDKs do, so a
// callback can touch the app's views; on the JVM, which has no main thread, on the SDK's thread. Callbacks of the
// SDK's own suspend functions only resume a coroutine, which continues on its own dispatcher, and run where they are;
// that of a remote config download runs after the global download callbacks, on the main thread when there are any.
package ly.count.kmp.sdk

/** Runs [block] on the main thread: at once when this is the main thread, later otherwise. Where there is none, at once. */
internal expect fun runOnMainThread(block: () -> Unit)

/** A callback of one of the SDK's suspend functions: it resumes a coroutine, so it runs on whichever thread calls it. */
internal interface ResumesACoroutine
