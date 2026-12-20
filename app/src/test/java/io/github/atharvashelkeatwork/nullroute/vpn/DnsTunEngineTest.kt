package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.DnsResponseSynthesizer
import io.github.atharvashelkeatwork.nullroute.dns.DnsTcpFraming
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.dns.IpPacketParser
import io.github.atharvashelkeatwork.nullroute.upstream.UpstreamResolution
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsTunEngineTest {

    private val queryBytes: ByteArray = DnsWireTestData.dnsQuery(name = "ads.example.com")
    private val query = DnsMessageParser.parse(queryBytes)!!

    private fun engine(blocked: List<String> = listOf("ads.example.com")): DnsTunEngine =
        DnsTunEngine(
            DnsQueryProcessor(
                filterEngine = VpnTestData.filterEngine(blocked = blocked),
            ),
        )

    @Test
    fun `blocked UDP query becomes a valid IP response`() = runBlocking {
        val result = engine().handle(DnsWireTestData.ipv4Udp(queryBytes)) {
            error("a blocked domain must never reach the upstream")
        }

        assertEquals(1, result.packets.size)
        assertTrue(result.outcomes.single() is QueryOutcome.Blocked)

        val response = IpPacketParser.parse(result.packets.single())!!
        val dns = DnsMessageParser.parse(response.payload)!!
        assertTrue(dns.isResponse)
        assertEquals(query.transactionId, dns.transactionId)
        assertEquals(query.question, dns.question)
    }

    @Test
    fun `allowed UDP query forwards the upstream answer`() = runBlocking {
        val upstreamAnswer = DnsResponseSynthesizer.synthesize(query)

        val result = engine(blocked = emptyList()).handle(DnsWireTestData.ipv4Udp(queryBytes)) {
            UpstreamResolution.Success(upstreamAnswer, source = "fake-doh")
        }

        assertTrue(result.outcomes.single() is QueryOutcome.Allowed)
        val response = IpPacketParser.parse(result.packets.single())!!
        assertArrayEquals(upstreamAnswer, response.payload)
    }

    @Test
    fun `upstream failure still produces a SERVFAIL response`() = runBlocking {
        val result = engine(blocked = emptyList()).handle(DnsWireTestData.ipv4Udp(queryBytes)) {
            UpstreamResolution.Failure(attemptedSources = listOf("doh", "udp"))
        }

        assertTrue(result.outcomes.single() is QueryOutcome.Failed)
        val response = IpPacketParser.parse(result.packets.single())!!
        val dns = DnsMessageParser.parse(response.payload)!!
        assertEquals(DnsFlags.RCODE_SERVFAIL, dns.rcode)
        assertTrue(dns.isResponse)
    }

    @Test
    fun `malformed packets are dropped`() = runBlocking {
        assertEquals(
            TunEngineResult.EMPTY.packets.size,
            engine().handle(ByteArray(3)) { error("never") }.packets.size,
        )
        assertEquals(
            0,
            engine().handle(DnsWireTestData.ipv4Udp(byteArrayOf(1, 2, 3))) { error("never") }.packets.size,
        )
    }

    @Test
    fun `DNS responses injected into the tun are ignored`() = runBlocking {
        val injected = DnsResponseSynthesizer.synthesize(query)

        val result = engine().handle(DnsWireTestData.ipv4Udp(injected)) {
            error("a response is not a query")
        }

        assertEquals(0, result.packets.size)
        assertEquals(0, result.outcomes.size)
    }

    @Test
    fun `TCP handshake and data round-trip`() = runBlocking {
        val tunEngine = engine()

        val synAck = tunEngine.handle(
            DnsWireTestData.ipv4Tcp(
                ByteArray(0),
                tcpFlags = IpTcpResponseBuilder.SYN,
                sequenceNumber = 1000,
            ),
        ) { error("no data during handshake") }
        val synAckParsed = IpPacketParser.parse(synAck.packets.single())!!
        assertEquals(IpTcpResponseBuilder.SYN or IpTcpResponseBuilder.ACK, synAckParsed.tcpFlags)

        val data = DnsWireTestData.ipv4Tcp(
            payload = DnsTcpFraming.frame(queryBytes),
            tcpFlags = IpTcpResponseBuilder.ACK,
            sequenceNumber = 1001,
            acknowledgmentNumber = synAckParsed.tcpSequenceNumber + 1,
        )
        val result = tunEngine.handle(data) { raw ->
            UpstreamResolution.Success(
                DnsResponseSynthesizer.synthesize(DnsMessageParser.parse(raw)!!),
                source = "fake",
            )
        }

        assertEquals(1, result.outcomes.size)
        assertTrue(result.outcomes.single() is QueryOutcome.Blocked)
        val response = IpPacketParser.parse(result.packets.single())!!
        val dns = DnsMessageParser.parse(DnsTcpFraming.extractMessage(response.payload)!!)!!
        assertEquals(query.transactionId, dns.transactionId)
        assertTrue(dns.isResponse)
    }

    @Test
    fun `TCP segment with malformed DNS is acknowledged without a response`() = runBlocking {
        val tunEngine = engine()
        tunEngine.handle(
            DnsWireTestData.ipv4Tcp(ByteArray(0), tcpFlags = IpTcpResponseBuilder.SYN, sequenceNumber = 1000),
        ) { error("no data during handshake") }

        val result = tunEngine.handle(
            DnsWireTestData.ipv4Tcp(
                payload = DnsTcpFraming.frame(byteArrayOf(1, 2, 3)),
                tcpFlags = IpTcpResponseBuilder.ACK,
                sequenceNumber = 1001,
            ),
        ) { error("malformed DNS must not resolve") }

        val response = IpPacketParser.parse(result.packets.single())!!
        assertEquals(0, response.payload.size)
        assertEquals(0, result.outcomes.size)
    }
}
