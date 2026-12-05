// Runs the key-value storage contract against the in-memory storage tests use.
package ly.count.kmp.sdk

class InMemoryKeyValueStorageTest : KeyValueStorageContractTest() {
    private val storages = mutableMapOf<String, KeyValueStorage>()

    override fun create(namespace: String): KeyValueStorage = storages.getOrPut(namespace) { InMemoryKeyValueStorage() }
}
