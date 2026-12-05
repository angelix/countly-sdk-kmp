// The device ID the SDK uses and its type, as one value that a flow can carry.
package ly.count.kmp.sdk

/** The device ID [id] the SDK uses, and its [type]. */
public data class DeviceIdState(val id: String, val type: DeviceIdType)
