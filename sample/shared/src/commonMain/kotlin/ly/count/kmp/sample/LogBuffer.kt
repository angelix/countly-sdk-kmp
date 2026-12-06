// The lines behind the sample's activity panel: the SDK's log messages in the order they came,
// capped so a long session does not grow the panel without bound.
package ly.count.kmp.sample

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ly.count.kmp.sdk.LogMessage

/** Keeps the latest [capacity] log messages, oldest first, dropping the oldest when full. */
class LogBuffer(private val capacity: Int) {
    private val state = MutableStateFlow<List<LogMessage>>(emptyList())

    /** The kept messages, oldest first. */
    val lines: StateFlow<List<LogMessage>> = state.asStateFlow()

    /** Adds [message] after the others, dropping the oldest past the capacity. */
    fun append(message: LogMessage) {
        state.update { current -> (current + message).takeLast(capacity) }
    }
}
