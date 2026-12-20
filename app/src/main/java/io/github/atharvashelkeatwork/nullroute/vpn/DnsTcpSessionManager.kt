package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.DnsTcpFraming
import io.github.atharvashelkeatwork.nullroute.dns.IpVersion
import io.github.atharvashelkeatwork.nullroute.dns.ParsedIpPacket
import io.github.atharvashelkeatwork.nullroute.dns.TransportProtocol
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Identifies one DNS-over-TCP connection: client/server address and port pair. */
data class TcpSessionKey(
    val ipVersion: IpVersion,
    val clientAddress: List<Byte>,
    val clientPort: Int,
    val serverPort: Int,
) {
    companion object {
        fun of(request: ParsedIpPacket): TcpSessionKey = TcpSessionKey(
            ipVersion = request.ipVersion,
            clientAddress = request.sourceAddress.toList(),
            clientPort = request.sourcePort,
            serverPort = request.destinationPort,
        )
    }
}

/**
 * Minimal, pure-Kotlin DNS-over-TCP endpoint state machine.
 *
 * Clients only use TCP for DNS when a UDP answer was truncated, so this
 * handles the handshake, in-order data, retransmissions and FIN without ever
 * growing unbounded: sessions expire after [sessionTimeoutMillis] and the
 * least recently used session is evicted past [maxSessions].
 *
 * [respond] receives one complete length-prefixed DNS message and returns the
 * DNS response (or null to drop it). It runs while the session lock is held,
 * which serializes TCP queries but keeps the state trivially consistent.
 */
class DnsTcpSessionManager(
    private val maxSessions: Int = DEFAULT_MAX_SESSIONS,
    private val sessionTimeoutMillis: Long = DEFAULT_SESSION_TIMEOUT_MS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val initialSequenceNumber: (TcpSessionKey) -> Long = { DEFAULT_INITIAL_SEQUENCE },
) {

    init {
        require(maxSessions > 0) { "maxSessions must be positive" }
        require(sessionTimeoutMillis > 0) { "sessionTimeoutMillis must be positive" }
    }

    private class Session(
        var serverNextSequence: Long,
        var clientNextSequence: Long,
        var lastActivityMillis: Long,
    )

    private val sessions = LinkedHashMap<TcpSessionKey, Session>(16, 0.75f, true)
    private val mutex = Mutex()

    suspend fun handle(
        request: ParsedIpPacket,
        respond: suspend (ByteArray) -> ByteArray?,
    ): List<ByteArray> = mutex.withLock {
        if (request.protocol != TransportProtocol.TCP) return@withLock emptyList()

        val key = TcpSessionKey.of(request)
        val flags = request.tcpFlags
        val sequence = request.tcpSequenceNumber and SEQUENCE_MASK
        expireIdleSessions()

        when {
            flags and IpTcpResponseBuilder.RST != 0 -> {
                sessions.remove(key)
                emptyList()
            }

            flags and IpTcpResponseBuilder.SYN != 0 -> {
                // A retransmitted SYN reuses the original ISN so the client's
                // already-sent ACK keeps matching our sequence space.
                val existing = sessions[key]
                val initial = existing?.let { it.serverNextSequence - 1 }
                    ?: (initialSequenceNumber(key) and SEQUENCE_MASK)
                if (existing == null) {
                    sessions[key] = Session(
                        serverNextSequence = next(initial, 1),
                        clientNextSequence = next(sequence, 1),
                        lastActivityMillis = clock(),
                    )
                    trimToLimit()
                }
                listOfNotNull(
                    IpTcpResponseBuilder.build(
                        request = request,
                        sequenceNumber = initial and SEQUENCE_MASK,
                        acknowledgmentNumber = next(sequence, 1),
                        flags = IpTcpResponseBuilder.SYN or IpTcpResponseBuilder.ACK,
                    ),
                )
            }

            else -> {
                val session = sessions[key]
                    ?: return@withLock listOfNotNull(
                        IpTcpResponseBuilder.build(
                            request = request,
                            sequenceNumber = 0,
                            acknowledgmentNumber = sequence,
                            flags = IpTcpResponseBuilder.RST or IpTcpResponseBuilder.ACK,
                        ),
                    )
                session.lastActivityMillis = clock()

                if (flags and IpTcpResponseBuilder.FIN != 0) {
                    sessions.remove(key)
                    return@withLock listOfNotNull(
                        IpTcpResponseBuilder.build(
                            request = request,
                            sequenceNumber = session.serverNextSequence,
                            acknowledgmentNumber = next(sequence, 1),
                            flags = IpTcpResponseBuilder.FIN or IpTcpResponseBuilder.ACK,
                        ),
                    )
                }

                val payload = request.payload
                if (payload.isEmpty()) return@withLock emptyList()

                val delta = (sequence - session.clientNextSequence) and SEQUENCE_MASK
                val data: ByteArray = when {
                    delta == 0L -> payload
                    delta < HALF_SEQUENCE ->
                        // Future segment: re-acknowledge what we expect next.
                        return@withLock listOfNotNull(acknowledge(request, session))

                    else -> {
                        // Retransmission: trim the bytes we already processed.
                        val overlap = MODULUS - delta
                        if (overlap >= payload.size) {
                            return@withLock listOfNotNull(acknowledge(request, session))
                        }
                        payload.copyOfRange(overlap.toInt(), payload.size)
                    }
                }
                session.clientNextSequence = next(sequence, payload.size)

                val framedResponses = ArrayList<ByteArray>()
                var offset = 0
                while (true) {
                    val length = DnsTcpFraming.messageLength(data, offset) ?: break
                    if (length == 0 || offset + DnsTcpFraming.LENGTH_PREFIX_SIZE + length > data.size) break
                    val message = data.copyOfRange(
                        offset + DnsTcpFraming.LENGTH_PREFIX_SIZE,
                        offset + DnsTcpFraming.LENGTH_PREFIX_SIZE + length,
                    )
                    offset += DnsTcpFraming.LENGTH_PREFIX_SIZE + length
                    respond(message)?.let { framedResponses += DnsTcpFraming.frame(it) }
                }

                val responsePayload = concat(framedResponses)
                val maxSegment = maxSegmentPayload(request)
                val responses = ArrayList<ByteArray>(2)
                if (responsePayload.isEmpty()) {
                    responses += IpTcpResponseBuilder.build(
                        request = request,
                        sequenceNumber = session.serverNextSequence,
                        acknowledgmentNumber = session.clientNextSequence,
                        flags = IpTcpResponseBuilder.ACK,
                    ) ?: return@withLock emptyList()
                } else {
                    // Large TCP DNS answers must be split into MTU-sized
                    // segments; the TUN would drop an oversized packet.
                    var offset = 0
                    while (offset < responsePayload.size) {
                        val end = minOf(offset + maxSegment, responsePayload.size)
                        val packet = IpTcpResponseBuilder.build(
                            request = request,
                            sequenceNumber = next(session.serverNextSequence, offset),
                            acknowledgmentNumber = session.clientNextSequence,
                            flags = IpTcpResponseBuilder.ACK or
                                (if (end == responsePayload.size) IpTcpResponseBuilder.PSH else 0),
                            payload = responsePayload.copyOfRange(offset, end),
                        ) ?: break
                        responses += packet
                        offset = end
                    }
                }
                session.serverNextSequence = next(session.serverNextSequence, responsePayload.size)
                responses
            }
        }
    }

    /** Number of live sessions (for diagnostics and tests). */
    suspend fun sessionCount(): Int = mutex.withLock { sessions.size }

    /** Largest TCP payload that still fits one IP packet on the TUN. */
    private fun maxSegmentPayload(request: ParsedIpPacket): Int {
        val headers = when (request.ipVersion) {
            IpVersion.IPV4 -> IPV4_HEADER_SIZE + TCP_HEADER_SIZE
            IpVersion.IPV6 -> IPV6_HEADER_SIZE + TCP_HEADER_SIZE
        }
        return (VpnTunConfig.MTU - headers).coerceAtLeast(MIN_SEGMENT_PAYLOAD)
    }

    private fun acknowledge(request: ParsedIpPacket, session: Session): ByteArray? =
        IpTcpResponseBuilder.build(
            request = request,
            sequenceNumber = session.serverNextSequence,
            acknowledgmentNumber = session.clientNextSequence,
            flags = IpTcpResponseBuilder.ACK,
        )

    private fun expireIdleSessions() {
        val now = clock()
        val iterator = sessions.values.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().lastActivityMillis >= sessionTimeoutMillis) iterator.remove()
        }
    }

    private fun trimToLimit() {
        val iterator = sessions.entries.iterator()
        while (sessions.size > maxSessions && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }

    private fun next(value: Long, increment: Int): Long =
        (value + increment) and SEQUENCE_MASK

    private fun concat(parts: List<ByteArray>): ByteArray {
        if (parts.isEmpty()) return ByteArray(0)
        val out = ByteArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }

    companion object {
        const val DEFAULT_MAX_SESSIONS = 64
        const val DEFAULT_SESSION_TIMEOUT_MS = 30_000L
        const val DEFAULT_INITIAL_SEQUENCE = 1000L

        const val SEQUENCE_MASK = 0xFFFF_FFFFL
        const val HALF_SEQUENCE = 0x8000_0000L
        const val MODULUS = 0x1_0000_0000L

        private const val IPV4_HEADER_SIZE = 20
        private const val IPV6_HEADER_SIZE = 40
        private const val TCP_HEADER_SIZE = 20
        private const val MIN_SEGMENT_PAYLOAD = 64
    }
}
