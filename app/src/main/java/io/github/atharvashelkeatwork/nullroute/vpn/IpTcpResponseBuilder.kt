package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.Checksums
import io.github.atharvashelkeatwork.nullroute.dns.IpVersion
import io.github.atharvashelkeatwork.nullroute.dns.ParsedIpPacket
import io.github.atharvashelkeatwork.nullroute.dns.TransportProtocol

/**
 * Builds TCP/IP packets from the DNS server back to the client.
 *
 * Addresses and ports are swapped from the request, IPv4 header and TCP
 * checksums are filled in, and sequence/acknowledgment numbers are supplied by
 * the caller ([DnsTcpSessionManager] keeps the per-connection state).
 */
object IpTcpResponseBuilder {

    const val FIN = 0x01
    const val SYN = 0x02
    const val RST = 0x04
    const val PSH = 0x08
    const val ACK = 0x10

    private const val IPV4_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val TCP_HEADER = 20
    private const val HOP_LIMIT = 64
    private const val WINDOW_SIZE = 65535
    private const val DONTCARE_CHECKSUM = 0xFFFF

    fun build(
        request: ParsedIpPacket,
        sequenceNumber: Long,
        acknowledgmentNumber: Long,
        flags: Int,
        payload: ByteArray = ByteArray(0),
    ): ByteArray? {
        if (request.protocol != TransportProtocol.TCP) return null
        val tcpLength = TCP_HEADER + payload.size
        if (tcpLength > 0xFFFF) return null
        return when (request.ipVersion) {
            IpVersion.IPV4 -> buildIpv4(request, sequenceNumber, acknowledgmentNumber, flags, payload)
            IpVersion.IPV6 -> buildIpv6(request, sequenceNumber, acknowledgmentNumber, flags, payload)
        }
    }

    private fun buildIpv4(
        request: ParsedIpPacket,
        sequenceNumber: Long,
        acknowledgmentNumber: Long,
        flags: Int,
        payload: ByteArray,
    ): ByteArray? {
        val tcpLength = TCP_HEADER + payload.size
        val totalLength = IPV4_HEADER + tcpLength
        if (totalLength > 0xFFFF) return null

        val packet = ByteArray(totalLength)
        packet[0] = 0x45 // IPv4, 5-word header
        writeUShort(packet, 2, totalLength)
        writeUShort(packet, 6, 0x4000) // Don't fragment
        packet[8] = HOP_LIMIT.toByte()
        packet[9] = TransportProtocol.TCP.ipNumber.toByte()
        request.destinationAddress.copyInto(packet, 12)
        request.sourceAddress.copyInto(packet, 16)
        writeUShort(packet, 10, Checksums.internetChecksum(packet, 0, IPV4_HEADER))

        writeTcpHeader(packet, IPV4_HEADER, request, sequenceNumber, acknowledgmentNumber, flags, payload)
        val checksum = Checksums.tcpChecksum(
            version = IpVersion.IPV4,
            sourceAddress = request.destinationAddress,
            destinationAddress = request.sourceAddress,
            tcpPacket = packet,
            offset = IPV4_HEADER,
            length = tcpLength,
        )
        writeUShort(packet, IPV4_HEADER + 16, if (checksum == 0) DONTCARE_CHECKSUM else checksum)
        return packet
    }

    private fun buildIpv6(
        request: ParsedIpPacket,
        sequenceNumber: Long,
        acknowledgmentNumber: Long,
        flags: Int,
        payload: ByteArray,
    ): ByteArray {
        val tcpLength = TCP_HEADER + payload.size
        val packet = ByteArray(IPV6_HEADER + tcpLength)

        packet[0] = 0x60 // IPv6
        writeUShort(packet, 4, tcpLength)
        packet[6] = TransportProtocol.TCP.ipNumber.toByte()
        packet[7] = HOP_LIMIT.toByte()
        request.destinationAddress.copyInto(packet, 8)
        request.sourceAddress.copyInto(packet, 24)

        writeTcpHeader(packet, IPV6_HEADER, request, sequenceNumber, acknowledgmentNumber, flags, payload)
        val checksum = Checksums.tcpChecksum(
            version = IpVersion.IPV6,
            sourceAddress = request.destinationAddress,
            destinationAddress = request.sourceAddress,
            tcpPacket = packet,
            offset = IPV6_HEADER,
            length = tcpLength,
        )
        writeUShort(packet, IPV6_HEADER + 16, if (checksum == 0) DONTCARE_CHECKSUM else checksum)
        return packet
    }

    private fun writeTcpHeader(
        target: ByteArray,
        offset: Int,
        request: ParsedIpPacket,
        sequenceNumber: Long,
        acknowledgmentNumber: Long,
        flags: Int,
        payload: ByteArray,
    ) {
        writeUShort(target, offset, request.destinationPort)
        writeUShort(target, offset + 2, request.sourcePort)
        writeUInt(target, offset + 4, sequenceNumber)
        writeUInt(target, offset + 8, acknowledgmentNumber)
        target[offset + 12] = ((TCP_HEADER / 4) shl 4).toByte()
        target[offset + 13] = flags.toByte()
        writeUShort(target, offset + 14, WINDOW_SIZE)
        // Checksum (+16) is filled by the caller once the payload is in place.
        payload.copyInto(target, offset + TCP_HEADER)
    }

    private fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }

    private fun writeUInt(target: ByteArray, index: Int, value: Long) {
        target[index] = (value ushr 24).toByte()
        target[index + 1] = (value ushr 16).toByte()
        target[index + 2] = (value ushr 8).toByte()
        target[index + 3] = value.toByte()
    }
}
