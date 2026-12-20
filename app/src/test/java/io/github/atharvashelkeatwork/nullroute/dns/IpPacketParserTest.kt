package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IpPacketParserTest {

    private val dnsPayload = DnsWireTestData.dnsQuery()

    @Test
    fun `parses IPv4 UDP`() {
        val packet = DnsWireTestData.ipv4Udp(dnsPayload)

        val parsed = IpPacketParser.parse(packet)!!

        assertEquals(IpVersion.IPV4, parsed.ipVersion)
        assertEquals(TransportProtocol.UDP, parsed.protocol)
        assertArrayEquals(DnsWireTestData.IPV4_CLIENT, parsed.sourceAddress)
        assertArrayEquals(DnsWireTestData.IPV4_RESOLVER, parsed.destinationAddress)
        assertEquals(40000, parsed.sourcePort)
        assertEquals(53, parsed.destinationPort)
        assertArrayEquals(dnsPayload, parsed.payload)
    }

    @Test
    fun `parses IPv6 UDP`() {
        val packet = DnsWireTestData.ipv6Udp(dnsPayload)

        val parsed = IpPacketParser.parse(packet)!!

        assertEquals(IpVersion.IPV6, parsed.ipVersion)
        assertEquals(TransportProtocol.UDP, parsed.protocol)
        assertArrayEquals(DnsWireTestData.IPV6_CLIENT, parsed.sourceAddress)
        assertArrayEquals(DnsWireTestData.IPV6_RESOLVER, parsed.destinationAddress)
        assertArrayEquals(dnsPayload, parsed.payload)
    }

    @Test
    fun `skips IPv6 hop by hop extension headers`() {
        val extension = ByteArray(8)
        extension[0] = TransportProtocol.UDP.ipNumber.toByte() // next header
        extension[1] = 0 // 8-byte header
        val packet = DnsWireTestData.ipv6Udp(
            dnsPayload,
            extensionHeaders = extension,
            firstNextHeader = 0,
        )

        val parsed = IpPacketParser.parse(packet)!!

        assertEquals(TransportProtocol.UDP, parsed.protocol)
        assertArrayEquals(dnsPayload, parsed.payload)
    }

    @Test
    fun `parses IPv4 TCP payload`() {
        val tcpPayload = DnsTcpFraming.frame(dnsPayload)
        val packet = DnsWireTestData.ipv4Tcp(tcpPayload)

        val parsed = IpPacketParser.parse(packet)!!

        assertEquals(TransportProtocol.TCP, parsed.protocol)
        assertArrayEquals(tcpPayload, parsed.payload)
        assertEquals(1000L, parsed.tcpSequenceNumber)
        assertEquals(2000L, parsed.tcpAcknowledgmentNumber)
        assertEquals(0x18, parsed.tcpFlags)
    }

    @Test
    fun `rejects IPv4 fragments`() {
        val packet = DnsWireTestData.ipv4Udp(dnsPayload)

        DnsWireTestData.writeUShort(packet, 6, 0x2000) // more fragments
        assertNull(IpPacketParser.parse(packet))

        DnsWireTestData.writeUShort(packet, 6, 0x0001) // fragment offset 1
        assertNull(IpPacketParser.parse(packet))
    }

    @Test
    fun `rejects IPv6 fragments`() {
        val fragment = ByteArray(8)
        fragment[0] = TransportProtocol.UDP.ipNumber.toByte()
        DnsWireTestData.writeUShort(fragment, 2, 0x0001) // offset 0, more fragments
        val packet = DnsWireTestData.ipv6Udp(
            dnsPayload,
            extensionHeaders = fragment,
            firstNextHeader = 44,
        )

        assertNull(IpPacketParser.parse(packet))
    }

    @Test
    fun `rejects unsupported transport protocols`() {
        val packet = DnsWireTestData.ipv4Udp(dnsPayload)
        packet[9] = 1 // ICMP

        assertNull(IpPacketParser.parse(packet))
    }

    @Test
    fun `rejects truncated or oversized lengths`() {
        assertNull(IpPacketParser.parse(ByteArray(0)))
        assertNull(IpPacketParser.parse(ByteArray(19)))

        val packet = DnsWireTestData.ipv4Udp(dnsPayload)
        assertNull(IpPacketParser.parse(packet, packet.size - 1))
        assertNull(IpPacketParser.parse(packet, packet.size + 1))
    }

    @Test
    fun `rejects a UDP length larger than the datagram`() {
        val packet = DnsWireTestData.ipv4Udp(dnsPayload)
        DnsWireTestData.writeUShort(packet, 24, 0xFFFF)

        assertNull(IpPacketParser.parse(packet))
    }

    @Test
    fun `handles IPv4 options`() {
        val options = byteArrayOf(1, 0, 0, 0) // NOP padding
        val packet = DnsWireTestData.ipv4Udp(dnsPayload, options = options)

        val parsed = IpPacketParser.parse(packet)!!

        assertArrayEquals(dnsPayload, parsed.payload)
    }

    @Test
    fun `never throws on random input`() {
        val random = java.util.Random(7)
        repeat(500) {
            val bytes = ByteArray(random.nextInt(120))
            random.nextBytes(bytes)
            IpPacketParser.parse(bytes)
        }
    }
}
