// The SDK name reported to the Countly server from the JVM platform, the operating system its views carry as their
// platform, and the platform its feedback and rating widgets name, as the Java SDK names it.
package ly.count.kmp.sdk

internal actual val SDK_NAME: String = "kmp-native-jvm"

internal actual val PLATFORM_NAME: String = System.getProperty("os.name")

internal actual val WIDGET_PLATFORM: String = "desktop"
