// Tests for the Android parts of CountlyConfig: the constructors and setters that give the SDK the
// app's Context or its Application, and which of the two the SDK reaches the app through, and the activities
// excluded from automatic view tracking.
package ly.count.kmp.sdk

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CountlyConfigAndroidTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    /** A Context that is not the Application. */
    private val context: Context get() = ContextWrapper(application)

    @Test
    fun constructor() {
        val ctx = context
        val config = CountlyConfig(ctx, "Som345345", "fsdf7349374")

        assertSame(ctx, config.platformContext!!.context)
        assertSame(ctx, config.platformContext!!.explicitContext)
        assertNull(config.platformContext!!.application)
        assertEquals("Som345345", config.appKey)
        assertEquals("fsdf7349374", config.serverURL)
    }

    @Test
    fun applicationConstructorSetsContext() {
        val config = CountlyConfig(application, "Som345345", "fsdf7349374")

        assertSame(application, config.platformContext!!.context)
        assertNull(config.platformContext!!.explicitContext)
        assertSame(application, config.platformContext!!.application)
        assertEquals("Som345345", config.appKey)
        assertEquals("fsdf7349374", config.serverURL)
    }

    @Test
    fun withoutContextOrApplication_thereIsNoPlatformContext() {
        assertNull(CountlyConfig().platformContext)
        assertNull(CountlyConfig("key", "https://example.com").platformContext)
    }

    @Test
    fun settersChain() {
        val config = CountlyConfig()

        assertSame(config, config.setContext(context))
        assertSame(config, config.setApplication(application))
    }

    /** An explicitly given Context is the one used, whichever of the two is set first. */
    @Test
    fun explicitContext_isUsedOverTheApplication_inEitherOrder() {
        val ctx = context
        val contextFirst = CountlyConfig().setContext(ctx).setApplication(application)
        val applicationFirst = CountlyConfig().setApplication(application).setContext(ctx)

        for (config in listOf(contextFirst, applicationFirst)) {
            assertSame(ctx, config.platformContext!!.context)
            assertSame(ctx, config.platformContext!!.explicitContext)
            assertSame(application, config.platformContext!!.application)
        }
    }

    /** Without an explicit Context, the last Application given is the Context too. */
    @Test
    fun laterApplication_replacesTheEarlierOne() {
        val earlier = Application()
        val config = CountlyConfig().setApplication(earlier).setApplication(application)

        assertSame(application, config.platformContext!!.context)
        assertSame(application, config.platformContext!!.application)
    }

    @Test
    fun laterContext_replacesTheEarlierOne() {
        val earlier = context
        val later = context
        val config = CountlyConfig().setContext(earlier).setApplication(application).setContext(later)

        assertSame(later, config.platformContext!!.context)
        assertSame(application, config.platformContext!!.application)
    }

    /** The activities excluded from automatic view tracking are kept by their class names. */
    @Test
    fun automaticViewTrackingExclusions_areKeptByName() {
        val config = CountlyConfig()

        assertSame(config, config.setAutomaticViewTrackingExclusions(arrayOf(Activity2::class.java, Activity3::class.java)))

        assertContentEquals(arrayOf(Activity2::class.java.name, Activity3::class.java.name), config.automaticViewTrackingExceptions)
        config.setAutomaticViewTrackingExclusions(null)
        assertNull(config.automaticViewTrackingExceptions)
    }

    @Test
    fun autoTrackingExceptionNull() {
        val config = CountlyConfig()

        val error = assertFailsWith<IllegalArgumentException> { config.setAutomaticViewTrackingExclusions(arrayOf<Class<*>?>(null)) }
        assertEquals("setAutomaticViewTrackingExclusions(...) does not accept 'null' activities", error.message)
    }
}
