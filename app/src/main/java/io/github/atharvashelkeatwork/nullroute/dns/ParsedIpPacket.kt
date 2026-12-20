package io.github.atharvashelkeatwork.nullroute.dns

enum class IpVersion(val number: Int) {
    IPV4(4),
    IPV6(6),
}

enum class TransportProtocol(val ipNumber: Int) {
    UDP(17),
    TCP(6),
}

/**
 * Transport payload extracted from a TUN IP packet.
 *
 * [sourceAddress] and [destinationAddress] are 4 bytes for IPv4 and 16 bytes
 * for IPv6. For TCP, [payload] starts at the TCP data offset and may still
 * contain the 2-byte DNS-over-TCP length prefix.
 */
class ParsedIpPacket(
    val ipVersion: IpVersion,
    val protocol: TransportProtocol,
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val payload: ByteArray,
    val tcpSequenceNumber: Long = 0L,
    val tcpAcknowledgmentNumber: Long = 0L,
    val tcpFlags: Int = 0,
)
