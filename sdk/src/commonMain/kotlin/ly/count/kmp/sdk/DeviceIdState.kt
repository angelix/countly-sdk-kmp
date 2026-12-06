// The device ID the SDK uses and its type, as one value that a flow can carry.
package ly.count.kmp.sdk

/**
 * The device ID the SDK uses, and its type.
 *
 * @property id the device ID
 * @property type where the device ID comes from: the app, the SDK, or temporary device ID mode
 */
public data class DeviceIdState(val id: String, val type: DeviceIdType)
