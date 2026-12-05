// The source of the device IDs the SDK generates itself.
package ly.count.kmp.sdk

import kotlin.uuid.Uuid

/** Generates a device ID when the developer supplied none. */
internal fun interface OpenUDIDProvider {
    fun getUUID(): String

    companion object {
        /** Generates a random UUID for each ID. */
        val random: OpenUDIDProvider = OpenUDIDProvider { Uuid.random().toString() }
    }
}
