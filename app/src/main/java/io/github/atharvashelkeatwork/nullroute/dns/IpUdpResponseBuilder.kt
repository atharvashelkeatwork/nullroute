package io.github.atharvashelkeatwork.nullroute.dns

/**
 * Builds a UDP IP response for a request parsed from the TUN.
 *
 * Source/destination addresses and ports are swapped, the IPv4 header
 * checksum is filled in, and the UDP checksum is computed over the correct
 * IPv4 or IPv6 pseudo-header.
 */
object IpUdpResponseBuilder {

    private const val DEFAULT_TTL = 64
    private const val IPV4_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val UDP_HEADER = 8

    fun buildUdpResponse(request: ParsedIpPacket, dnsPayload: ByteArray): ByteArray? {
        if (request.protocol != TransportProtocol.UDP) return null
        return when (request.ipVersion) {
            IpVersion.IPV4 -> buildIpv4(request, dnsPayload)
            IpVersion.IPV6 -> buildIpv6(request, dnsPayload)
        }
    }

    private fun buildIpv4(request: ParsedIpPacket, dnsPayload: ByteArray): ByteArray {
        val udpLength = UDP_HEADER + dnsPayload.size
        val totalLength = IPV4_HEADER + udpLength
        val packet = ByteArray(totalLength)

        packet[0] = 0x45 // IPv4, 5-word header
        writeUShort(packet, 2, totalLength)
        writeUShort(packet, 6, 0x4000) // Don't fragment
        packet[8] = DEFAULT_TTL.toByte()
        packet[9] = TransportProtocol.UDP.ipNumber.toByte()
        request.destinationAddress.copyInto(packet, 12)
        request.sourceAddress.copyInto(packet, 16)
        writeUShort(packet, 10, Checksums.internetChecksum(packet, 0, IPV4_HEADER))

        writeUShort(packet, IPV4_HEADER, request.destinationPort)
        writeUShort(packet, IPV4_HEADER + 2, request.sourcePort)
        writeUShort(packet, IPV4_HEADER + 4, udpLength)
        dnsPayload.copyInto(packet, IPV4_HEADER + UDP_HEADER)

        val checksum = Checksums.udpChecksum(
            version = IpVersion.IPV4,
            sourceAddress = request.destinationAddress,
            destinationAddress = request.sourceAddress,
            udpPacket = packet,
            offset = IPV4_HEADER,
            length = udpLength,
        )
        writeUShort(packet, IPV4_HEADER + 6, if (checksum == 0) 0xFFFF else checksum)
        return packet
    }

    private fun buildIpv6(request: ParsedIpPacket, dnsPayload: ByteArray): ByteArray {
        val udpLength = UDP_HEADER + dnsPayload.size
        val packet = ByteArray(IPV6_HEADER + udpLength)

        packet[0] = 0x60 // IPv6
        writeUShort(packet, 4, udpLength)
        packet[6] = TransportProtocol.UDP.ipNumber.toByte()
        packet[7] = DEFAULT_TTL.toByte()
        request.destinationAddress.copyInto(packet, 8)
        request.sourceAddress.copyInto(packet, 24)

        writeUShort(packet, IPV6_HEADER, request.destinationPort)
        writeUShort(packet, IPV6_HEADER + 2, request.sourcePort)
        writeUShort(packet, IPV6_HEADER + 4, udpLength)
        dnsPayload.copyInto(packet, IPV6_HEADER + UDP_HEADER)

        val checksum = Checksums.udpChecksum(
            version = IpVersion.IPV6,
            sourceAddress = request.destinationAddress,
            destinationAddress = request.sourceAddress,
            udpPacket = packet,
            offset = IPV6_HEADER,
            length = udpLength,
        )
        writeUShort(packet, IPV6_HEADER + 6, if (checksum == 0) 0xFFFF else checksum)
        return packet
    }

    private fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }
}
