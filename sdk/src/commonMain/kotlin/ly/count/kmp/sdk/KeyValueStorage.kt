// The persistent store the SDK keeps its state in: string values under string keys, such as the
// request queue, the event queue and the device ID. Each platform provides its own: SharedPreferences
// on Android, NSUserDefaults on iOS, a properties file on the JVM.
package ly.count.kmp.sdk

internal interface KeyValueStorage {
    /** The value stored under [key], or null when there is none. */
    fun getString(key: String): String?

    /** Stores [value] under [key]. [getString] returns it at once; it reaches the disk in the background. */
    fun putString(key: String, value: String)

    /** Removes the value stored under [key], if there is one. */
    fun remove(key: String)

    /** True when a value is stored under [key]. */
    fun contains(key: String): Boolean

    /** Removes every value. */
    fun clear()

    /**
     * Returns once every change made so far is written to storage, where it outlives the process. False when a
     * write failed, so that storage does not hold them all.
     */
    fun flush(): Boolean

    /**
     * True while storage could not read the value stored under [key] yet: [getString] gives only what was put since,
     * which storage joins with the stored value once it can read it. False where storage reads its values at once.
     */
    fun holdsUnreadValue(key: String): Boolean = false
}
