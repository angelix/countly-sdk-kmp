// Tests that the SDK name sent with every request names the Android platform, that the views name it as their
// segment, and that the feedback and rating widgets name it as the Android SDK does.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class SdkIdentityAndroidTest {
    @Test
    fun sdkNameNamesPlatform() = assertEquals("kmp-native-android", SDK_NAME)

    @Test
    fun platformNameIsTheViewSegment() = assertEquals("Android", PLATFORM_NAME)

    @Test
    fun widgetPlatformNamesThePlatform() = assertEquals("android", WIDGET_PLATFORM)
}
