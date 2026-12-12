// Tests that the version the SDK reports to the server is the version the build publishes it as. The build hands its
// version to the JVM tests as a system property.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class PublishedVersionTest {
    @Test
    fun theSdkReportsTheVersionItIsPublishedAs() = assertEquals(System.getProperty("countly.sdkVersion"), SDK_VERSION)
}
