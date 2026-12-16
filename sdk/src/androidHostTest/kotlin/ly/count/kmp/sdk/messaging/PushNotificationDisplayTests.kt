// Tests for showing a push message as a notification, under Robolectric with its native graphics, so that the
// pictures are real bitmaps: what the notification carries, the collapse key, the large icon and the picture within
// their limits of time, size and attempts, the consent a notification needs, and the intent its tap starts. The
// notifications are read from the notification manager, the pictures come from a local server, and time passes for
// the main thread's tasks in step with the clock of the downloads. Ported from the Countly Android SDK's
// PushNotificationDisplayTests where they have a counterpart there.
package ly.count.kmp.sdk.messaging

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.TrafficStats
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.LogRecorder
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.messaging.PushTestSupport.application
import ly.count.kmp.sdk.messaging.PushTestSupport.pushActions
import ly.count.kmp.sdk.messaging.PushTestSupport.pushConfig
import ly.count.kmp.sdk.messaging.PushTestSupport.pushStore
import ly.count.kmp.sdk.runCountlyTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.CookieHandler
import java.net.InetAddress
import java.net.URI
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PushNotificationDisplayTests {
    private val manager: NotificationManager get() = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val server = MockWebServer()
    private val cookieHandler: CookieHandler? = CookieHandler.getDefault()
    private val defaultSslSocketFactory = HttpsURLConnection.getDefaultSSLSocketFactory()

    @BeforeTest
    fun setUp() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Android has notification channels from 8.0 on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CountlyPush.CHANNEL_ID, "Countly test", NotificationManager.IMPORTANCE_DEFAULT))
        }
        server.start()
    }

    @AfterTest
    fun tearDown() {
        server.close()
        CookieHandler.setDefault(cookieHandler)
        HttpsURLConnection.setDefaultSSLSocketFactory(defaultSslSocketFactory)
        PushTestSupport.resetPush()
    }

    /** Shows the message as a notification with an intent of the app to start, in [context]. */
    private fun display(data: Map<String, String>, context: Context = application) {
        val tapIntent = Intent(application, AppActivity::class.java)
        assertEquals(true, CountlyPush.displayNotification(context, CountlyPush.decodeMessage(data), android.R.drawable.ic_dialog_info, tapIntent))
    }

    private fun message(id: String, title: String, collapseKey: String? = null): MutableMap<String, String> {
        val data = mutableMapOf("c.i" to id, "title" to title, "message" to "body of $title")
        if (collapseKey != null) {
            data["c.ck"] = collapseKey
        }
        return data
    }

    /** A solid PNG of [width] by [height]. */
    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        return bytes.toByteArray()
    }

    private fun pngResponse(width: Int, height: Int): MockResponse.Builder =
        MockResponse.Builder().code(200).setHeader("Content-Type", "image/png").body(Buffer().write(png(width, height)))

    /** The answer that sends a download on to [location]. */
    private fun redirectTo(location: String): MockResponse = MockResponse.Builder().code(302).setHeader("Location", location).build()

    /** A started https server on [host] with a certificate that [root] signed, for the test to close. */
    private fun tlsServer(root: HeldCertificate, host: String): MockWebServer {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName(host).signedBy(root).build()
        val tlsServer = MockWebServer()
        tlsServer.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        tlsServer.start(InetAddress.getByName(host), 0)
        return tlsServer
    }

    /** Lets [millis] pass for the downloads, and for the clock and the tasks of the main thread in step with them. */
    private fun pass(millis: Long) {
        var passed = 0L
        while (passed < millis) {
            Thread.sleep(STEP_MS)
            shadowOf(Looper.getMainLooper()).idleFor(STEP_MS, TimeUnit.MILLISECONDS)
            passed += STEP_MS
        }
    }

    private fun activeNotifications(): List<StatusBarNotification> = manager.activeNotifications.toList()

    /** The notifications shown once there are [count] of them, waiting for them as long as [WAIT_MS]. */
    private fun waitForNotifications(count: Int): List<StatusBarNotification> {
        var waited = 0L
        while (activeNotifications().size < count && waited < WAIT_MS) {
            pass(STEP_MS)
            waited += STEP_MS
        }
        val shown = activeNotifications()
        assertTrue(shown.size >= count, "expected $count notifications, got ${shown.size}")
        return shown
    }

    /**
     * The app, with resources of the system answering to the names of three of its own: a drawable that is a picture
     * named [TEST_ICON_RESOURCE], a mipmap that is a plain white named [TEST_DRAWN_ICON_RESOURCE], and under
     * [TEST_BROKEN_ICON_RESOURCE] a drawable that cannot be loaded as one. The drawable named
     * [TEST_BIG_ICON_RESOURCE] is a picture of 1024 by 512.
     */
    private fun appWithAnIconResource(): Context = object : ContextWrapper(application) {
        @Suppress("DEPRECATION")
        private val withTheIcon = object : Resources(application.assets, application.resources.displayMetrics, application.resources.configuration) {
            @Suppress("DiscouragedApi")
            override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = when {
                name == TEST_ICON_RESOURCE && defType == "drawable" -> android.R.drawable.ic_dialog_info
                name == TEST_DRAWN_ICON_RESOURCE && defType == "mipmap" -> android.R.color.white
                name == TEST_BROKEN_ICON_RESOURCE && defType == "drawable" -> android.R.string.ok
                name == TEST_BIG_ICON_RESOURCE && defType == "drawable" -> android.R.drawable.ic_dialog_alert
                else -> super.getIdentifier(name, defType, defPackage)
            }

            override fun getDrawable(id: Int, theme: Theme?): Drawable =
                if (id == android.R.drawable.ic_dialog_alert) BitmapDrawable(this, Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)) else super.getDrawable(id, theme)
        }

        override fun getResources(): Resources = withTheIcon
    }

    /** Without a collapse key every message keeps its own notification, as before. */
    @Test
    fun noCollapseKey_messagesStack() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first"))
        display(message("id-2", "second"))

        assertEquals(2, waitForNotifications(2).size)
    }

    /** A message with the same collapse key replaces the notification of the previous one. */
    @Test
    fun sameCollapseKey_replacesPreviousNotification() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first", "order-42"))
        waitForNotifications(1)
        display(message("id-2", "second", "order-42"))
        pass(100)

        val shown = activeNotifications()
        assertEquals(1, shown.size)
        assertEquals("second", shown[0].notification.extras.getString(Notification.EXTRA_TITLE))
    }

    /** Messages with different collapse keys do not replace each other. */
    @Test
    fun differentCollapseKeys_messagesStack() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first", "order-42"))
        display(message("id-2", "second", "order-43"))

        assertEquals(2, waitForNotifications(2).size)
    }

    /** A collapsed notification does not replace a regular one that is already shown. */
    @Test
    fun collapseKey_doesNotReplaceMessageWithoutKey() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first"))
        display(message("id-2", "second", "order-42"))

        assertEquals(2, waitForNotifications(2).size)
    }

    /** A large icon given as a resource name of the app is shown on the notification. */
    @Test
    fun largeIconResourceName_isShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val data = message("id-1", "first")
        data["c.li"] = TEST_ICON_RESOURCE

        display(data, appWithAnIconResource())

        assertNotNull(waitForNotifications(1)[0].notification.getLargeIcon())
    }

    /** A large icon resource bigger than the notification needs is scaled down before it is handed on. */
    @Test
    fun largeIconResourceLargerThanNeeded_isScaledDown() {
        var icon: Bitmap? = null

        PushMedia.loadLargeIcon(appWithAnIconResource(), TEST_BIG_ICON_RESOURCE, 0) { icon = it }

        assertEquals(PushMedia.LARGE_ICON_MAX_SIZE to PushMedia.LARGE_ICON_MAX_SIZE / 2, icon?.width to icon?.height)
    }

    /** A large icon that is no picture, such as a vector or a colour, is drawn into one; it may be a mipmap. */
    @Test
    fun largeIconResourceThatIsNotABitmap_isDrawnIntoOne() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val data = message("id-1", "first")
        data["c.li"] = TEST_DRAWN_ICON_RESOURCE

        display(data, appWithAnIconResource())

        val icon = waitForNotifications(1)[0].notification.getLargeIcon().loadDrawable(application) as BitmapDrawable
        assertEquals(Color.WHITE, icon.bitmap.getPixel(0, 0))
    }

    /** A large icon resource that cannot be loaded does not stop the notification from being shown. */
    @Test
    fun largeIconResourceThatCanNotBeDrawn_notificationShownWithoutIcon() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val data = message("id-1", "first")
        data["c.li"] = TEST_BROKEN_ICON_RESOURCE

        display(data, appWithAnIconResource())

        assertNull(waitForNotifications(1)[0].notification.getLargeIcon())
    }

    /** A large icon URL that is not one does not stop the notification from being shown, nor hold it back. */
    @Test
    fun malformedLargeIconUrl_notificationShownWithoutIcon() = runCountlyTest {
        val log = LogRecorder()
        Countly.sharedInstance().init(pushConfig().setLogListener(log))
        val data = message("id-1", "first")
        data["c.li"] = "https://example.com:not-a-port/icon.png"

        display(data)

        assertNull(activeNotifications().single().notification.getLargeIcon())
        assertEquals(1, log.messages(ModuleLog.LogLevel.Warning).count { "Bad large icon URL" in it })
    }

    /** A large icon given as a URL is downloaded and shown on the notification. */
    @Test
    fun largeIconUrl_isDownloadedAndShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        server.enqueue(pngResponse(96, 96).build())
        val data = message("id-1", "first")
        data["c.li"] = server.url("/icon.png").toString()

        display(data)

        assertNotNull(waitForNotifications(1)[0].notification.getLargeIcon())
        assertEquals("/icon.png", server.takeRequest(1, TimeUnit.SECONDS)?.target)
    }

    /** A large icon is told from a resource name by its scheme, whatever the case it is written in. */
    @Test
    fun largeIconUrlWithItsSchemeInUpperCase_isDownloadedToo() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        server.enqueue(pngResponse(96, 96).build())
        val data = message("id-1", "first")
        data["c.li"] = server.url("/icon.png").toString().replaceFirst("http://", "HTTP://")

        display(data)

        assertNotNull(waitForNotifications(1)[0].notification.getLargeIcon())
        assertEquals(1, server.requestCount)
    }

    /** A large icon that cannot be resolved does not stop the notification from being shown. */
    @Test
    fun unknownLargeIcon_notificationShownWithoutIcon() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val data = message("id-1", "first")
        data["c.li"] = "no_such_resource_anywhere"

        display(data)

        assertNull(waitForNotifications(1)[0].notification.getLargeIcon())
    }

    /** A large icon URL that fails to download does not stop the notification from being shown. */
    @Test
    fun failingLargeIconUrl_notificationShownWithoutIcon() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        server.enqueue(MockResponse.Builder().code(404).build())
        val data = message("id-1", "first")
        data["c.li"] = server.url("/missing.png").toString()

        display(data)

        assertNull(waitForNotifications(1)[0].notification.getLargeIcon())
    }

    /** A download that fails is tried again, as often as the attempts allow. */
    @Test
    fun failingMediaUrl_isTriedAsOftenAsTheAttemptsAllow() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 2
        server.enqueue(MockResponse.Builder().code(500).build())
        server.enqueue(pngResponse(400, 200).build())
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(2, server.requestCount)
    }

    /**
     * With both a large icon and media, the large icon stays on the collapsed notification and is
     * hidden in the expanded picture so the image is not shown twice.
     */
    @Test
    fun largeIconAndMedia_largeIconHiddenWhenExpanded() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.li"] = TEST_ICON_RESOURCE
        data["c.m"] = server.url("/media.png").toString()

        display(data, appWithAnIconResource())

        val shown = waitForNotifications(1)[0].notification
        assertNotNull(shown.getLargeIcon())
        assertTrue(shown.extras.containsKey(Notification.EXTRA_PICTURE))
        assertTrue(shown.extras.containsKey(Notification.EXTRA_LARGE_ICON_BIG))
        @Suppress("DEPRECATION")
        assertNull(shown.extras.get(Notification.EXTRA_LARGE_ICON_BIG))
        assertEquals("first", shown.extras.getCharSequence(Notification.EXTRA_TITLE_BIG).toString())
        assertEquals("body of first", shown.extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT).toString())
    }

    /** A notification waits for its images only as long as the budget allows, then posts with what has arrived, once. */
    @Test
    fun slowMedia_notificationPostedWithoutItOnceTheBudgetRunsOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_TOTAL_BUDGET_MS = 1_000
        server.enqueue(pngResponse(400, 200).headersDelay(3, TimeUnit.SECONDS).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/slow.png").toString()

        val start = SystemClock.uptimeMillis()
        display(data)
        assertEquals(0, activeNotifications().size)
        val shown = waitForNotifications(1)[0].notification
        assertTrue(SystemClock.uptimeMillis() - start < 2_500, "posted when the budget ran out, not when the download ended")
        assertFalse(shown.extras.containsKey(Notification.EXTRA_PICTURE))

        pass(3_000)
        val later = activeNotifications()
        assertEquals(1, later.size)
        assertFalse(later[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    /**
     * A download that keeps getting a little at a time is not ended by its own timeouts; the notification still goes
     * out when the budget is spent, and stays as it is when the picture is there at last.
     */
    @Test
    fun mediaThatTricklesIn_notificationPostedWithoutItOnceTheBudgetRunsOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_TOTAL_BUDGET_MS = 1_000
        val image = png(400, 200)
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(image)).throttleBody(image.size / 10L + 1, 400, TimeUnit.MILLISECONDS).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/trickle.png").toString()

        val start = SystemClock.uptimeMillis()
        display(data)
        val shown = waitForNotifications(1)[0].notification
        assertTrue(SystemClock.uptimeMillis() - start < 2_500, "posted when the budget ran out, not when the download ended")
        assertFalse(shown.extras.containsKey(Notification.EXTRA_PICTURE))

        pass(4_500)
        assertSame(shown, activeNotifications().single().notification)
    }

    /** A notification that went out with its picture is not posted a second time when the budget runs out. */
    @Test
    fun notificationPostedWithItsPicture_isNotPostedAgainWhenTheBudgetRunsOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_TOTAL_BUDGET_MS = 2_000
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)
        val shown = waitForNotifications(1)[0].notification
        assertTrue(shown.extras.containsKey(Notification.EXTRA_PICTURE))

        pass(2_500)
        assertSame(shown, activeNotifications().single().notification)
    }

    /** A large icon that arrives after the notification went out changes nothing, and nothing more is started for it. */
    @Test
    fun largeIconThatArrivesAfterTheNotificationWentOut_startsNoDownloadOfTheMedia() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val downloads = mutableListOf<Runnable>()
        CountlyPush.backgroundExecutor = Executor { downloads += it }
        val data = message("id-1", "first")
        data["c.li"] = server.url("/icon.png").toString()
        data["c.m"] = server.url("/media.png").toString()

        display(data)
        shadowOf(Looper.getMainLooper()).idleFor(PushMedia.MEDIA_TOTAL_BUDGET_MS.toLong(), TimeUnit.MILLISECONDS)
        val shown = activeNotifications().single().notification

        downloads.single().run()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, downloads.size)
        assertEquals(0, server.requestCount)
        assertSame(shown, activeNotifications().single().notification)
    }

    /** The pictures are handed over on the main thread, where a dialog is built with them. */
    @Test
    fun downloadedPictures_areHandedOverOnTheMainThread() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        server.enqueue(pngResponse(96, 96).build())
        server.enqueue(pngResponse(96, 96).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        val mediaThread = AtomicReference<Thread>()
        val iconThread = AtomicReference<Thread>()

        PushMedia.loadImage(application, CountlyPush.decodeMessage(data)!!, deadline) { mediaThread.set(Thread.currentThread()) }
        PushMedia.loadLargeIcon(application, server.url("/icon.png").toString(), deadline) { iconThread.set(Thread.currentThread()) }
        var waited = 0L
        while ((mediaThread.get() == null || iconThread.get() == null) && waited < WAIT_MS) {
            pass(STEP_MS)
            waited += STEP_MS
        }

        assertSame(Looper.getMainLooper().thread, mediaThread.get())
        assertSame(Looper.getMainLooper().thread, iconThread.get())
    }

    /** An image larger than the download cap is left out without another attempt, and the notification is still shown. */
    @Test
    fun oversizedMedia_leftOutWithoutRetrying() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_MAX_BYTES = 64
        server.enqueue(pngResponse(400, 200).build())
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/big.png").toString()

        display(data)

        assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(1, server.requestCount)
    }

    /** An image of exactly the download cap is still taken. */
    @Test
    fun mediaOfExactlyTheCap_isShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val image = png(400, 200)
        PushMedia.MEDIA_MAX_BYTES = image.size
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(image)).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    /** Review focus: what the URL of a picture gives is not always a picture. */
    @Test
    fun mediaThatIsNotAnImage_isLeftOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        server.enqueue(MockResponse.Builder().code(200).setHeader("Content-Type", "image/png").body("<html><body>Not found</body></html>").build())
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(1, server.requestCount)
    }

    /** Review focus: a message does not make the SDK read a file of the app, or anything else that is not on the web. */
    @Test
    fun mediaWithASchemeThatIsNotHttp_isNotRead() = runCountlyTest {
        val log = LogRecorder()
        Countly.sharedInstance().init(pushConfig().setLogListener(log))
        val file = File(application.cacheDir, "picture.png")
        file.writeBytes(png(400, 200))
        val data = message("id-1", "first")
        data["c.m"] = file.toURI().toURL().toString()

        display(data)

        assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(1, log.messages(ModuleLog.LogLevel.Warning).count { "is not an http or https URL" in it })
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Error))
    }

    /** A picture on the SDK's own server is read only from the server its certificate pins name. */
    @Test
    fun mediaOnTheSdksOwnServer_isReadOnlyThroughItsPins() = runCountlyTest {
        val root = HeldCertificate.Builder().certificateAuthority(0).build()
        val serverCertificate = HeldCertificate.Builder().addSubjectAlternativeName(TLS_HOST).signedBy(root).build()
        val tlsServer = MockWebServer()
        tlsServer.useHttps(HandshakeCertificates.Builder().heldCertificate(serverCertificate).build().sslSocketFactory())
        tlsServer.start(InetAddress.getByName(TLS_HOST), 0)
        // the root is trusted in place of the system's roots, as on a device that has it installed
        PushMedia.systemTrust = { HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build().trustManager }
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        val serverUrl = "https://$TLS_HOST:${tlsServer.port}"
        val pinned = { certificate: X509Certificate -> arrayOf(Base64.getEncoder().encodeToString(certificate.encoded)) }
        try {
            Countly.sharedInstance().init(pushConfig().setServerURL(serverUrl).enableCertificatePinning(pinned(serverCertificate.certificate)))
            tlsServer.enqueue(pngResponse(400, 200).build())
            val first = message("id-1", "first")
            first["c.m"] = "$serverUrl/media.png"
            display(first)
            assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(1, tlsServer.requestCount)

            Countly.sharedInstance().halt()
            manager.cancelAll()
            Countly.sharedInstance().init(pushConfig().setServerURL(serverUrl).enableCertificatePinning(pinned(root.certificate)))
            tlsServer.enqueue(pngResponse(400, 200).build())
            val second = message("id-2", "second")
            second["c.m"] = "$serverUrl/media.png"
            display(second)
            assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(1, tlsServer.requestCount)
        } finally {
            tlsServer.close()
        }
    }

    /** A picture's address may answer with where the picture is. */
    @Test
    fun mediaBehindARedirect_isShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        server.enqueue(redirectTo("/moved/media.png"))
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals("/media.png", server.takeRequest(1, TimeUnit.SECONDS)?.target)
        assertEquals("/moved/media.png", server.takeRequest(1, TimeUnit.SECONDS)?.target)
    }

    /** As many redirects are followed as Android's own HTTP client follows. */
    @Test
    fun mediaBehindFiveRedirects_isShown() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        repeat(5) { hop -> server.enqueue(redirectTo("/hop-${hop + 1}.png")) }
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(6, server.requestCount)
    }

    /** Addresses that send the download on without end do not keep it going. */
    @Test
    fun mediaBehindMoreThanFiveRedirects_isLeftOut() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        repeat(6) { hop -> server.enqueue(redirectTo("/hop-${hop + 1}.png")) }
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()

        display(data)

        assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
        assertEquals(6, server.requestCount)
    }

    /** A redirect that leads to the SDK's own server is checked against its pins, as that server's own address is. */
    @Test
    fun mediaBehindARedirectToTheSdksOwnServer_isReadOnlyThroughItsPins() = runCountlyTest {
        val root = HeldCertificate.Builder().certificateAuthority(0).build()
        val sdkServer = tlsServer(root, TLS_HOST)
        val otherServer = tlsServer(root, OTHER_TLS_HOST)
        val trustingTheRoot = HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build()
        // the root is trusted in place of the system's roots, as on a device that has it installed
        HttpsURLConnection.setDefaultSSLSocketFactory(trustingTheRoot.sslSocketFactory())
        PushMedia.systemTrust = { trustingTheRoot.trustManager }
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        val serverUrl = "https://$TLS_HOST:${sdkServer.port}"
        // the pin names the root, which is not the certificate the server shows, so its pins refuse the server
        val pin = arrayOf(Base64.getEncoder().encodeToString(root.certificate.encoded))
        try {
            Countly.sharedInstance().init(pushConfig().setServerURL(serverUrl).enableCertificatePinning(pin))
            otherServer.enqueue(redirectTo("$serverUrl/media.png"))
            sdkServer.enqueue(pngResponse(400, 200).build())
            val data = message("id-1", "first")
            data["c.m"] = "https://$OTHER_TLS_HOST:${otherServer.port}/media.png"

            display(data)

            assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(1, otherServer.requestCount)
            assertEquals(0, sdkServer.requestCount)
        } finally {
            sdkServer.close()
            otherServer.close()
        }
    }

    /** A redirect from a plain address to a secure one is not followed, as with Android's own HTTP client. */
    @Test
    fun mediaBehindARedirectFromAPlainAddressToASecureOne_isLeftOut() = runCountlyTest {
        val root = HeldCertificate.Builder().certificateAuthority(0).build()
        val secureServer = tlsServer(root, TLS_HOST)
        HttpsURLConnection.setDefaultSSLSocketFactory(HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build().sslSocketFactory())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        try {
            Countly.sharedInstance().init(pushConfig())
            server.enqueue(redirectTo("https://$TLS_HOST:${secureServer.port}/media.png"))
            secureServer.enqueue(pngResponse(400, 200).build())
            val data = message("id-1", "first")
            data["c.m"] = server.url("/media.png").toString()

            display(data)

            assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(1, server.requestCount)
            assertEquals(0, secureServer.requestCount)
        } finally {
            secureServer.close()
        }
    }

    /** A redirect from a secure address to a plain one is not followed, as with Android's own HTTP client. */
    @Test
    fun mediaBehindARedirectFromASecureAddressToAPlainOne_isLeftOut() = runCountlyTest {
        val root = HeldCertificate.Builder().certificateAuthority(0).build()
        val secureServer = tlsServer(root, TLS_HOST)
        HttpsURLConnection.setDefaultSSLSocketFactory(HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build().sslSocketFactory())
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = 1
        try {
            Countly.sharedInstance().init(pushConfig())
            secureServer.enqueue(redirectTo(server.url("/media.png").toString()))
            server.enqueue(pngResponse(400, 200).build())
            val data = message("id-1", "first")
            data["c.m"] = "https://$TLS_HOST:${secureServer.port}/media.png"

            display(data)

            assertFalse(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(1, secureServer.requestCount)
            assertEquals(0, server.requestCount)
        } finally {
            secureServer.close()
        }
    }

    /** The pins are the SDK's server's: a picture on another host, or of an SDK without pins, is read as any other. */
    @Test
    fun sslSocketFactoryForHost_isThereForTheSdksOwnHostOnly() = runCountlyTest {
        assertNull(PushMedia.sslSocketFactoryForHost("example.com"))

        val root = HeldCertificate.Builder().certificateAuthority(0).build()
        val pin = arrayOf(Base64.getEncoder().encodeToString(root.certificate.encoded))
        Countly.sharedInstance().init(pushConfig().setServerURL("https://Example.com:8443/countly").enableCertificatePinning(pin))
        assertNotNull(PushMedia.sslSocketFactoryForHost("example.com"))
        assertNotNull(PushMedia.sslSocketFactoryForHost("EXAMPLE.COM"))
        assertNull(PushMedia.sslSocketFactoryForHost("cdn.example.com"))
        assertNull(PushMedia.sslSocketFactoryForHost("example.com.attacker.example"))
        assertNull(PushMedia.sslSocketFactoryForHost(null))

        Countly.sharedInstance().halt()
        assertNull(PushMedia.sslSocketFactoryForHost("example.com"))

        Countly.sharedInstance().init(pushConfig().setServerURL("https://example.com"))
        assertNull(PushMedia.sslSocketFactoryForHost("example.com"))
    }

    /** The sockets of a download carry the SDK's tag, and the thread has its own tag back afterwards. */
    @Test
    fun socketsOfADownload_carryTheSdksTag() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushTestSupport.runBackgroundWorkInline()
        val tagsWhileConnecting = mutableListOf<Int>()
        CookieHandler.setDefault(object : CookieHandler() {
            override fun get(uri: URI, requestHeaders: Map<String, List<String>>): Map<String, List<String>> {
                tagsWhileConnecting += TrafficStats.getThreadStatsTag()
                return emptyMap()
            }

            override fun put(uri: URI, responseHeaders: Map<String, List<String>>) = Unit
        })
        server.enqueue(pngResponse(400, 200).build())
        val data = message("id-1", "first")
        data["c.m"] = server.url("/media.png").toString()
        TrafficStats.setThreadStatsTag(7)

        display(data)

        assertEquals(listOf(0x434C59), tagsWhileConnecting)
        assertEquals(7, TrafficStats.getThreadStatsTag())
        assertTrue(waitForNotifications(1)[0].notification.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    /**
     * A message whose images take longer is posted after a newer message with the same collapse key, and must not
     * replace the newer one.
     */
    @Test
    fun sameCollapseKey_olderMessagePostedLateDoesNotReplaceTheNewer() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        PushMedia.MEDIA_TOTAL_BUDGET_MS = 1_000
        server.enqueue(pngResponse(400, 200).headersDelay(3, TimeUnit.SECONDS).build())
        val older = message("id-1", "first", "order-42")
        older["c.m"] = server.url("/slow.png").toString()

        display(older)
        display(message("id-2", "second", "order-42"))
        waitForNotifications(1)
        pass(2_000)

        val shown = activeNotifications()
        assertEquals(1, shown.size)
        assertEquals("second", shown[0].notification.extras.getString(Notification.EXTRA_TITLE))
    }

    /** A message sent again under its ID replaces its notification, and a tap leads where the message leads now. */
    @Test
    fun messageSentAgainWithAnotherLink_isOpenedWithTheLinkItHasNow() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val first = message("id-1", "first")
        first["c.l"] = "https://example.com/one"
        val again = message("id-1", "first")
        again["c.l"] = "https://example.com/two"

        display(first)
        display(again)

        val shown = waitForNotifications(1).single().notification
        Robolectric.buildActivity(CountlyPushActivity::class.java, shadowOf(shown.contentIntent).savedIntent).create()
        assertEquals("https://example.com/two", shadowOf(application).nextStartedActivity.dataString)
    }

    /**
     * An action button tap removes the notification it belongs to, addressed the way it was posted: under its collapse
     * key, or under its message ID.
     */
    @Test
    fun cancelNotification_removesThePostedNotification() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val collapsed = message("id-1", "first", "order-42")
        val plain = message("id-2", "second")
        display(collapsed)
        display(plain)
        waitForNotifications(2)

        CountlyPush.cancelNotification(manager, CountlyPush.decodeMessage(collapsed)!!)
        val shown = activeNotifications()
        assertEquals(1, shown.size)
        assertEquals("second", shown[0].notification.extras.getString(Notification.EXTRA_TITLE))

        CountlyPush.cancelNotification(manager, CountlyPush.decodeMessage(plain)!!)
        assertEquals(0, activeNotifications().size)
    }

    /**
     * A large image comes out with its longer side exactly at the target, keeping its aspect ratio, never sampled below
     * it; an image just above the target is scaled rather than halved, one below it keeps its own size, and data that
     * is not an image gives null.
     */
    @Test
    fun decodeSampled_fitsTheLongerSide() {
        val large = PushMedia.decodeSampled(png(2400, 600), 1024)!!
        assertEquals(1024, large.width)
        assertEquals(256, large.height)

        val justAbove = PushMedia.decodeSampled(png(300, 300), PushMedia.LARGE_ICON_MAX_SIZE)!!
        assertEquals(PushMedia.LARGE_ICON_MAX_SIZE, justAbove.width)
        assertEquals(PushMedia.LARGE_ICON_MAX_SIZE, justAbove.height)

        val small = PushMedia.decodeSampled(png(300, 200), 1024)!!
        assertEquals(300, small.width)
        assertEquals(200, small.height)

        assertNull(PushMedia.decodeSampled(byteArrayOf(1, 2, 3), 1024))
    }

    /** A large icon bigger than the notification needs is scaled down, keeping its aspect ratio. */
    @Test
    fun scaleLargeIcon_oversizedBitmapScaledDown() {
        val scaled = PushMedia.scaleLargeIcon(Bitmap.createBitmap(2048, 1024, Bitmap.Config.ARGB_8888))
        assertEquals(PushMedia.LARGE_ICON_MAX_SIZE, scaled.width)
        assertEquals(PushMedia.LARGE_ICON_MAX_SIZE / 2, scaled.height)
    }

    /** A large icon that already fits is left untouched. */
    @Test
    fun scaleLargeIcon_smallBitmapUnchanged() {
        val small = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        assertSame(small, PushMedia.scaleLargeIcon(small))
    }

    @Test
    fun withoutPushConsent_nothingIsShown() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig().setRequiresConsent(true))
        val message = CountlyPush.decodeMessage(message("id-1", "first"))

        assertNull(CountlyPush.displayNotification(application, message, android.R.drawable.ic_dialog_info, null))
        assertNull(CountlyPush.displayMessage(application, message, android.R.drawable.ic_dialog_info, null))
        pass(100)
        assertEquals(0, activeNotifications().size)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.push))
        display(message("id-1", "first"))
        assertEquals(1, waitForNotifications(1).size)
    }

    /** Review focus: a message can arrive in a process where the SDK is not initialized. */
    @Test
    fun beforeCountlyInit_theStoredConsentDecides() {
        val message = CountlyPush.decodeMessage(message("id-1", "first"))

        assertNull(CountlyPush.displayNotification(application, message, android.R.drawable.ic_dialog_info, Intent(application, AppActivity::class.java)))
        pass(100)
        assertEquals(0, activeNotifications().size)

        pushStore().setConsentPush(true)
        display(message("id-1", "first"))
        assertEquals(1, waitForNotifications(1).size)
    }

    /** Review focus: a halt forgets the stored consent with the rest of what the SDK kept, until the next init. */
    @Test
    fun afterHalt_nothingIsShownUntilTheNextInit() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig()).halt()
        val message = CountlyPush.decodeMessage(message("id-1", "first"))

        assertNull(CountlyPush.displayNotification(application, message, android.R.drawable.ic_dialog_info, null))
        assertNull(CountlyPush.displayMessage(application, message, android.R.drawable.ic_dialog_info, null))
        pass(100)
        assertEquals(0, activeNotifications().size)

        Countly.sharedInstance().init(pushConfig())
        display(message("id-1", "first"))
        assertEquals(1, waitForNotifications(1).size)
    }

    /** Without the app's push configuration a tap is held to nothing the app chose, only to what holds for every app. */
    @Test
    fun beforeCountlyPushInit_itIsShown_withNoneOfTheAppsOwnLimits() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first"))

        val tap = shadowOf(waitForNotifications(1)[0].notification.contentIntent).savedIntent
        assertFalse(tap.getBooleanExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, true))
        assertEquals(arrayListOf(), tap.getStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES))
        assertEquals(arrayListOf(), tap.getStringArrayListExtra(CountlyPush.ALLOWED_PACKAGE_NAMES))
        assertEquals(arrayListOf(), tap.getStringArrayListExtra(CountlyPush.ALLOWED_INTENT_SCHEMES))
    }

    /** An init that found no push provider still told the SDK what the app allows a tap to open. */
    @Test
    fun afterAPushInitThatFoundNoProvider_theAppsLimitsHold() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val config = CountlyConfigPush(application).enableRecommendedSecuritySettings(listOf(AppActivity::class.java.name)).setAllowedIntentSchemes(listOf("https"))
        CountlyPush.init(config, firebasePresent = false, huaweiPresent = false)
        assertFalse(CountlyPush.initFinished)

        display(message("id-1", "first"))

        val tap = shadowOf(waitForNotifications(1)[0].notification.contentIntent).savedIntent
        assertTrue(tap.getBooleanExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false))
        assertEquals(arrayListOf(AppActivity::class.java.name), tap.getStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES))
        assertEquals(arrayListOf("https"), tap.getStringArrayListExtra(CountlyPush.ALLOWED_INTENT_SCHEMES))
    }

    @Test
    fun whatCanNotBeShown_isToldApart() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val icon = android.R.drawable.ic_dialog_info
        val withoutText = CountlyPush.decodeMessage(mapOf("c.i" to "id-1"))
        val titleAlone = CountlyPush.decodeMessage(mapOf("c.i" to "id-2", "title" to "a title"))

        assertEquals(false, CountlyPush.displayNotification(null, CountlyPush.decodeMessage(message("id-1", "first")), icon, null))
        assertEquals(false, CountlyPush.displayMessage(null, message("id-1", "first"), icon, null))
        assertNull(CountlyPush.displayNotification(application, null, icon, null))
        assertNull(CountlyPush.displayNotification(application, withoutText, icon, null))
        assertNull(CountlyPush.displayMessage(application, mapOf("not" to "a Countly message"), icon, null))
        assertNull(CountlyPush.displayMessage(application, null as Map<String, String>?, icon, null))
        assertNull(CountlyPush.displayMessage(application, titleAlone, icon, null))
        pass(100)
        assertEquals(0, activeNotifications().size)

        assertEquals(true, CountlyPush.displayNotification(application, titleAlone, icon, Intent(application, AppActivity::class.java)))
        assertEquals(1, waitForNotifications(1).size)
    }

    @Test
    fun notification_carriesTitleMessageButtonsAndAccentColor() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        CountlyPush.setNotificationAccentColor(300, 10, -5, 30)
        // the system shows the colour of a notification opaque whatever its alpha, so the alpha is read where it is kept
        assertEquals(Color.argb(255, 10, 0, 30), CountlyPush.notificationAccentColor)
        val data = message("id-1", "first")
        data["badge"] = "7"
        data["c.b"] = """[{"t":"Button 1","l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"}]"""

        display(data)

        val shown = waitForNotifications(1)[0].notification
        assertEquals("first", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("body of first", shown.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("body of first", shown.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
        assertEquals("first", shown.extras.getCharSequence(Notification.EXTRA_TITLE_BIG).toString())
        assertEquals("body of first", shown.tickerText.toString())
        assertEquals(7, shown.number)
        assertEquals(Color.argb(255, 10, 0, 30), shown.color)
        assertEquals(listOf("Button 1", "Button 2"), shown.actions.map { it.title.toString() })
        assertEquals(android.R.drawable.ic_dialog_info, shown.smallIcon.resId)
        assertEquals(CountlyPush.CHANNEL_ID, shown.channelId)
        assertTrue(shown.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertFalse(shown.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    /** Android before 8.0 has no notification channels: the notification is posted without one. */
    @Test
    @Config(sdk = [24])
    fun notificationBeforeAndroid8_isPostedWithoutAChannel() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val data = message("id-1", "first")
        data["c.b"] = """[{"t":"Button 1","l":"https://www.google111.com"}]"""

        display(data)

        val shown = waitForNotifications(1)[0].notification
        assertEquals("first", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("body of first", shown.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(listOf("Button 1"), shown.actions.map { it.title.toString() })
        assertTrue(shown.flags and Notification.FLAG_AUTO_CANCEL != 0)
    }

    /** Before Android 8.0 no channel gives a notification its sound: it has the one its message names. */
    @Test
    @Config(sdk = [24])
    fun notificationBeforeAndroid8_hasTheSoundItsMessageNames() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val standard = message("id-1", "first")
        standard["sound"] = "default"
        val ofTheApp = message("id-2", "second")
        ofTheApp["sound"] = "android.resource://ly.count.kmp.sdk.test/raw/chime"

        display(standard)
        display(ofTheApp)
        display(message("id-3", "third"))

        val shown = waitForNotifications(3).map { it.notification }.associateBy { it.extras.getString(Notification.EXTRA_TITLE) }
        @Suppress("DEPRECATION")
        run {
            assertTrue(shown.getValue("first").defaults and Notification.DEFAULT_SOUND != 0)
            assertNull(shown.getValue("first").sound)
            assertEquals(0, shown.getValue("second").defaults and Notification.DEFAULT_SOUND)
            assertEquals(Uri.parse("android.resource://ly.count.kmp.sdk.test/raw/chime"), shown.getValue("second").sound)
            assertEquals(0, shown.getValue("third").defaults and Notification.DEFAULT_SOUND)
            assertNull(shown.getValue("third").sound)
        }
    }

    /** From Android 8.0 on a notification's sound is its channel's: the one its message names is left out. */
    @Test
    fun notification_doesNotHaveTheSoundItsMessageNames() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())
        val standard = message("id-1", "first")
        standard["sound"] = "default"
        val ofTheApp = message("id-2", "second")
        ofTheApp["sound"] = "android.resource://ly.count.kmp.sdk.test/raw/chime"

        display(standard)
        display(ofTheApp)

        @Suppress("DEPRECATION")
        for (shown in waitForNotifications(2).map { it.notification }) {
            assertEquals(0, shown.defaults and Notification.DEFAULT_SOUND)
            assertNull(shown.sound)
        }
    }

    /** A notification without the things a message may leave out. */
    @Test
    fun notification_ofAMessageWithoutBadgeButtonsOrColor_hasNone() = runCountlyTest {
        Countly.sharedInstance().init(pushConfig())

        display(message("id-1", "first"))

        val shown = waitForNotifications(1)[0].notification
        assertEquals(0, shown.number)
        assertEquals(Notification.COLOR_DEFAULT, shown.color)
        assertNull(shown.actions)
    }

    /** The intents of a notification are the ones the push activity acts on, and no other app can change them. */
    @Test
    fun tapIntentOfThePostedNotification_opensThePushActivityWithTheMessage() = runCountlyTest {
        val countly = Countly.sharedInstance().init(pushConfig())
        val config = CountlyConfigPush(application).enableRecommendedSecuritySettings(listOf(AppActivity::class.java.name))
            .setAllowedIntentPackageNames(listOf("com.partner.app")).setAllowedIntentSchemes(listOf("https"))
        CountlyPush.init(config, true, false)
        val data = message("id-1", "first")
        data["c.b"] = """[{"l":"https://www.google111.com"},{"t":"Button 2","l":"https://www.google222.com"},{"t":"Button 3","l":"myapp://orders/42"}]"""
        val message = CountlyPush.decodeMessage(data)!!

        assertEquals(true, CountlyPush.displayNotification(application, message, android.R.drawable.ic_dialog_info, Intent(application, AppActivity::class.java)))

        val shown = waitForNotifications(1)[0].notification
        val body = shadowOf(shown.contentIntent)
        val buttons = shown.actions.map { shadowOf(it.actionIntent) }
        for (pendingIntent in buttons + body) {
            assertTrue(pendingIntent.isActivity)
            assertTrue(pendingIntent.flags and PendingIntent.FLAG_IMMUTABLE != 0)
            assertEquals(ComponentName(application, CountlyPushActivity::class.java), pendingIntent.savedIntent.component)
            assertTrue(pendingIntent.savedIntent.getBooleanExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, false))
            assertEquals(arrayListOf(AppActivity::class.java.name), pendingIntent.savedIntent.getStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES))
            assertEquals(arrayListOf("com.partner.app"), pendingIntent.savedIntent.getStringArrayListExtra(CountlyPush.ALLOWED_PACKAGE_NAMES))
            assertEquals(arrayListOf("https"), pendingIntent.savedIntent.getStringArrayListExtra(CountlyPush.ALLOWED_INTENT_SCHEMES))
        }
        // each intent has a request code of its own, or the system would hand out one intent for all of them
        assertEquals(message.hashCode(), body.requestCode)
        assertEquals(listOf(message.hashCode() + 2, message.hashCode() + 3), buttons.map { it.requestCode })

        Robolectric.buildActivity(CountlyPushActivity::class.java, body.savedIntent).create()
        assertEquals(ComponentName(application, AppActivity::class.java), shadowOf(application).nextStartedActivity.component)

        // a button carries its own index, whatever its place among the buttons that could be decoded
        Robolectric.buildActivity(CountlyPushActivity::class.java, buttons[0].savedIntent).create()
        assertEquals("https://www.google222.com", shadowOf(application).nextStartedActivity.dataString)

        // the schemes the app allows hold for the buttons of the notification
        Robolectric.buildActivity(CountlyPushActivity::class.java, buttons[1].savedIntent).create()
        assertNull(shadowOf(application).nextStartedActivity)

        assertEquals(listOf("0", "2", "3"), pushActions(countly).map { it.get("b") })
    }

    private companion object {
        const val WAIT_MS = 10_000L
        const val STEP_MS = 20L
        const val TEST_ICON_RESOURCE = "countly_test_large_icon"
        const val TEST_DRAWN_ICON_RESOURCE = "countly_test_drawn_large_icon"
        const val TEST_BROKEN_ICON_RESOURCE = "countly_test_broken_large_icon"
        const val TEST_BIG_ICON_RESOURCE = "countly_test_big_large_icon"
        const val TLS_HOST = "127.0.0.1"

        /** Another name of this computer, which the SDK takes for another host than [TLS_HOST]. */
        const val OTHER_TLS_HOST = "localhost"
    }
}
