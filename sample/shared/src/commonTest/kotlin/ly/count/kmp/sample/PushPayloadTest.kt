// Tests for the push section's message field: its lines become the data map a push provider hands an app, which
// the SDK decodes as a message of the Countly server.
package ly.count.kmp.sample

import kotlin.test.Test
import kotlin.test.assertEquals

class PushPayloadTest {
    @Test
    fun parsesOneKeyPerLine() {
        assertEquals(
            mapOf("c.i" to "message-1", "title" to "Hello", "message" to "A message, with a comma"),
            parsePushPayload("c.i=message-1\ntitle=Hello\n message = A message, with a comma "),
        )
    }

    @Test
    fun ignoresBlankLinesAndLinesWithoutAKey() {
        assertEquals(mapOf("a" to "b"), parsePushPayload("\n   \nno key here\n=value\na=b\n"))
        assertEquals(emptyMap(), parsePushPayload(""))
    }

    @Test
    fun keepsEqualsSignsInTheValue() {
        assertEquals(mapOf("c.l" to "https://example.com/?a=b&c=d"), parsePushPayload("c.l=https://example.com/?a=b&c=d"))
    }

    @Test
    fun keepsAKeyWithoutAValue() {
        assertEquals(mapOf("message" to ""), parsePushPayload("message="))
    }
}
