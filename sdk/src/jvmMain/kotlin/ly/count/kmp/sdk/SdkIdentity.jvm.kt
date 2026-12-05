// The SDK name reported to the Countly server from the JVM platform, and the operating system its views carry as
// their platform.
package ly.count.kmp.sdk

internal actual val SDK_NAME: String = "kmp-native-jvm"

internal actual val PLATFORM_NAME: String = System.getProperty("os.name")
