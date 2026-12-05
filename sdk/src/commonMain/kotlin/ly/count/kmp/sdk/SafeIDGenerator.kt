// The interface for supplying the IDs the SDK attaches to events and views.
package ly.count.kmp.sdk

/** Generates unique ID values, for example for events and views. */
public fun interface SafeIDGenerator {
    /** Returns a new ID value. */
    public fun GenerateValue(): String
}
