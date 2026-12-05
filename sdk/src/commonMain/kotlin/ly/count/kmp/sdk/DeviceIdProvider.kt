// The device ID as the SDK's internals read it.
package ly.count.kmp.sdk

/** Gives the device ID the SDK currently uses. */
internal interface DeviceIdProvider {
    fun getDeviceId(): String

    fun getDeviceIdInstance(): DeviceId

    fun isTemporaryIdEnabled(): Boolean
}
