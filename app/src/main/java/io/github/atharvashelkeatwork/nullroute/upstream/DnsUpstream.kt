package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One upstream DNS server: DoH endpoint or UDP resolver. */
interface DnsUpstream {
    /** Stable identifier used in logs and failure reports. */
    val label: String

    /** Sends [query] and returns the raw DNS response, or throws on failure. */
    suspend fun exchange(query: ByteArray): ByteArray
}

/** DNS-over-HTTPS upstream. */
class DohUpstream(
    private val url: String,
    private val transport: DohTransport,
) : DnsUpstream {
    override val label: String = url

    override suspend fun exchange(query: ByteArray): ByteArray = transport.post(url, query)
}

/**
 * Protects an upstream socket from being routed back into the VPN.
 *
 * On Android this is implemented by protecting the socket through the
 * platform VPN service; unit tests
 * use a recording fake.
 */
fun interface SocketProtector {
    /** @return true when the socket was successfully excluded from the VPN. */
    fun protect(socket: DatagramSocket): Boolean
}

/**
 * Plain-UDP DNS upstream used as the last-resort fallback.
 *
 * The socket is protected before any packet is sent; if protection fails the
 * exchange is aborted rather than risking a routing loop.
 */
class UdpDnsUpstream(
    private val server: InetSocketAddress,
    private val protector: SocketProtector,
    private val timeoutMillis: Int = UpstreamDnsClient.DEFAULT_TIMEOUT_MS.toInt(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val socketFactory: () -> DatagramSocket = { DatagramSocket() },
) : DnsUpstream {

    override val label: String = "udp://${server.address.hostAddress}:${server.port}"

    override suspend fun exchange(query: ByteArray): ByteArray = withContext(ioDispatcher) {
        val socket = socketFactory()
        try {
            if (!protector.protect(socket)) {
                throw IOException("Could not protect upstream UDP socket from the VPN")
            }
            socket.soTimeout = timeoutMillis.coerceAtLeast(1)
            socket.send(DatagramPacket(query, query.size, server))

            val buffer = ByteArray(MAX_DNS_RESPONSE_SIZE)
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            val response = buffer.copyOf(packet.length)
            if (!DnsResponseValidator.matches(query, response)) {
                throw IOException("UDP upstream $label returned a mismatched DNS response")
            }
            response
        } finally {
            socket.close()
        }
    }

    companion object {
        /** Large enough for EDNS0 responses without fragmenting on typical paths. */
        const val MAX_DNS_RESPONSE_SIZE = 4096
    }
}
