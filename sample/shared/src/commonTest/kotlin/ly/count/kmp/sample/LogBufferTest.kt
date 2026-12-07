// Tests for the log buffer behind the sample's activity panel: it keeps the SDK's lines in the order
// they came and drops the oldest past its capacity.
package ly.count.kmp.sample

import ly.count.kmp.sdk.LogMessage
import ly.count.kmp.sdk.ModuleLog
import kotlin.test.Test
import kotlin.test.assertEquals

class LogBufferTest {
    private fun line(text: String) = LogMessage(ModuleLog.LogLevel.Debug, text)

    @Test
    fun startsEmpty() {
        assertEquals(emptyList(), LogBuffer(3).lines.value)
    }

    @Test
    fun keepsMessagesInOrder() {
        val buffer = LogBuffer(3)

        buffer.append(line("a"))
        buffer.append(line("b"))
        buffer.append(line("c"))

        assertEquals(listOf(line("a"), line("b"), line("c")), buffer.lines.value)
    }

    @Test
    fun dropsTheOldestPastCapacity() {
        val buffer = LogBuffer(2)

        buffer.append(line("a"))
        buffer.append(line("b"))
        buffer.append(line("c"))

        assertEquals(listOf(line("b"), line("c")), buffer.lines.value)
    }
}
