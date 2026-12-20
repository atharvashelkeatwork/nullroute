package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IpUdpResponseBuilderTest {

    private val dnsQueryBytes: ByteArray = DnsWireTestData.dnsQuery()
    private val dnsQuery: DnsQuery = DnsMessageParser.parse(dnsQueryBytes)!!
    private val dnsResponse: ByteArray = DnsResponseSynthesizer.synthesize(dnsQuery)

    @Test
    fun `IPv4 response swaps addresses and ports`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Udp(dnsQueryBytes))!!

        val response = IpUdpResponseBuilder.buildUdpResponse(request, dnsResponse)!!
        val parsed = IpPacketParser.parse(response)!!

        assertEquals(IpVersion.IPV4, parsed.ipVersion)
        assertEquals(TransportProtocol.UDP, parsed.protocol)
        assertArrayEquals(request.destinationAddress, parsed.sourceAddress)
        assertArrayEquals(request.sourceAddress, parsed.destinationAddress)
        assertEquals(request.destinationPort, parsed.sourcePort)
        assertEquals(request.sourcePort, parsed.destinationPort)
        assertArrayEquals(dnsResponse, parsed.payload)

        // Both checksums must verify to zero when recomputed in place.
        assertEquals(0, Checksums.internetChecksum(response, 0, 20))
        assertEquals(
            0,
            Checksums.udpChecksum(
                version = IpVersion.IPV4,
                sourceAddress = parsed.sourceAddress,
                destinationAddress = parsed.destinationAddress,
                udpPacket = response,
                offset = 20,
                length = response.size - 20,
            ),
        )
    }

    @Test
    fun `IPv6 response swaps addresses and ports`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv6Udp(dnsQueryBytes))!!

        val response = IpUdpResponseBuilder.buildUdpResponse(request, dnsResponse)!!
        val parsed = IpPacketParser.parse(response)!!

        assertEquals(IpVersion.IPV6, parsed.ipVersion)
        assertArrayEquals(request.destinationAddress, parsed.sourceAddress)
        assertArrayEquals(request.sourceAddress, parsed.destinationAddress)
        assertEquals(request.destinationPort, parsed.sourcePort)
        assertEquals(request.sourcePort, parsed.destinationPort)
        assertArrayEquals(dnsResponse, parsed.payload)

        assertEquals(
            0,
            Checksums.udpChecksum(
                version = IpVersion.IPV6,
                sourceAddress = parsed.sourceAddress,
                destinationAddress = parsed.destinationAddress,
                udpPacket = response,
                offset = 40,
                length = response.size - 40,
            ),
        )
    }

    @Test
    fun `response payload is a valid DNS message`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Udp(dnsQueryBytes))!!
        val response = IpUdpResponseBuilder.buildUdpResponse(request, dnsResponse)!!
        val parsed = IpPacketParser.parse(response)!!

        val parsedDns = DnsMessageParser.parse(parsed.payload)!!

        assertEquals(dnsQuery.transactionId, parsedDns.transactionId)
        assertEquals(dnsQuery.question, parsedDns.question)
    }

    @Test
    fun `returns null for TCP requests`() {
        val request = IpPacketParser.parse(DnsWireTestData.ipv4Tcp(ByteArray(0)))!!

        assertNull(IpUdpResponseBuilder.buildUdpResponse(request, dnsResponse))
    }
}
