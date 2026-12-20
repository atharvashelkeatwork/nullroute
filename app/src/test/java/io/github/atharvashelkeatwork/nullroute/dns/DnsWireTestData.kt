package io.github.atharvashelkeatwork.nullroute.dns

/**
 * Builders for real DNS/IP wire packets used by the M2 unit tests.
 *
 * Everything here is hand-encoded from the RFC layouts so the production
 * parsers are exercised against actual bytes rather than their own output.
 */
internal object DnsWireTestData {

    val IPV4_CLIENT: ByteArray = byteArrayOf(10, 0, 0, 2)
    val IPV4_RESOLVER: ByteArray = byteArrayOf(10, 111, 222.toByte(), 1)

    val IPV6_CLIENT: ByteArray = ByteArray(16).also {
        it[0] = 0xFD.toByte()
        it[1] = 0x00
        it[2] = 0x01
        it[3] = 0x11
        it[4] = 0x02
        it[5] = 0x22
        it[15] = 2
    }
    val IPV6_RESOLVER: ByteArray = ByteArray(16).also {
        it[0] = 0xFD.toByte()
        it[1] = 0x00
        it[2] = 0x01
        it[3] = 0x11
        it[4] = 0x02
        it[5] = 0x22
        it[15] = 1
    }

    fun encodeName(name: String): ByteArray =
        DnsResponseSynthesizer.encodeName(name.split('.').filter { it.isNotEmpty() })

    fun dnsHeader(
        transactionId: Int,
        flags: Int,
        questionCount: Int = 1,
        answerCount: Int = 0,
    ): ByteArray {
        val header = ByteArray(DnsMessageParser.HEADER_SIZE)
        writeUShort(header, 0, transactionId)
        writeUShort(header, 2, flags)
        writeUShort(header, 4, questionCount)
        writeUShort(header, 6, answerCount)
        return header
    }

    fun question(type: Int = DnsType.A, dnsClass: Int = DnsClass.IN): ByteArray {
        val bytes = ByteArray(4)
        writeUShort(bytes, 0, type)
        writeUShort(bytes, 2, dnsClass)
        return bytes
    }

    fun dnsQuery(
        transactionId: Int = 0x1234,
        name: String = "ads.example.com",
        type: Int = DnsType.A,
        flags: Int = DnsFlags.RD,
    ): ByteArray = concat(dnsHeader(transactionId, flags), encodeName(name), question(type))

    fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }

    /** IPv4 + UDP packet. [options] must be a multiple of four bytes. */
    fun ipv4Udp(
        payload: ByteArray,
        source: ByteArray = IPV4_CLIENT,
        destination: ByteArray = IPV4_RESOLVER,
        sourcePort: Int = 40000,
        destinationPort: Int = 53,
        options: ByteArray = ByteArray(0),
    ): ByteArray {
        require(source.size == 4 && destination.size == 4) { "IPv4 addresses are 4 bytes" }
        require(options.size % 4 == 0) { "IPv4 options are 4-byte aligned" }
        val ipHeaderLength = 20 + options.size
        val udpLength = 8 + payload.size
        val totalLength = ipHeaderLength + udpLength
        val packet = ByteArray(totalLength)

        packet[0] = ((4 shl 4) or (ipHeaderLength / 4)).toByte()
        writeUShort(packet, 2, totalLength)
        writeUShort(packet, 6, 0x4000) // Don't fragment
        packet[8] = 64
        packet[9] = TransportProtocol.UDP.ipNumber.toByte()
        source.copyInto(packet, 12)
        destination.copyInto(packet, 16)
        options.copyInto(packet, 20)
        writeUShort(packet, 10, Checksums.internetChecksum(packet, 0, ipHeaderLength))

        writeUShort(packet, ipHeaderLength, sourcePort)
        writeUShort(packet, ipHeaderLength + 2, destinationPort)
        writeUShort(packet, ipHeaderLength + 4, udpLength)
        payload.copyInto(packet, ipHeaderLength + 8)
        val checksum = Checksums.udpChecksum(
            version = IpVersion.IPV4,
            sourceAddress = source,
            destinationAddress = destination,
            udpPacket = packet,
            offset = ipHeaderLength,
            length = udpLength,
        )
        writeUShort(packet, ipHeaderLength + 6, if (checksum == 0) 0xFFFF else checksum)
        return packet
    }

    /** IPv6 + optional extension headers + UDP packet. */
    fun ipv6Udp(
        payload: ByteArray,
        source: ByteArray = IPV6_CLIENT,
        destination: ByteArray = IPV6_RESOLVER,
        sourcePort: Int = 40000,
        destinationPort: Int = 53,
        extensionHeaders: ByteArray = ByteArray(0),
        firstNextHeader: Int = TransportProtocol.UDP.ipNumber,
    ): ByteArray {
        require(source.size == 16 && destination.size == 16) { "IPv6 addresses are 16 bytes" }
        val udpLength = 8 + payload.size
        val payloadLength = extensionHeaders.size + udpLength
        val packet = ByteArray(40 + payloadLength)

        packet[0] = 0x60
        writeUShort(packet, 4, payloadLength)
        packet[6] = firstNextHeader.toByte()
        packet[7] = 64
        source.copyInto(packet, 8)
        destination.copyInto(packet, 24)
        extensionHeaders.copyInto(packet, 40)

        val udpOffset = 40 + extensionHeaders.size
        writeUShort(packet, udpOffset, sourcePort)
        writeUShort(packet, udpOffset + 2, destinationPort)
        writeUShort(packet, udpOffset + 4, udpLength)
        payload.copyInto(packet, udpOffset + 8)
        val checksum = Checksums.udpChecksum(
            version = IpVersion.IPV6,
            sourceAddress = source,
            destinationAddress = destination,
            udpPacket = packet,
            offset = udpOffset,
            length = udpLength,
        )
        writeUShort(packet, udpOffset + 6, if (checksum == 0) 0xFFFF else checksum)
        return packet
    }

    /** IPv4 + TCP packet with a 20-byte header. */
    fun ipv4Tcp(
        payload: ByteArray,
        source: ByteArray = IPV4_CLIENT,
        destination: ByteArray = IPV4_RESOLVER,
        sourcePort: Int = 40000,
        destinationPort: Int = 53,
        tcpFlags: Int = 0x18, // PSH | ACK
        sequenceNumber: Long = 1000L,
        acknowledgmentNumber: Long = 2000L,
    ): ByteArray {
        require(source.size == 4 && destination.size == 4) { "IPv4 addresses are 4 bytes" }
        val tcpHeaderLength = 20
        val totalLength = 20 + tcpHeaderLength + payload.size
        val packet = ByteArray(totalLength)

        packet[0] = 0x45
        writeUShort(packet, 2, totalLength)
        writeUShort(packet, 6, 0x4000)
        packet[8] = 64
        packet[9] = TransportProtocol.TCP.ipNumber.toByte()
        source.copyInto(packet, 12)
        destination.copyInto(packet, 16)
        writeUShort(packet, 10, Checksums.internetChecksum(packet, 0, 20))

        writeUShort(packet, 20, sourcePort)
        writeUShort(packet, 22, destinationPort)
        writeUInt(packet, 24, sequenceNumber)
        writeUInt(packet, 28, acknowledgmentNumber)
        packet[32] = ((tcpHeaderLength / 4) shl 4).toByte()
        packet[33] = tcpFlags.toByte()
        payload.copyInto(packet, 40)
        return packet
    }

    fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

    fun readUInt(data: ByteArray, index: Int): Long =
        ((data[index].toLong() and 0xFF) shl 24) or
            ((data[index + 1].toLong() and 0xFF) shl 16) or
            ((data[index + 2].toLong() and 0xFF) shl 8) or
            (data[index + 3].toLong() and 0xFF)

    fun writeUShort(target: ByteArray, index: Int, value: Int) {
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
