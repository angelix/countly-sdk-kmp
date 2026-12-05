// The thread flag on the JVM and Android, kept in a ThreadLocal.
package ly.count.kmp.sdk

internal actual class ThreadFlag actual constructor() {
    private val value = ThreadLocal<Boolean>()

    actual fun get(): Boolean = value.get() == true

    actual fun set(value: Boolean) {
        if (value) {
            this.value.set(true)
        } else {
            //removed rather than set to false, so a pooled thread keeps nothing of this flag
            this.value.remove()
        }
    }
}
