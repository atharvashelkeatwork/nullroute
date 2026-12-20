package com.adshield.app.dns

/**
 * One's-complement internet checksum (RFC 1071) plus the UDP pseudo-header
 * variants for IPv4 and IPv6.
 */
object Checksums {

    fun internetChecksum(
        data: ByteArray,
        offset: Int = 0,
        length: Int = data.size - offset,
        initialSum: Int = 0,
    ): Int {
        require(offset >= 0 && length >= 0 && offset + length <= data.size)
        var sum = initialSum
        var index = offset
        val end = offset + length
        while (index + 1 < end) {
            sum += ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
            index += 2
        }
        if (index < end) {
            sum += (data[index].toInt() and 0xFF) shl 8
        }
        while (sum ushr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    /**
     * UDP checksum over the pseudo-header and [length] bytes of [udpPacket].
     *
     * A return value of 0 means the computed checksum is zero; callers that
     * transmit must write `0xFFFF` instead (0 means "no checksum" in IPv4).
     */
    fun udpChecksum(
        version: IpVersion,
        sourceAddress: ByteArray,
        destinationAddress: ByteArray,
        udpPacket: ByteArray,
        offset: Int = 0,
        length: Int = udpPacket.size - offset,
    ): Int {
        val pseudoHeader = pseudoHeader(version, sourceAddress, destinationAddress, length)
        var sum = 0
        var index = 0
        while (index + 1 < pseudoHeader.size) {
            sum += ((pseudoHeader[index].toInt() and 0xFF) shl 8) or
                (pseudoHeader[index + 1].toInt() and 0xFF)
            index += 2
        }
        return internetChecksum(udpPacket, offset, length, sum)
    }

    private fun pseudoHeader(
        version: IpVersion,
        sourceAddress: ByteArray,
        destinationAddress: ByteArray,
        udpLength: Int,
    ): ByteArray {
        val addressSize = when (version) {
            IpVersion.IPV4 -> 4
            IpVersion.IPV6 -> 16
        }
        require(sourceAddress.size == addressSize) { "Bad source address size" }
        require(destinationAddress.size == addressSize) { "Bad destination address size" }
        require(udpLength in 0..0xFFFF) { "UDP length does not fit the pseudo-header" }

        val header = ByteArray(if (version == IpVersion.IPV4) 12 else 40)
        sourceAddress.copyInto(header, 0)
        destinationAddress.copyInto(header, addressSize)
        if (version == IpVersion.IPV4) {
            header[9] = TransportProtocol.UDP.ipNumber.toByte()
            header[10] = (udpLength ushr 8).toByte()
            header[11] = udpLength.toByte()
        } else {
            header[32] = (udpLength ushr 24).toByte()
            header[33] = (udpLength ushr 16).toByte()
            header[34] = (udpLength ushr 8).toByte()
            header[35] = udpLength.toByte()
            header[39] = TransportProtocol.UDP.ipNumber.toByte()
        }
        return header
    }
}
