// Tests the versions the build publishes the SDK as: the SDK reports to the server the version it is published as, a
// release or a snapshot, and any build other than a release is a snapshot of the patch version that follows the SDK's
// version. The build hands both versions to the JVM tests as system properties.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class PublishedVersionTest {
    @Test
    fun theSdkReportsTheVersionItIsPublishedAs() =
        assertEquals(System.getProperty("countly.publishedVersion"), SDK_VERSION)

    @Test
    fun aSnapshotIsOfThePatchVersionThatFollows() =
        assertEquals("0.3.1-SNAPSHOT", System.getProperty("countly.snapshotVersion"))
}
