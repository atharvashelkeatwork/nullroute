package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UdpDnsUpstreamTest {

    private var server: DatagramSocket? = null

    @After
    fun tearDown() {
        server?.close()
    }

    private fun startServer(handler: (ByteArray) -> ByteArray?): DatagramSocket {
        val socket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        server = socket
        thread(isDaemon = true) {
            try {
                val buffer = ByteArray(4096)
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                val reply = handler(buffer.copyOf(packet.length)) ?: return@thread
                socket.send(DatagramPacket(reply, reply.size, packet.socketAddress))
            } catch (_: Exception) {
                // Test drives failures from the client side; ignore server-side noise.
            }
        }
        return socket
    }

    @Test
    fun `exchanges a query over a protected socket`() = runBlocking {
        val server = startServer { query -> UpstreamTestData.response(query) }
        var protectedSocket: DatagramSocket? = null
        val upstream = UdpDnsUpstream(
            server = InetSocketAddress("127.0.0.1", server.localPort),
            protector = SocketProtector { socket ->
                protectedSocket = socket
                true
            },
            timeoutMillis = 2000,
        )
        val query = UpstreamTestData.query()

        val response = upstream.exchange(query)

        assertNotNull(protectedSocket)
        assertArrayEquals(UpstreamTestData.response(query), response)
    }

    @Test
    fun `aborts when the socket cannot be protected`() = runBlocking {
        val upstream = UdpDnsUpstream(
            server = InetSocketAddress("127.0.0.1", 9),
            protector = SocketProtector { false },
            timeoutMillis = 200,
        )

        val error = runCatching { upstream.exchange(UpstreamTestData.query()) }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun `times out when the server never answers`() = runBlocking {
        val silent = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        server = silent
        val upstream = UdpDnsUpstream(
            server = InetSocketAddress("127.0.0.1", silent.localPort),
            protector = SocketProtector { true },
            timeoutMillis = 150,
        )

        val error = runCatching { upstream.exchange(UpstreamTestData.query()) }.exceptionOrNull()

        assertTrue(error is SocketTimeoutException)
    }

    @Test
    fun `rejects a response with a mismatched transaction id`() = runBlocking {
        val server = startServer { query ->
            UpstreamTestData.response(
                query,
                transactionId = UpstreamTestData.readUShort(query, 0) xor 0xFFFF,
            )
        }
        val upstream = UdpDnsUpstream(
            server = InetSocketAddress("127.0.0.1", server.localPort),
            protector = SocketProtector { true },
            timeoutMillis = 2000,
        )

        val error = runCatching { upstream.exchange(UpstreamTestData.query()) }.exceptionOrNull()

        assertTrue(error is IOException)
    }
}
