// A stand-in for the Countly server in tests: a Ktor MockEngine that records each request it receives,
// decoded the way the server reads it, and answers with the responses or failures queued per endpoint,
// or with what a test's route answers for the request. Given a test dispatcher, it answers on it, so a
// test scheduler runs the whole exchange.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData as EngineResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import io.ktor.http.protocolWithAuthority
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Answers every request with `{"result":"Success"}` unless a response or failure was queued for an
 * endpoint its path starts with. Each [respond] or [fail] call queues one answer for its path
 * prefix; answers are used in order and the last one keeps answering until another is queued.
 * Requests are answered on [dispatcher], or on Ktor's IO dispatcher when it is null.
 */
class TestServer(dispatcher: CoroutineDispatcher? = null) {
    private val lock = SynchronizedObject()
    private val receivedRequests = mutableListOf<ReceivedRequest>()
    private val answers = LinkedHashMap<String, MutableList<Answer>>()

    /** Runs as each request arrives, before it is answered; a test can hold the answer back here. */
    var onRequest: suspend (ReceivedRequest) -> Unit = {}

    /**
     * Answers a request itself, before the queued answers are looked at, when it returns a response. It may also
     * wait, as an endpoint that never answers, or throw, as a failed connection. Runs after [onRequest].
     */
    var route: (suspend MockRequestHandleScope.(ReceivedRequest) -> EngineResponse?)? = null

    val engine: MockEngine = MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                val received = decode(request)
                synchronized(lock) { receivedRequests += received }
                onRequest(received)
                route?.invoke(this, received)?.let { return@addHandler it }
                when (val answer = nextAnswer(received.path)) {
                    is Answer.Response -> respond(answer.body, HttpStatusCode.fromValue(answer.status), headersOf(*answer.headers.map { (name, value) -> name to listOf(value) }.toTypedArray()))
                    is Answer.Failure -> throw answer.error
                }
            }
        },
    )

    /** The requests received so far, in the order they arrived. */
    val received: List<ReceivedRequest>
        get() = synchronized(lock) { receivedRequests.toList() }

    /** Queues an answer, with the response [headers], for requests whose path starts with [pathPrefix]. */
    fun respond(pathPrefix: String, status: Int = 200, body: String = SUCCESS, headers: Map<String, String> = emptyMap()) {
        queue(pathPrefix, Answer.Response(status, body, headers))
    }

    /** Queues [error] to be thrown, as the HTTP client would, for a request whose path starts with [pathPrefix]. */
    fun fail(pathPrefix: String, error: Throwable) {
        queue(pathPrefix, Answer.Failure(error))
    }

    private fun queue(pathPrefix: String, answer: Answer) = synchronized(lock) {
        val queued = answers.getOrPut(pathPrefix) { mutableListOf() }
        if (queued.singleOrNull()?.used == true) {
            queued.clear()
        }
        queued += answer
    }

    /** The next answer of the longest queued path prefix [path] starts with. */
    private fun nextAnswer(path: String): Answer = synchronized(lock) {
        val prefix = answers.keys.filter { path.startsWith(it) }.maxByOrNull { it.length }
        val queued = answers[prefix] ?: return@synchronized Answer.Response(200, SUCCESS)
        (if (queued.size > 1) queued.removeAt(0) else queued[0]).also { it.used = true }
    }

    private suspend fun decode(request: HttpRequestData): ReceivedRequest {
        val query = request.url.encodedQuery
        val gzipped = parseQueryString(query)["content_encoding"] == "gzip"
        val rawBody = request.body.toByteArray()
        val body = if (gzipped) gunzip(rawBody) else rawBody
        val headers = request.headers.entries().associate { (name, values) -> name to values.joinToString(",") }.toMutableMap()
        request.body.contentType?.let { headers[HttpHeaders.ContentType] = it.toString() }

        val params = LinkedHashMap<String, String>()
        parseQueryString(query).forEach { name, values -> params[name] = values.firstOrNull() ?: "" }
        val files = mutableListOf<ReceivedFile>()
        val contentType = headers[HttpHeaders.ContentType] ?: ""
        if (contentType.startsWith("multipart/form-data")) {
            for (part in parseMultipart(body, contentType.substringAfter("boundary="))) {
                if (part.fileName != null) {
                    files += ReceivedFile(part.name, part.fileName, part.contentType ?: "", part.content)
                } else {
                    params[part.name] = part.content.decodeToString()
                }
            }
        } else if (body.isNotEmpty()) {
            parseQueryString(body.decodeToString()).forEach { name, values -> params[name] = values.firstOrNull() ?: "" }
        }
        return ReceivedRequest(request.method.value, request.url.encodedPath, query, params, headers, gzipped, rawBody, files, request.url.protocolWithAuthority)
    }

    private sealed class Answer {
        /** Whether a request got this answer; the last answer of a queue keeps answering until another is queued. */
        var used = false

        class Response(val status: Int, val body: String, val headers: Map<String, String> = emptyMap()) : Answer()
        class Failure(val error: Throwable) : Answer()
    }

    companion object {
        const val SUCCESS: String = """{"result":"Success"}"""
    }
}

/**
 * A request as [TestServer] received it. [params] holds the query parameters and the parameters
 * of the body, decoded, and gunzipped first when [gzipped]; [body] is the body as sent. [server] is
 * the scheme and host it was sent to, such as "https://test.count.ly".
 */
class ReceivedRequest(
    val method: String,
    val path: String,
    val query: String,
    val params: Map<String, String>,
    val headers: Map<String, String>,
    val gzipped: Boolean,
    val body: ByteArray,
    val files: List<ReceivedFile>,
    val server: String,
)

/** A file sent in a multipart form, with the field [name] it was sent under. */
class ReceivedFile(val name: String, val fileName: String, val contentType: String, val bytes: ByteArray)

private class MultipartPart(val name: String, val fileName: String?, val contentType: String?, val content: ByteArray)

/** Splits a multipart/form-data [body] into its parts. */
private fun parseMultipart(body: ByteArray, boundary: String): List<MultipartPart> {
    val delimiter = "--$boundary".encodeToByteArray()
    val parts = mutableListOf<MultipartPart>()
    var start = body.indexOf(delimiter, 0)
    while (start >= 0) {
        val partStart = start + delimiter.size + 2 // the delimiter line ends with CRLF, or with "--" after the last part
        val next = body.indexOf(delimiter, partStart)
        if (next < 0) break
        val part = body.copyOfRange(partStart, next - 2) // the part's content ends with CRLF before the next delimiter
        val headerEnd = part.indexOf("\r\n\r\n".encodeToByteArray(), 0)
        val headerLines = part.copyOfRange(0, headerEnd).decodeToString().split("\r\n")
        val disposition = headerLines.first { it.startsWith("Content-Disposition:", ignoreCase = true) }
        parts += MultipartPart(
            name = Regex("""; name="([^"]*)"""").find(disposition)!!.groupValues[1],
            fileName = Regex("""; filename="([^"]*)"""").find(disposition)?.groupValues?.get(1),
            contentType = headerLines.firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }?.substringAfter(":")?.trim(),
            content = part.copyOfRange(headerEnd + 4, part.size),
        )
        start = next
    }
    return parts
}

private fun ByteArray.indexOf(target: ByteArray, from: Int): Int {
    for (i in from..size - target.size) {
        if ((target.indices).all { this[i + it] == target[it] }) return i
    }
    return -1
}
