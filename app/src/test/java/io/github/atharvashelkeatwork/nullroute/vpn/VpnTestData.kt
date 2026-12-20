package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.DnsQuery
import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.filter.DomainFilterEngine
import io.github.atharvashelkeatwork.nullroute.filter.FilterRuleSet
import io.github.atharvashelkeatwork.nullroute.filter.ImmutableSafeAllowlist

/** Shared builders for the M4 VPN tests. */
internal object VpnTestData {

    fun filterEngine(
        blocked: List<String> = emptyList(),
        safe: List<String> = emptyList(),
        userBlocked: List<String> = emptyList(),
        userAllowed: List<String> = emptyList(),
    ): DomainFilterEngine = DomainFilterEngine(
        FilterRuleSet(
            safeAllowlist = ImmutableSafeAllowlist.fromLines(safe.asSequence()),
            blocklistRules = blocked,
            userBlocklistRules = userBlocked,
            userAllowlistRules = userAllowed,
        ),
    )

    fun query(name: String = "ads.example.com", type: Int = DnsType.A): DnsQuery =
        DnsMessageParser.parse(DnsWireTestData.dnsQuery(name = name, type = type))!!

    /** IPv6 + TCP packet with a 20-byte header (checksum left at zero). */
    fun ipv6Tcp(
        payload: ByteArray,
        source: ByteArray = DnsWireTestData.IPV6_CLIENT,
        destination: ByteArray = DnsWireTestData.IPV6_RESOLVER,
        sourcePort: Int = 40000,
        destinationPort: Int = 53,
        tcpFlags: Int = 0x18, // PSH | ACK
        sequenceNumber: Long = 1000L,
        acknowledgmentNumber: Long = 2000L,
    ): ByteArray {
        require(source.size == 16 && destination.size == 16) { "IPv6 addresses are 16 bytes" }
        val tcpLength = 20 + payload.size
        val packet = ByteArray(40 + tcpLength)
        packet[0] = 0x60
        writeUShort(packet, 4, tcpLength)
        packet[6] = 6 // TCP
        packet[7] = 64
        source.copyInto(packet, 8)
        destination.copyInto(packet, 24)

        writeUShort(packet, 40, sourcePort)
        writeUShort(packet, 42, destinationPort)
        writeUInt(packet, 44, sequenceNumber)
        writeUInt(packet, 48, acknowledgmentNumber)
        packet[52] = ((20 / 4) shl 4).toByte()
        packet[53] = tcpFlags.toByte()
        payload.copyInto(packet, 60)
        return packet
    }

    fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }

    fun writeUInt(target: ByteArray, index: Int, value: Long) {
        target[index] = (value ushr 24).toByte()
        target[index + 1] = (value ushr 16).toByte()
        target[index + 2] = (value ushr 8).toByte()
        target[index + 3] = value.toByte()
    }
}
