package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.Checksums
import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.DnsResponseSynthesizer
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.dns.IpPacketParser
import io.github.atharvashelkeatwork.nullroute.dns.IpVersion
import io.github.atharvashelkeatwork.nullroute.dns.TransportProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IpTcpResponseBuilderTest {

    private val queryBytes: ByteArray = DnsWireTestData.dnsQuery()
    private val dnsResponse: ByteArray =
        DnsResponseSynthesizer.synthesize(DnsMessageParser.parse(queryBytes)!!)

    @Test
    fun `IPv4 SYN-ACK swaps endpoints and carries sequence numbers`() {
        val request = IpPacketParser.parse(
            DnsWireTestData.ipv4Tcp(queryBytes, tcpFlags = IpTcpResponseBuilder.SYN, sequenceNumber = 42),
        )!!

        val response = IpTcpResponseBuilder.build(
            request = request,
            sequenceNumber = 1000,
            acknowledgmentNumber = 43,
            flags = IpTcpResponseBuilder.SYN or IpTcpResponseBuilder.ACK,
        )!!
        val parsed = IpPacketParser.parse(response)!!

        assertEquals(IpVersion.IPV4, parsed.ipVersion)
        assertEquals(TransportProtocol.TCP, parsed.protocol)
        assertArrayEquals(request.destinationAddress, parsed.sourceAddress)
        assertArrayEquals(request.sourceAddress, parsed.destinationAddress)
        assertEquals(request.destinationPort, parsed.sourcePort)
        assertEquals(request.sourcePort, parsed.destinationPort)
        assertEquals(1000, parsed.tcpSequenceNumber)
        assertEquals(43, parsed.tcpAcknowledgmentNumber)
        assertEquals(IpTcpResponseBuilder.SYN or IpTcpResponseBuilder.ACK, parsed.tcpFlags)
        assertEquals(0, parsed.payload.size)
    }

    @Test
    fun `IPv4 response checksums verify to zero`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Tcp(queryBytes))!!

        val response = IpTcpResponseBuilder.build(
            request, 1000, 2000, IpTcpResponseBuilder.ACK or IpTcpResponseBuilder.PSH, dnsResponse,
        )!!
        val parsed = IpPacketParser.parse(response)!!

        assertEquals(0, Checksums.internetChecksum(response, 0, 20))
        assertEquals(
            0,
            Checksums.tcpChecksum(
                version = IpVersion.IPV4,
                sourceAddress = parsed.sourceAddress,
                destinationAddress = parsed.destinationAddress,
                tcpPacket = response,
                offset = 20,
                length = response.size - 20,
            ),
        )
        assertArrayEquals(dnsResponse, parsed.payload)
    }

    @Test
    fun `IPv6 response checksums verify to zero`() {
        val request = IpPacketParser.parse(VpnTestData.ipv6Tcp(queryBytes))!!

        val response = IpTcpResponseBuilder.build(
            request, 7, 8, IpTcpResponseBuilder.ACK or IpTcpResponseBuilder.PSH, dnsResponse,
        )!!
        val parsed = IpPacketParser.parse(response)!!

        assertEquals(IpVersion.IPV6, parsed.ipVersion)
        assertArrayEquals(request.destinationAddress, parsed.sourceAddress)
        assertArrayEquals(request.sourceAddress, parsed.destinationAddress)
        assertEquals(7, parsed.tcpSequenceNumber)
        assertEquals(8, parsed.tcpAcknowledgmentNumber)
        assertArrayEquals(dnsResponse, parsed.payload)
        assertEquals(
            0,
            Checksums.tcpChecksum(
                version = IpVersion.IPV6,
                sourceAddress = parsed.sourceAddress,
                destinationAddress = parsed.destinationAddress,
                tcpPacket = response,
                offset = 40,
                length = response.size - 40,
            ),
        )
    }

    @Test
    fun `flags are written verbatim`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Tcp(queryBytes))!!

        val parsed = IpPacketParser.parse(
            IpTcpResponseBuilder.build(
                request, 1, 2, IpTcpResponseBuilder.FIN or IpTcpResponseBuilder.ACK,
            )!!,
        )!!

        assertEquals(IpTcpResponseBuilder.FIN or IpTcpResponseBuilder.ACK, parsed.tcpFlags)
    }

    @Test
    fun `sequence numbers are truncated to 32 bits`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Tcp(queryBytes))!!

        val parsed = IpPacketParser.parse(
            IpTcpResponseBuilder.build(request, 0x1_0000_0005L, 0x2_0000_0009L, IpTcpResponseBuilder.ACK)!!,
        )!!

        assertEquals(5, parsed.tcpSequenceNumber)
        assertEquals(9, parsed.tcpAcknowledgmentNumber)
    }

    @Test
    fun `returns null for a UDP request`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Udp(queryBytes))!!

        assertNull(IpTcpResponseBuilder.build(request, 1, 2, IpTcpResponseBuilder.ACK))
    }

    @Test
    fun `returns null when the segment cannot fit an IP length field`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Tcp(queryBytes))!!

        assertNull(
            IpTcpResponseBuilder.build(
                request = request,
                sequenceNumber = 1,
                acknowledgmentNumber = 2,
                flags = IpTcpResponseBuilder.ACK,
                payload = ByteArray(0xFFFF),
            ),
        )
    }
}
