package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.IpPacketParser
import io.github.atharvashelkeatwork.nullroute.dns.IpUdpResponseBuilder
import io.github.atharvashelkeatwork.nullroute.dns.ParsedIpPacket
import io.github.atharvashelkeatwork.nullroute.dns.TransportProtocol

/** Packets to write back to the TUN plus the outcomes they were built from. */
data class TunEngineResult(
    val packets: List<ByteArray>,
    val outcomes: List<QueryOutcome>,
) {
    companion object {
        val EMPTY = TunEngineResult(emptyList(), emptyList())
    }
}

/**
 * Pure-Kotlin glue between the TUN buffer and the DNS pipeline.
 *
 * UDP queries become one UDP/IP response. TCP queries go through
 * [DnsTcpSessionManager] so handshakes, retransmissions and DNS-over-TCP
 * framing are handled; malformed packets are dropped instead of crashing the
 * reader loop.
 */
class DnsTunEngine(
    private val processor: DnsQueryProcessor,
    private val tcpSessions: DnsTcpSessionManager = DnsTcpSessionManager(),
) {

    suspend fun handle(
        packet: ByteArray,
        length: Int = packet.size,
        resolve: UpstreamResolver,
    ): TunEngineResult {
        val request = IpPacketParser.parse(packet, length) ?: return TunEngineResult.EMPTY
        return when (request.protocol) {
            TransportProtocol.UDP -> handleUdp(request, resolve)
            TransportProtocol.TCP -> handleTcp(request, resolve)
        }
    }

    private suspend fun handleUdp(
        request: ParsedIpPacket,
        resolve: UpstreamResolver,
    ): TunEngineResult {
        val query = DnsMessageParser.parse(request.payload) ?: return TunEngineResult.EMPTY
        if (query.isResponse) return TunEngineResult.EMPTY

        val outcome = processor.process(query, request.payload, resolve)
        val response = IpUdpResponseBuilder.buildUdpResponse(request, outcome.response)
            ?: return TunEngineResult.EMPTY
        return TunEngineResult(packets = listOf(response), outcomes = listOf(outcome))
    }

    private suspend fun handleTcp(
        request: ParsedIpPacket,
        resolve: UpstreamResolver,
    ): TunEngineResult {
        val outcomes = ArrayList<QueryOutcome>(1)
        val packets = tcpSessions.handle(request) respond@{ rawQuery ->
            val query = DnsMessageParser.parse(rawQuery) ?: return@respond null
            if (query.isResponse) return@respond null
            val outcome = processor.process(query, rawQuery, resolve)
            outcomes += outcome
            outcome.response
        }
        return TunEngineResult(packets = packets, outcomes = outcomes)
    }
}
