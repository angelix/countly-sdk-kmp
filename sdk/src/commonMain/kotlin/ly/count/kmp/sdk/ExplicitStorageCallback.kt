// The callback that tells the caller of an explicit storage write whether anything was written.
package ly.count.kmp.sdk

/** Called when a write of the explicit storage cache finishes. */
public fun interface ExplicitStorageCallback {
    /** [writeWasPerformed] is true when the cache held changes that were written to storage. */
    public fun WriteToStorageFinished(writeWasPerformed: Boolean)
}
