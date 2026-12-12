// Tests that the documentation stays true to the SDK: every Kotlin block in README.md and in the guides under docs/
// appears, whitespace-normalised, in a ReadmeSamples file, which the test compilations build for their platforms,
// every Swift block of the Swift API's guide appears in the samples file that the Swift tests' package builds, and
// every relative link in those documents names a file that exists.
package ly.count.kmp.sdk

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocumentationSnippetsTest {
    /** The repository's root: the first directory up from the working directory that holds the Gradle settings. */
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    /** README.md and the guides in docs/; the directories under docs/ hold no guides. */
    private val documents: List<File> = listOf(File(root, "README.md")) +
        File(root, "docs").listFiles { file -> file.isFile && file.extension == "md" }.orEmpty().sortedBy { it.name }

    /** The text of every sample file, in any test source set: commonTest's and each platform's. */
    private val samples: String = File(root, "sdk/src").walk()
        .filter { it.isFile && it.name.startsWith("ReadmeSamples") && it.extension == "kt" }
        .joinToString("\n") { it.readText() }

    /** Each Kotlin block of the documentation is compiled: it appears in a sample file. */
    @Test
    fun everyKotlinBlockIsACompiledSample() {
        val blocks = documents.flatMap { document -> codeBlocks(document.readText(), "kotlin").map { document.name to it } }
        assertTrue(blocks.isNotEmpty(), "the documentation shows Kotlin samples")

        val normalisedSamples = normalise(samples)
        val missing = blocks.filter { (_, block) -> normalise(block) !in normalisedSamples }
        assertEquals(emptyList(), missing.map { (name, block) -> "$name: ${block.lineSequence().first()}" }, "Kotlin blocks that no ReadmeSamples file holds")
    }

    /** Each Swift block of the Swift API's guide is compiled: it appears in the samples file of the Swift tests' package. */
    @Test
    fun everySwiftBlockOfTheSwiftGuideIsACompiledSample() {
        val blocks = codeBlocks(File(root, "docs/swift-api.md").readText(), "swift")
        assertTrue(blocks.isNotEmpty(), "the guide shows Swift samples")

        val normalisedSamples = normalise(File(root, "swift-package/SwiftTests/Sources/GuideSamples/GuideSamples.swift").readText())
        val missing = blocks.filter { normalise(it) !in normalisedSamples }
        assertEquals(emptyList(), missing.map { it.lineSequence().first() }, "Swift blocks that GuideSamples.swift does not hold")
    }

    /** Each link of the documentation to a file of the repository names one that exists. */
    @Test
    fun everyRelativeLinkNamesAnExistingFile() {
        val broken = documents.flatMap { document ->
            relativeLinks(document.readText()).filterNot { File(document.parentFile, it).exists() }.map { "${document.name}: $it" }
        }
        assertEquals(emptyList(), broken)
    }

    /** The contents of the fenced blocks of [markdown] that are marked as [language]. */
    private fun codeBlocks(markdown: String, language: String): List<String> =
        Regex("^```$language\\n(.*?)^```", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
            .findAll(markdown).map { it.groupValues[1] }.toList()

    /** The targets of the links of [markdown] that have no scheme, without their fragment; same-page anchors are left out. */
    private fun relativeLinks(markdown: String): List<String> =
        Regex("\\]\\(([^)\\s]+)\\)").findAll(markdown)
            .map { it.groupValues[1].substringBefore('#') }
            .filter { it.isNotEmpty() && !Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(it) }
            .toList()

    /** [text] with each run of whitespace made one space, so indentation and line breaks do not matter. */
    private fun normalise(text: String): String = text.trim().replace(Regex("\\s+"), " ")
}
