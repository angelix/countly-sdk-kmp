// The repository's root directory, for the JVM tests that read the project's own files: the documentation and the
// API dump.
package ly.count.kmp.sdk

import java.io.File

/** The first directory up from the working directory that holds the Gradle settings. */
internal val repositoryRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
    .first { File(it, "settings.gradle.kts").isFile }
