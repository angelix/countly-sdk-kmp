// A check for a value received in the server's SDK behavior settings.
package ly.count.kmp.sdk

/** Decides whether a value from the server's SDK behavior settings may be used. */
internal fun interface ConfigurationValueValidator<T> {
    fun validate(value: T): Boolean
}
