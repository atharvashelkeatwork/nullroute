package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsTunPacketParserTest {

    private val queryBytes = DnsWireTestData.dnsQuery(
        transactionId = 0x0102,
        name = "ads.example.com",
    )

    @Test
    fun `extracts a DNS query from IPv4 UDP`() {
        val packet = DnsTunPacketParser.parse(DnsWireTestData.ipv4Udp(queryBytes))!!

        assertEquals(TransportProtocol.UDP, packet.transport)
        assertEquals(0x0102, packet.query.transactionId)
        assertEquals("ads.example.com", packet.query.question.name)
        assertArrayEquals(queryBytes, packet.dnsMessage)
    }

    @Test
    fun `extracts a DNS query from IPv6 UDP`() {
        val packet = DnsTunPacketParser.parse(DnsWireTestData.ipv6Udp(queryBytes))!!

        assertEquals(TransportProtocol.UDP, packet.transport)
        assertEquals("ads.example.com", packet.query.question.name)
    }

    @Test
    fun `extracts a length prefixed DNS query from TCP`() {
        val framed = DnsTcpFraming.frame(queryBytes)

        val packet = DnsTunPacketParser.parse(DnsWireTestData.ipv4Tcp(framed))!!

        assertEquals(TransportProtocol.TCP, packet.transport)
        assertEquals(0x0102, packet.query.transactionId)
        assertArrayEquals(queryBytes, packet.dnsMessage)
    }

    @Test
    fun `rejects incomplete TCP framing`() {
        assertNull(DnsTunPacketParser.parse(DnsWireTestData.ipv4Tcp(byteArrayOf(0x00, 0x10, 0x01))))
    }

    @Test
    fun `rejects DNS responses`() {
        val response = DnsResponseSynthesizer.synthesize(DnsMessageParser.parse(queryBytes)!!)

        assertNull(DnsTunPacketParser.parse(DnsWireTestData.ipv4Udp(response)))
    }

    @Test
    fun `rejects non DNS payloads and malformed packets`() {
        assertNull(DnsTunPacketParser.parse(DnsWireTestData.ipv4Udp(byteArrayOf(1, 2, 3))))
        assertNull(DnsTunPacketParser.parse(ByteArray(3)))
    }
}
