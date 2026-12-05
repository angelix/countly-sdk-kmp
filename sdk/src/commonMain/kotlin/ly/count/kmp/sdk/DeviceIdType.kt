// The kinds of device ID the SDK uses: one the developer supplied, one the SDK generated, or the
// temporary ID that holds requests back until a real ID is set.
package ly.count.kmp.sdk

/**
 * Enum used throughout Countly which controls what kind of ID Countly should use.
 */
public enum class DeviceIdType {
    /** Custom value provided by the developer. */
    DEVELOPER_SUPPLIED,

    /** ID the SDK generated. */
    OPEN_UDID,

    /** Temporary device ID mode. */
    TEMPORARY_ID,
}
