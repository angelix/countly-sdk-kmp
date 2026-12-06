// The main thread on iOS: the main dispatch queue's, where the iOS SDK calls the app's callbacks.
package ly.count.kmp.sdk

import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal actual fun runOnMainThread(block: () -> Unit) {
    if (NSThread.isMainThread) {
        block()
    } else {
        dispatch_async(dispatch_get_main_queue()) { block() }
    }
}
