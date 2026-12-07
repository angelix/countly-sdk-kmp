// Tests for what the store keeps in the push storage, which the platform's push code reads and writes before the SDK
// is initialized: the push consent, the action of a tapped notification and the messaging provider. Only a store
// built with the push storage, the default instance's, reads or writes it. Ported from the Countly Android SDK's
// CountlyStoreTests and MultiInstanceTests.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushStorageTests {
    private val push = InMemoryKeyValueStorage()
    private val store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog(), pushStorage = push)

    /** A store of an instance that is not the default one: it has no push storage. */
    private val storeWithoutPushStorage = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())

    private val nothingCached = arrayOf<String?>(null, null)

    @Test
    fun setGetConsentPush() {
        assertFalse(CountlyStore.getConsentPushNoInit(push))
        assertFalse(store.getConsentPush())

        store.setConsentPush(true)
        assertTrue(store.getConsentPush())
        assertTrue(CountlyStore.getConsentPushNoInit(push))

        store.setConsentPush(false)
        assertFalse(store.getConsentPush())
        assertFalse(CountlyStore.getConsentPushNoInit(push))
    }

    @Test
    fun setGetClearCachedPushData() {
        assertFalse(push.contains("PUSH_ACTION_ID"))
        assertFalse(push.contains("PUSH_ACTION_INDEX"))
        assertContentEquals(nothingCached, store.getCachedPushData())

        CountlyStore.cachePushData("asdf", "1234", push)
        assertContentEquals(arrayOf<String?>("asdf", "1234"), store.getCachedPushData())

        store.clearCachedPushData()
        assertContentEquals(nothingCached, store.getCachedPushData())
        assertFalse(push.contains("PUSH_ACTION_ID"))
        assertFalse(push.contains("PUSH_ACTION_INDEX"))
    }

    /** A value that is missing replaces the one cached before it, as the other value does. */
    @Test
    fun cachePushData_withAMissingValue_keepsOnlyTheOther() {
        CountlyStore.cachePushData("asdf", "1234", push)

        CountlyStore.cachePushData("qwer", null, push)
        assertContentEquals(arrayOf("qwer", null), store.getCachedPushData())

        CountlyStore.cachePushData(null, "5678", push)
        assertContentEquals(arrayOf(null, "5678"), store.getCachedPushData())
    }

    @Test
    fun setGetMessagingProvider() {
        assertEquals(0, CountlyStore.getMessagingProvider(push))

        CountlyStore.storeMessagingProvider(1234, push)
        assertEquals(1234, CountlyStore.getMessagingProvider(push))
    }

    @Test
    fun storeWithoutPushStorage_neitherReadsNorWritesIt() {
        store.setConsentPush(true)
        CountlyStore.cachePushData("msgIdA", "0", push)

        storeWithoutPushStorage.setConsentPush(false)
        assertTrue(store.getConsentPush(), "the push consent of the store that has the push storage stays")
        assertFalse(storeWithoutPushStorage.getConsentPush())

        assertContentEquals(nothingCached, storeWithoutPushStorage.getCachedPushData())
        storeWithoutPushStorage.clearCachedPushData()
        assertContentEquals(arrayOf<String?>("msgIdA", "0"), store.getCachedPushData())
    }

    @Test
    fun clear_removesThePushValues() {
        store.setConsentPush(true)
        CountlyStore.cachePushData("msgIdA", "0", push)
        CountlyStore.storeMessagingProvider(1, push)

        store.clear()

        assertFalse(CountlyStore.getConsentPushNoInit(push))
        assertContentEquals(nothingCached, store.getCachedPushData())
        assertEquals(0, CountlyStore.getMessagingProvider(push))
    }
}
