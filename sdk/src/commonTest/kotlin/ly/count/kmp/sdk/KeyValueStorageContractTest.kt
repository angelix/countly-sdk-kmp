// The behavior every key-value storage must have. Each storage's test class extends this one and
// says how to create a storage for a namespace.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

abstract class KeyValueStorageContractTest {
    /** A storage for [namespace]. Storages for different namespaces share no values. */
    internal abstract fun create(namespace: String): KeyValueStorage

    @Test
    fun getMissingIsNull() {
        assertNull(create("ns").getString("missing"))
    }

    @Test
    fun putThenGet() {
        val storage = create("ns")
        storage.putString("k", "v")
        assertEquals("v", storage.getString("k"))
    }

    @Test
    fun putOverwrites() {
        val storage = create("ns")
        storage.putString("k", "first")
        storage.putString("k", "second")
        assertEquals("second", storage.getString("k"))
    }

    @Test
    fun keepsAnyText() {
        val storage = create("ns")
        val text = "quote \" backslash \\ newline \n tab \t emoji 😀 null \u0000 end"
        storage.putString("k", text)
        storage.putString("", "empty key")
        assertEquals(text, storage.getString("k"))
        assertEquals("empty key", storage.getString(""))
    }

    @Test
    fun removeDeletes() {
        val storage = create("ns")
        storage.putString("k", "v")
        storage.putString("other", "o")
        storage.remove("k")
        assertNull(storage.getString("k"))
        assertEquals("o", storage.getString("other"))
        storage.remove("never there")
    }

    @Test
    fun clearEmpties() {
        val storage = create("ns")
        storage.putString("a", "1")
        storage.putString("b", "2")
        storage.clear()
        assertNull(storage.getString("a"))
        assertNull(storage.getString("b"))
        assertFalse(storage.contains("a"))
    }

    @Test
    fun containsReflectsWrites() {
        val storage = create("ns")
        assertFalse(storage.contains("k"))
        storage.putString("k", "")
        assertTrue(storage.contains("k"))
        storage.remove("k")
        assertFalse(storage.contains("k"))
    }

    @Test
    fun namespacesAreIsolated() {
        val a = create("a")
        val b = create("b")
        a.putString("k", "from a")
        b.putString("only b", "x")
        assertNull(b.getString("k"))
        assertFalse(a.contains("only b"))
        b.clear()
        assertEquals("from a", a.getString("k"))
    }

    @Test
    fun flushKeepsValues() {
        val storage = create("ns")
        storage.putString("k", "v")
        assertTrue(storage.flush(), "a flush that wrote says so")
        assertTrue(storage.flush(), "and so does one with nothing left to write")
        assertEquals("v", storage.getString("k"))
    }
}
