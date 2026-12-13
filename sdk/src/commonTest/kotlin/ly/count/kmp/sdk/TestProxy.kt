// A proxy for tests, listening on 127.0.0.1. It speaks SOCKS5 and HTTP far enough to record what a client asks of
// it, and answers plain HTTP requests itself instead of passing them on, so a test can tell whether a request came
// through a proxy, through which kind, and with which host.
package ly.count.kmp.sdk

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.readLine
import io.ktor.utils.io.writeByteArray
import io.ktor.utils.io.writeStringUtf8
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Records what each connection asks: `socks5 name <host> port <n>` (or `ipv4`, `ipv6`) for a SOCKS5 connect, and
 * `http <request line>` for an HTTP request, be it sent to a proxy, through a SOCKS tunnel or straight to this
 * port. A plain request is answered with 200 and a success body, one whose path ends in `/redirect` with a redirect
 * to `/i`, and a `CONNECT` with 502. A TLS handshake through a SOCKS tunnel is not answered: the connection closes.
 * The body of a request is not read, so tests send requests without one.
 */
class TestProxy {
    private val selector = SelectorManager(Dispatchers.Default)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = SynchronizedObject()
    private val connections = mutableListOf<MutableList<String>>()
    private var server: ServerSocket? = null

    /** Runs before a plain request is answered, with its request line; a test can hold the answer back here. */
    var beforeAnswer: suspend (requestLine: String) -> Unit = {}

    /**
     * When set, the proxy connects to no host, as one that cannot reach it: a SOCKS5 connect is answered with
     * "connection refused", and an HTTP request for another host with 502.
     */
    var refusesToConnect = false

    /** Starts listening and returns the port. */
    suspend fun start(): Int {
        val server = aSocket(selector).tcp().bind("127.0.0.1", 0)
        this.server = server
        scope.launch {
            while (true) {
                val socket = server.accept()
                val asked = mutableListOf<String>()
                synchronized(lock) { connections += asked }
                launch { serve(socket) { line -> synchronized(lock) { asked += line } } }
            }
        }
        return (server.localAddress as InetSocketAddress).port
    }

    /** What every connection asked, in the order the connections were opened. */
    fun askedByConnection(): List<List<String>> = synchronized(lock) { connections.map { it.toList() } }

    /** What was asked over all connections. */
    fun asked(): List<String> = askedByConnection().flatten()

    fun stop() {
        scope.cancel()
        server?.close()
        selector.close()
    }

    private suspend fun serve(socket: Socket, record: (String) -> Unit) {
        try {
            val input = socket.openReadChannel()
            val output = socket.openWriteChannel(autoFlush = true)
            val first = input.readByte()
            if (first == SOCKS_VERSION) {
                serveSocks(input, output, record)
            } else {
                serveHttp(first, input, output, record)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            //the client closed the connection
        } finally {
            socket.close()
        }
    }

    /** The SOCKS5 greeting and connect, without authentication, then the tunnelled HTTP requests. */
    private suspend fun serveSocks(input: ByteReadChannel, output: ByteWriteChannel, record: (String) -> Unit) {
        val methodCount = input.readByte().toInt()
        input.readByteArray(methodCount)
        output.writeByteArray(byteArrayOf(SOCKS_VERSION, 0))

        //version, command, reserved
        input.readByteArray(3)
        val host = when (val addressType = input.readByte().toInt()) {
            1 -> "ipv4 " + input.readByteArray(4).joinToString(".") { (it.toInt() and 0xff).toString() }
            3 -> "name " + input.readByteArray(input.readByte().toInt() and 0xff).decodeToString()
            4 -> "ipv6 " + input.readByteArray(16).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
            else -> "address type $addressType"
        }
        val portBytes = input.readByteArray(2)
        val port = ((portBytes[0].toInt() and 0xff) shl 8) or (portBytes[1].toInt() and 0xff)
        record("socks5 $host port $port")
        if (refusesToConnect) {
            //connection refused, bound to 0.0.0.0:0
            output.writeByteArray(byteArrayOf(SOCKS_VERSION, 5, 0, 1, 0, 0, 0, 0, 0, 0))
            return
        }
        //succeeded, bound to 0.0.0.0:0
        output.writeByteArray(byteArrayOf(SOCKS_VERSION, 0, 0, 1, 0, 0, 0, 0, 0, 0))

        val first = input.readByte()
        if (first != TLS_HANDSHAKE) {
            serveHttp(first, input, output, record)
        }
    }

    /** Answers the HTTP requests of a connection until the client closes it; [firstByte] is the first byte it sent. */
    private suspend fun serveHttp(firstByte: Byte, input: ByteReadChannel, output: ByteWriteChannel, record: (String) -> Unit) {
        var requestLine: String? = firstByte.toInt().toChar() + (input.readLine() ?: return)
        while (requestLine != null) {
            do {
                val header = input.readLine() ?: return
            } while (header.isNotEmpty())
            record("http $requestLine")

            val target = requestLine.substringAfter(' ').substringBefore(' ')
            when {
                requestLine.startsWith("CONNECT ") || (refusesToConnect && target.startsWith("http://")) -> {
                    output.writeStringUtf8("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                    return
                }
                target.endsWith("/redirect") -> output.writeStringUtf8("HTTP/1.1 302 Found\r\nLocation: /i\r\nContent-Length: 0\r\n\r\n")
                else -> {
                    beforeAnswer(requestLine)
                    output.writeStringUtf8("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${SUCCESS_BODY.length}\r\n\r\n$SUCCESS_BODY")
                }
            }
            requestLine = input.readLine()
        }
    }

    private companion object {
        const val SOCKS_VERSION: Byte = 5
        const val TLS_HANDSHAKE: Byte = 0x16
        const val SUCCESS_BODY = "{\"result\":\"Success\"}"
    }
}
