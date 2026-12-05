// Tests that ConfigSdkInternalLimits.copyFrom copies every limit, found by walking the class's
// fields with Java reflection, which only Android and the JVM offer.
package ly.count.kmp.sdk

import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.fail

class ConfigSdkInternalLimitsFieldsTests {
    /**
     * Every Countly instance keeps its own limits, copied from the developer's config at init, because
     * the server behaviour settings resolve them per instance. That copy is hand-written, so this test
     * walks the declared fields and fails when one of them is not copied - which is what would otherwise
     * happen silently the next time someone adds a limit, leaving the new limit shared through the
     * config again.
     */
    @Test
    fun copyFrom_copiesEveryDeclaredField() {
        val source = ConfigSdkInternalLimits()
        val target = ConfigSdkInternalLimits()
        val copied = mutableListOf<java.lang.reflect.Field>()
        var distinctValue = 11
        for (field in ConfigSdkInternalLimits::class.java.declaredFields) {
            if (field.isSynthetic || Modifier.isStatic(field.modifiers)) continue
            field.isAccessible = true
            val type = field.type
            if (type == Int::class.javaObjectType || type == Int::class.javaPrimitiveType) {
                // a value distinct from both the default and every other field, so a copy that assigns
                // the wrong field is caught as well as one that assigns nothing
                field.set(source, distinctValue)
                distinctValue += 7
                copied += field
            } else {
                fail("ConfigSdkInternalLimits.${field.name} has unhandled type $type. Extend copyFrom() and this test to cover it.")
            }
        }
        assertFalse(copied.isEmpty(), "no fields found - this test would prove nothing")

        target.copyFrom(source)

        for (field in copied) {
            assertEquals(
                field.get(source),
                field.get(target),
                "copyFrom() did not copy '${field.name}'. Add it to ConfigSdkInternalLimits.copyFrom(), otherwise instances share that limit.",
            )
        }
    }
}
