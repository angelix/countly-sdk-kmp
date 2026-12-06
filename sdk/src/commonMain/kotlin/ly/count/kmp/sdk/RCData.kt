// A remote config value as the SDK hands it out: the value of a key and whether it was downloaded for the current
// user.
package ly.count.kmp.sdk

/**
 * A remote config value.
 *
 * @property value the value of the key: a String, Int, Long, Double or Boolean, a kotlinx `JsonObject` or
 * `JsonArray`, `JsonNull` when the server sent null for the key, or null when there is no value for the key
 * @property isCurrentUsersData true when the value was downloaded for the current device ID; false when it was
 * downloaded for an earlier one and kept, as value caching keeps the values over a device ID change
 */
public class RCData(public var value: Any?, public var isCurrentUsersData: Boolean)
