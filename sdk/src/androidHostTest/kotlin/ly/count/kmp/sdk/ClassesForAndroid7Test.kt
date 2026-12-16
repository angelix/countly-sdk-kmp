// Tests that the classes the SDK is built of for Android name no class of java.time, which Android has from 8.0
// (API 26) on, and none of kotlinx-datetime, which is built on java.time there: an app runs the SDK on Android 7
// without core library desugaring.
package ly.count.kmp.sdk

import java.io.File
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClassesForAndroid7Test {
    /** The compiled classes of the SDK that this test runs against, by name, from their directory or archive. */
    private fun sdkClasses(): Map<String, ByteArray> {
        val location = File(Countly::class.java.protectionDomain!!.codeSource.location.toURI())
        return if (location.isDirectory) {
            location.walk().filter { it.isFile && it.extension == "class" }.associate { it.relativeTo(location).path to it.readBytes() }
        } else {
            ZipFile(location).use { archive ->
                archive.entries().asSequence().filter { it.name.endsWith(".class") }.associate { it.name to archive.getInputStream(it).readBytes() }
            }
        }
    }

    @Test
    fun sdkClasses_nameNoClassOfJavaTimeOrOfKotlinxDatetime() {
        val classes = sdkClasses()
        assertTrue(classes.size > 100, "the SDK's classes were found: ${classes.size}")
        assertTrue(classes.keys.any { "TimeZones" in it }, "the classes hold the SDK's time zone code")

        val naming = classes.filterValues { bytes ->
            val text = bytes.toString(Charsets.ISO_8859_1)
            "java/time/" in text || "kotlinx/datetime/" in text
        }

        assertEquals(emptyList(), naming.keys.sorted())
    }
}
