package io.github.atharvashelkeatwork.nullroute.dns

/** A DNS query extracted from a TUN IP packet. */
class DnsTunPacket(
    val ipPacket: ParsedIpPacket,
    val query: DnsQuery,
    val dnsMessage: ByteArray,
) {
    val transport: TransportProtocol get() = ipPacket.protocol
}

/** End-to-end TUN buffer -> IP -> UDP/TCP -> DNS query pipeline. */
object DnsTunPacketParser {

    fun parse(buffer: ByteArray, length: Int = buffer.size): DnsTunPacket? {
        val ipPacket = IpPacketParser.parse(buffer, length) ?: return null
        val dnsMessage = when (ipPacket.protocol) {
            TransportProtocol.UDP -> ipPacket.payload
            TransportProtocol.TCP -> DnsTcpFraming.extractMessage(ipPacket.payload) ?: return null
        }
        val query = DnsMessageParser.parse(dnsMessage) ?: return null
        if (query.isResponse) return null
        return DnsTunPacket(ipPacket = ipPacket, query = query, dnsMessage = dnsMessage)
    }
}
