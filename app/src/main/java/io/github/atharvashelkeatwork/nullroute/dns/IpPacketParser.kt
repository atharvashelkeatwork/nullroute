package io.github.atharvashelkeatwork.nullroute.dns

/**
 * Parses IPv4/IPv6 UDP and TCP packets from TUN buffers without native code.
 *
 * Only the first fragment of a datagram is accepted; fragments that do not
 * contain the transport header are dropped because they cannot be filtered
 * reliably.
 */
object IpPacketParser {

    private const val IPV4_MIN_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val UDP_HEADER = 8
    private const val TCP_MIN_HEADER = 20
    private const val MAX_EXTENSION_HEADERS = 8

    fun parse(buffer: ByteArray, length: Int = buffer.size): ParsedIpPacket? {
        if (length <= 0 || length > buffer.size) return null
        return when ((buffer[0].toInt() ushr 4) and 0x0F) {
            4 -> parseIpv4(buffer, length)
            6 -> parseIpv6(buffer, length)
            else -> null
        }
    }

    private fun parseIpv4(buffer: ByteArray, length: Int): ParsedIpPacket? {
        if (length < IPV4_MIN_HEADER) return null
        val headerLength = (buffer[0].toInt() and 0x0F) * 4
        if (headerLength < IPV4_MIN_HEADER || headerLength > length) return null

        val totalLength = readUShort(buffer, 2)
        if (totalLength < headerLength || totalLength > length) return null

        val fragmentField = readUShort(buffer, 6)
        val moreFragments = fragmentField and 0x2000 != 0
        val fragmentOffset = fragmentField and 0x1FFF
        if (fragmentOffset != 0 || moreFragments) return null

        val protocol = buffer[9].toInt() and 0xFF
        val source = buffer.copyOfRange(12, 16)
        val destination = buffer.copyOfRange(16, 20)
        return parseTransport(
            version = IpVersion.IPV4,
            protocolNumber = protocol,
            source = source,
            destination = destination,
            buffer = buffer,
            transportOffset = headerLength,
            available = totalLength - headerLength,
        )
    }

    private fun parseIpv6(buffer: ByteArray, length: Int): ParsedIpPacket? {
        if (length < IPV6_HEADER) return null
        val payloadLength = readUShort(buffer, 4)
        val totalLength = if (payloadLength == 0) length else IPV6_HEADER + payloadLength
        if (totalLength > length) return null

        val source = buffer.copyOfRange(8, 24)
        val destination = buffer.copyOfRange(24, 40)

        var nextHeader = buffer[6].toInt() and 0xFF
        var offset = IPV6_HEADER
        var remaining = totalLength - IPV6_HEADER
        var extensionCount = 0

        while (nextHeader == 0 || nextHeader == 43 || nextHeader == 44 || nextHeader == 51 || nextHeader == 60) {
            if (++extensionCount > MAX_EXTENSION_HEADERS) return null
            when (nextHeader) {
                44 -> { // Fragment header
                    if (remaining < 8) return null
                    val fragmentField = readUShort(buffer, offset + 2)
                    val fragmentOffset = fragmentField ushr 3
                    val moreFragments = fragmentField and 0x1 != 0
                    if (fragmentOffset != 0 || moreFragments) return null
                    nextHeader = buffer[offset].toInt() and 0xFF
                    offset += 8
                    remaining -= 8
                }

                51 -> { // Authentication header
                    if (remaining < 8) return null
                    val headerLength = ((buffer[offset + 1].toInt() and 0xFF) + 2) * 4
                    if (headerLength > remaining) return null
                    nextHeader = buffer[offset].toInt() and 0xFF
                    offset += headerLength
                    remaining -= headerLength
                }

                else -> { // Hop-by-hop, routing, destination options
                    if (remaining < 8) return null
                    val headerLength = ((buffer[offset + 1].toInt() and 0xFF) + 1) * 8
                    if (headerLength > remaining) return null
                    nextHeader = buffer[offset].toInt() and 0xFF
                    offset += headerLength
                    remaining -= headerLength
                }
            }
        }

        return parseTransport(
            version = IpVersion.IPV6,
            protocolNumber = nextHeader,
            source = source,
            destination = destination,
            buffer = buffer,
            transportOffset = offset,
            available = remaining,
        )
    }

    private fun parseTransport(
        version: IpVersion,
        protocolNumber: Int,
        source: ByteArray,
        destination: ByteArray,
        buffer: ByteArray,
        transportOffset: Int,
        available: Int,
    ): ParsedIpPacket? = when (protocolNumber) {
        TransportProtocol.UDP.ipNumber -> parseUdp(
            version, source, destination, buffer, transportOffset, available,
        )

        TransportProtocol.TCP.ipNumber -> parseTcp(
            version, source, destination, buffer, transportOffset, available,
        )

        else -> null
    }

    private fun parseUdp(
        version: IpVersion,
        source: ByteArray,
        destination: ByteArray,
        buffer: ByteArray,
        offset: Int,
        available: Int,
    ): ParsedIpPacket? {
        if (available < UDP_HEADER) return null
        val sourcePort = readUShort(buffer, offset)
        val destinationPort = readUShort(buffer, offset + 2)
        val udpLength = readUShort(buffer, offset + 4)
        if (udpLength < UDP_HEADER || udpLength > available) return null
        val payload = buffer.copyOfRange(offset + UDP_HEADER, offset + udpLength)
        return ParsedIpPacket(
            ipVersion = version,
            protocol = TransportProtocol.UDP,
            sourceAddress = source,
            destinationAddress = destination,
            sourcePort = sourcePort,
            destinationPort = destinationPort,
            payload = payload,
        )
    }

    private fun parseTcp(
        version: IpVersion,
        source: ByteArray,
        destination: ByteArray,
        buffer: ByteArray,
        offset: Int,
        available: Int,
    ): ParsedIpPacket? {
        if (available < TCP_MIN_HEADER) return null
        val sourcePort = readUShort(buffer, offset)
        val destinationPort = readUShort(buffer, offset + 2)
        val sequenceNumber = readUInt(buffer, offset + 4)
        val acknowledgmentNumber = readUInt(buffer, offset + 8)
        val dataOffset = (buffer[offset + 12].toInt() ushr 4) * 4
        if (dataOffset < TCP_MIN_HEADER || dataOffset > available) return null
        val flags = buffer[offset + 13].toInt() and 0xFF
        val payload = buffer.copyOfRange(offset + dataOffset, offset + available)
        return ParsedIpPacket(
            ipVersion = version,
            protocol = TransportProtocol.TCP,
            sourceAddress = source,
            destinationAddress = destination,
            sourcePort = sourcePort,
            destinationPort = destinationPort,
            payload = payload,
            tcpSequenceNumber = sequenceNumber,
            tcpAcknowledgmentNumber = acknowledgmentNumber,
            tcpFlags = flags,
        )
    }

    private fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

    private fun readUInt(data: ByteArray, index: Int): Long =
        ((data[index].toLong() and 0xFF) shl 24) or
            ((data[index + 1].toLong() and 0xFF) shl 16) or
            ((data[index + 2].toLong() and 0xFF) shl 8) or
            (data[index + 3].toLong() and 0xFF)
}
