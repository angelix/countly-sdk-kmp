// The IDs of the current and previous views, which events carry.
package ly.count.kmp.sdk

/** Gives the IDs of the current and the previous view. */
internal interface ViewIdProvider {
    fun getCurrentViewId(): String

    fun getPreviousViewId(): String
}
