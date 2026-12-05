// The state of an SDK instance that its request queue reads and updates: the SDK name and version its
// requests carry, which an app can change on its instance, whether the instance is initialized, and
// whether its session start was queued.
package ly.count.kmp.sdk

/** What the request queue reads from, and reports to, the SDK instance it belongs to. */
internal interface InstanceStateProvider {
    /** The SDK name requests carry as "sdk_name". */
    fun getSdkName(): String

    /** The SDK version requests carry as "sdk_version". */
    fun getSdkVersion(): String

    fun isInitialized(): Boolean

    /** Records that the instance's begin_session request was queued. */
    fun setBeginSessionSent()
}
