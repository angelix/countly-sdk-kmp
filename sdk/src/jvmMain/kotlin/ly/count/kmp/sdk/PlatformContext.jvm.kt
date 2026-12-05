// On the JVM the SDK keeps its state in files under a directory the app chooses.
package ly.count.kmp.sdk

internal actual class PlatformContext(val storageDirectory: String)
