// The pictures of a push message, its large icon and its media: their download within limits of time, size, attempts
// and redirects, through the SDK's certificate pins when they are on the SDK's own server, their decoding at the size
// a notification needs, and the large icon read from the app's resources. Ported from the image loading of the
// Countly Android SDK's CountlyPush.
package ly.count.kmp.sdk.messaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.TrafficStats
import android.os.Handler
import android.os.SystemClock
import ly.count.kmp.sdk.CertificateTrustManager
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.platformTrustManager
import ly.count.kmp.sdk.tlsContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import java.net.URLConnection
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object PushMedia {
    /**
     * Read & connection timeout for rich push media download
     */
    @Volatile
    var MEDIA_DOWNLOAD_TIMEOUT: Int = 15_000

    /**
     * Maximum attempts to download a media for a rich push
     */
    @Volatile
    var MEDIA_DOWNLOAD_ATTEMPTS: Int = 3

    /**
     * Longest a notification waits for its large icon and media together, in milliseconds. What has not arrived by
     * then is left out, so a slow network delays a notification by this much at most.
     */
    @Volatile
    var MEDIA_TOTAL_BUDGET_MS: Int = 8_000

    /**
     * Largest image, in bytes, a notification downloads. A larger one is left out rather than decoded.
     */
    @Volatile
    var MEDIA_MAX_BYTES: Int = 5 * 1024 * 1024

    /**
     * Longest side, in pixels, a notification image is decoded at; a larger image is sampled down while decoding.
     */
    const val MEDIA_MAX_DIMENSION: Int = 1024

    /**
     * Longest side, in pixels, of a large icon. The system shows large icons at around 64dp.
     */
    const val LARGE_ICON_MAX_SIZE: Int = 256

    /**
     * Most redirects followed for one image, as many as Android's own HTTP client follows.
     */
    private const val MEDIA_MAX_REDIRECTS = 5

    /**
     * The HTTP status codes that send a download on to another address.
     */
    private val REDIRECT_STATUS_CODES = setOf(300, 301, 302, 303, 307, 308)

    /**
     * Tag the rich push media and large icon download sockets are attributed to in network usage
     * statistics. Tagged sockets are also not reported by StrictMode's untagged socket detection.
     */
    private const val MEDIA_DOWNLOAD_SOCKET_TAG = 0x434C59

    /** Gives the trust manager with the system's trusted roots, which a server has to pass before its pins count. */
    @Volatile
    var systemTrust: () -> X509TrustManager = ::platformTrustManager

    private val L: ModuleLog get() = Countly.sharedInstance().L

    /**
     * Scales a large icon down so its longer side is at most [LARGE_ICON_MAX_SIZE], keeping
     * the aspect ratio. The system shows large icons at around 64dp, and Android versions before 9
     * pass the bitmap to the notification service at full size, where an oversized one can exceed
     * the binder transaction limit and fail to be shown.
     *
     * @param bitmap icon to scale
     * @return the scaled bitmap, or the given one if it already fits
     */
    fun scaleLargeIcon(bitmap: Bitmap): Bitmap {
        val longer = max(bitmap.width, bitmap.height)
        if (longer <= LARGE_ICON_MAX_SIZE) {
            return bitmap
        }
        val ratio = LARGE_ICON_MAX_SIZE.toFloat() / longer
        val width = max(1, (bitmap.width * ratio).roundToInt())
        val height = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    /**
     * Downloads the media of a message in the background and hands the decoded bitmap to the
     * callback on the main thread. The callback receives `null` when the message has no media
     * or it could not be downloaded.
     *
     * @param context context whose main thread the callback runs on
     * @param msg message whose media to download
     * @param deadline [SystemClock.elapsedRealtime] after which the download is given up
     * @param callback receives the bitmap
     */
    fun loadImage(context: Context, msg: CountlyPush.Message, deadline: Long, callback: (Bitmap?) -> Unit) {
        CountlyPush.backgroundExecutor.execute {
            val bitmap = msg.media()?.let { media -> downloadBitmap(media, "message media", deadline, MEDIA_MAX_DIMENSION) }
            Handler(context.mainLooper).post { callback(bitmap) }
        }
    }

    /**
     * Resolves the large icon of a message and hands it to the callback. An http(s) URL is
     * downloaded in the background and the callback runs on the main thread; any other value is
     * looked up as a drawable or mipmap resource of the app and the callback runs right away, as it
     * does when there is no large icon. The callback receives `null` when the icon cannot be
     * resolved, so the notification is still shown without it.
     *
     * @param context context to resolve resources in and whose main thread the callback runs on
     * @param largeIcon large icon value of the message, may be `null`
     * @param deadline [SystemClock.elapsedRealtime] after which a download is given up
     * @param callback receives the icon, scaled with [scaleLargeIcon]
     */
    fun loadLargeIcon(context: Context, largeIcon: String?, deadline: Long, callback: (Bitmap?) -> Unit) {
        if (largeIcon == null) {
            callback(null)
            return
        }

        val lowerCase = largeIcon.lowercase()
        if (!lowerCase.startsWith("http://") && !lowerCase.startsWith("https://")) {
            callback(largeIconFromResource(context, largeIcon)?.let { scaleLargeIcon(it) })
            return
        }

        val url = try {
            URL(largeIcon)
        } catch (e: MalformedURLException) {
            L.w("[CountlyPush] loadLargeIcon, Bad large icon URL [$largeIcon], ignoring")
            callback(null)
            return
        }

        CountlyPush.backgroundExecutor.execute {
            val bitmap = downloadBitmap(url, "large icon", deadline, LARGE_ICON_MAX_SIZE)?.let { scaleLargeIcon(it) }
            Handler(context.mainLooper).post { callback(bitmap) }
        }
    }

    /**
     * Looks up a large icon given as the name of a drawable or mipmap resource of the app. Vector
     * and other non-bitmap drawables are drawn into a bitmap at their intrinsic size.
     *
     * @param context context of the app that owns the resource
     * @param name resource name, without the type prefix
     * @return the icon bitmap, or `null` if no such resource exists or it cannot be drawn
     */
    private fun largeIconFromResource(context: Context, name: String): Bitmap? {
        try {
            val resources = context.resources
            var id = resources.getIdentifier(name, "drawable", context.packageName)
            if (id == 0) {
                id = resources.getIdentifier(name, "mipmap", context.packageName)
            }
            if (id == 0) {
                L.w("[CountlyPush] largeIconFromResource, No drawable or mipmap resource named [$name], showing the notification without a large icon")
                return null
            }

            val drawable = resources.getDrawable(id, context.theme)
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                return drawable.bitmap
            }

            val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else LARGE_ICON_MAX_SIZE
            val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else LARGE_ICON_MAX_SIZE
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            return bitmap
        } catch (t: Throwable) {
            L.w("[CountlyPush] largeIconFromResource, Cannot load large icon resource [$name], showing the notification without a large icon", t)
            return null
        }
    }

    /**
     * Downloads and decodes an image, retrying up to [MEDIA_DOWNLOAD_ATTEMPTS] times while the deadline allows.
     * Must be called off the main thread. An image over [MEDIA_MAX_BYTES] is left out, and a large one is
     * sampled down while decoding, so neither can run the app out of memory. Only an http or https URL is opened.
     *
     * @param url image URL
     * @param what what the image is, for logging
     * @param deadline [SystemClock.elapsedRealtime] after which no further attempt starts
     * @param maxDimension longest side, in pixels, the image is decoded at
     * @return the decoded bitmap, or `null` if it could not be downloaded or decoded
     */
    private fun downloadBitmap(url: URL, what: String, deadline: Long, maxDimension: Int): Bitmap? {
        val scheme = url.protocol.lowercase()
        if (scheme != "http" && scheme != "https") {
            L.w("[CountlyPush] downloadBitmap, the address of $what is not an http or https URL, leaving it out")
            return null
        }

        for (attempt in 1..MEDIA_DOWNLOAD_ATTEMPTS) {
            val remaining = min(MEDIA_DOWNLOAD_TIMEOUT.toLong(), deadline - SystemClock.elapsedRealtime())
            if (remaining <= 0) {
                L.w("[CountlyPush] downloadBitmap, no time left to download $what, leaving it out")
                return null
            }

            var connection: HttpURLConnection? = null
            var input: InputStream? = null
            val previousSocketTag = TrafficStats.getThreadStatsTag()
            TrafficStats.setThreadStatsTag(MEDIA_DOWNLOAD_SOCKET_TAG)
            try {
                connection = connectFollowingRedirects(url, remaining.toInt())
                input = connection.inputStream

                val data = readAtMost(input, MEDIA_MAX_BYTES)
                if (data == null) {
                    L.w("[CountlyPush] downloadBitmap, $what is larger than [$MEDIA_MAX_BYTES] bytes, leaving it out")
                    return null
                }
                return decodeSampled(data, maxDimension)
            } catch (e: OutOfMemoryError) {
                L.w("[CountlyPush] downloadBitmap, not enough memory to decode $what, leaving it out", e)
                return null
            } catch (e: Exception) {
                L.e("[CountlyPush] downloadBitmap, Cannot download $what, attempt [$attempt]", e)
            } finally {
                try {
                    input?.close()
                } catch (ignored: IOException) {
                }
                try {
                    connection?.disconnect()
                } catch (ignored: Throwable) {
                }
                TrafficStats.setThreadStatsTag(previousSocketTag)
            }
        }
        return null
    }

    /**
     * Connects to an image and follows its redirects one connection at a time, so that each address is opened as
     * [openResourceConnection] opens it: a redirect that leads to the SDK's own server is checked against its pins,
     * as that server's own address is. As Android's own HTTP client, it follows at most [MEDIA_MAX_REDIRECTS]
     * redirects, and none from an http address to an https one or back.
     *
     * @param url image URL
     * @param timeout connection and read timeout of each connection, in milliseconds
     * @return the connected connection whose answer is not a redirect that is followed, for the caller to disconnect
     * @throws IOException when a connection fails or there are more redirects than are followed
     */
    private fun connectFollowingRedirects(url: URL, timeout: Int): HttpURLConnection {
        var current = url
        for (redirects in 0..MEDIA_MAX_REDIRECTS) {
            val connection = openResourceConnection(current) as HttpURLConnection
            val next = try {
                connection.instanceFollowRedirects = false
                connection.doInput = true
                connection.connectTimeout = timeout
                connection.readTimeout = timeout
                connection.connect()
                redirectTarget(connection, current)
            } catch (t: Throwable) {
                connection.disconnect()
                throw t
            }
            if (next == null) {
                return connection
            }
            connection.disconnect()
            current = next
        }
        throw IOException("more than [$MEDIA_MAX_REDIRECTS] redirects")
    }

    /**
     * Where the answer of [connection] sends a download of [url] on to.
     *
     * @param connection the connected connection
     * @param url the address it was opened for
     * @return the next address, or null when the answer is not a redirect, names no address, or names one of the
     * other kind, an http address for an https one or back
     * @throws IOException when the answer can not be read
     */
    private fun redirectTarget(connection: HttpURLConnection, url: URL): URL? {
        if (connection.responseCode !in REDIRECT_STATUS_CODES) {
            return null
        }
        val location = connection.getHeaderField("Location") ?: return null
        val target = try {
            URL(url, location)
        } catch (e: MalformedURLException) {
            return null
        }
        return if (target.protocol.equals(url.protocol, ignoreCase = true)) target else null
    }

    /**
     * Opens a connection to a resource that belongs to the SDK's content, such as the picture of a push message. A
     * URL on the default instance's server is checked against that instance's certificate pins, as its requests
     * are; any other URL gets a plain connection.
     *
     * @param url the resource
     * @return the connection, not connected yet
     * @throws IOException when the connection can not be opened
     */
    private fun openResourceConnection(url: URL): URLConnection {
        val connection = url.openConnection()
        if (connection is HttpsURLConnection) {
            sslSocketFactoryForHost(url.host)?.let { connection.sslSocketFactory = it }
        }
        return connection
    }

    /**
     * The SSL socket factory that checks a server against the default instance's certificate pins, for a resource
     * on that instance's own server.
     *
     * @param host host of the resource
     * @return the factory, or null when the instance is not running, has no pins, or the host is another one
     */
    fun sslSocketFactoryForHost(host: String?): SSLSocketFactory? {
        val (serverUrl, pins) = Countly.sharedInstance().serverUrlAndPins() ?: return null
        if (pins == null || host == null) {
            return null
        }
        try {
            if (!host.equals(URL(serverUrl).host, ignoreCase = true)) {
                return null
            }
        } catch (e: MalformedURLException) {
            return null
        }
        return tlsContext(CertificateTrustManager(pins, systemTrust())).socketFactory
    }

    /**
     * Reads a stream to its end.
     *
     * @param input the stream
     * @param maxBytes the most bytes to accept
     * @return the bytes, or `null` once the stream holds more than [maxBytes]
     * @throws IOException when reading fails
     */
    private fun readAtMost(input: InputStream, maxBytes: Int): ByteArray? {
        val bytes = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (true) {
            val read = input.read(buf, 0, buf.size)
            if (read == -1) {
                return bytes.toByteArray()
            }
            bytes.write(buf, 0, read)
            if (bytes.size() > maxBytes) {
                return null
            }
        }
    }

    /**
     * Decodes an image with its longer side at most [maxDimension]. It is sampled down by the largest power of two
     * that keeps the longer side at least [maxDimension], so no detail below the target is lost, and the rest is
     * scaled down exactly.
     *
     * @param data the encoded image
     * @param maxDimension longest side, in pixels, to decode at
     * @return the bitmap, or null when the data is not a decodable image
     */
    fun decodeSampled(data: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        val longer = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (longer / (sampleSize * 2) >= maxDimension) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options()
        options.inSampleSize = sampleSize
        val decoded = BitmapFactory.decodeByteArray(data, 0, data.size, options) ?: return null

        val decodedLonger = max(decoded.width, decoded.height)
        if (decodedLonger <= maxDimension) {
            return decoded
        }
        val scale = maxDimension.toFloat() / decodedLonger
        val width = max(1, (decoded.width * scale).roundToInt())
        val height = max(1, (decoded.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return scaled
    }
}
