// Turns the sample's segmentation field ("plan=pro, items=3") into the map the SDK's events, views
// and traces take, with numbers kept as numbers.
package ly.count.kmp.sample

/**
 * Parses comma-separated `key=value` pieces. A whole-number value becomes an [Int], a decimal a
 * [Double], anything else stays a [String]; a piece with no `=` or an empty key is skipped.
 */
fun parseSegmentation(text: String): Map<String, Any> = text.split(",")
    .mapNotNull { piece ->
        val separator = piece.indexOf('=')
        if (separator < 0) return@mapNotNull null
        val key = piece.substring(0, separator).trim()
        if (key.isEmpty()) return@mapNotNull null
        val value = piece.substring(separator + 1).trim()
        key to (value.toIntOrNull() ?: value.toDoubleOrNull() ?: value)
    }
    .toMap()
