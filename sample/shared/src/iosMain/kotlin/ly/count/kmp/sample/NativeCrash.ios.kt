// The iOS sample's native crash: a write to memory the app does not own, which the system answers with a signal that
// ends the process, and which the SDK reports.
@file:OptIn(ExperimentalForeignApi::class)

package ly.count.kmp.sample

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.pointed
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.value

internal actual val nativeCrash: (() -> Unit)? = { 0x10L.toCPointer<IntVar>()!!.pointed.value = 1 }
