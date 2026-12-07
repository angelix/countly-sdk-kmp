// Turns the push section's message field into the data map a push provider hands an app, which the SDK decodes
// as a message of the Countly server.
package ly.count.kmp.sample

/**
 * Parses one `key=value` per line. The key ends at the first `=`, so a value keeps its own; both are trimmed. A blank
 * line, a line with no `=` and a line with an empty key are skipped.
 */
fun parsePushPayload(text: String): Map<String, String> = text.lines()
    .mapNotNull { line ->
        val separator = line.indexOf('=')
        if (separator < 0) return@mapNotNull null
        val key = line.substring(0, separator).trim()
        if (key.isEmpty()) return@mapNotNull null
        key to line.substring(separator + 1).trim()
    }
    .toMap()
