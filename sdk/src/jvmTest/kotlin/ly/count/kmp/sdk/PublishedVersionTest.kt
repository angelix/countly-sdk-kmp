// Tests the versions the build publishes the SDK as: the release is the version the SDK reports to the server, and any
// other build is a snapshot of the patch version that follows it. The build hands both versions to the JVM tests as
// system properties.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class PublishedVersionTest {
    @Test
    fun theSdkReportsTheVersionItIsReleasedAs() = assertEquals(System.getProperty("countly.sdkVersion"), SDK_VERSION)

    @Test
    fun aSnapshotIsOfThePatchVersionThatFollows() =
        assertEquals("0.3.1-SNAPSHOT", System.getProperty("countly.snapshotVersion"))
}
