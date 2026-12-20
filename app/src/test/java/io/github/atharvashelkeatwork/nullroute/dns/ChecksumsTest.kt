package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertEquals
import org.junit.Test

class ChecksumsTest {

    @Test
    fun `internet checksum of zeroed data is 0xFFFF`() {
        assertEquals(0xFFFF, Checksums.internetChecksum(ByteArray(20)))
    }

    @Test
    fun `odd length data pads the trailing byte`() {
        // 0x0102 + 0x0300 = 0x0402, one's complement = 0xFBFD.
        assertEquals(0xFBFD, Checksums.internetChecksum(byteArrayOf(0x01, 0x02, 0x03)))
    }

    @Test
    fun `IPv4 header checksum verifies to zero`() {
        val packet = DnsWireTestData.ipv4Udp(DnsWireTestData.dnsQuery())

        assertEquals(0, Checksums.internetChecksum(packet, 0, 20))
    }

    @Test
    fun `IPv4 UDP checksum verifies to zero`() {
        val packet = DnsWireTestData.ipv4Udp(DnsWireTestData.dnsQuery())
        val udpLength = packet.size - 20

        assertEquals(
            0,
            Checksums.udpChecksum(
                version = IpVersion.IPV4,
                sourceAddress = DnsWireTestData.IPV4_CLIENT,
                destinationAddress = DnsWireTestData.IPV4_RESOLVER,
                udpPacket = packet,
                offset = 20,
                length = udpLength,
            ),
        )
    }

    @Test
    fun `IPv6 UDP checksum verifies to zero`() {
        val packet = DnsWireTestData.ipv6Udp(DnsWireTestData.dnsQuery())
        val udpLength = packet.size - 40

        assertEquals(
            0,
            Checksums.udpChecksum(
                version = IpVersion.IPV6,
                sourceAddress = DnsWireTestData.IPV6_CLIENT,
                destinationAddress = DnsWireTestData.IPV6_RESOLVER,
                udpPacket = packet,
                offset = 40,
                length = udpLength,
            ),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects address sizes that do not match the IP version`() {
        Checksums.udpChecksum(
            version = IpVersion.IPV4,
            sourceAddress = ByteArray(16),
            destinationAddress = ByteArray(4),
            udpPacket = ByteArray(8),
        )
    }
}
