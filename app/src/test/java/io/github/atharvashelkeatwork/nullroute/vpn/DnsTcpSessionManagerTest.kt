package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.DnsTcpFraming
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.dns.IpPacketParser
import io.github.atharvashelkeatwork.nullroute.dns.IpVersion
import io.github.atharvashelkeatwork.nullroute.dns.TransportProtocol
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsTcpSessionManagerTest {

    private val query: ByteArray = DnsWireTestData.dnsQuery()
    private val secondQuery: ByteArray = DnsWireTestData.dnsQuery(transactionId = 0x5678, name = "other.example.com")
    private val framedQuery: ByteArray = DnsTcpFraming.frame(query)
    private val dnsResponse: ByteArray = byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x80.toByte())

    private fun request(
        payload: ByteArray = ByteArray(0),
        flags: Int,
        sequence: Long,
        acknowledgment: Long = 0,
        sourcePort: Int = 40000,
    ) = IpPacketParser.parse(
        DnsWireTestData.ipv4Tcp(
            payload = payload,
            tcpFlags = flags,
            sequenceNumber = sequence,
            acknowledgmentNumber = acknowledgment,
            sourcePort = sourcePort,
        ),
    )!!

    private fun handshake(manager: DnsTcpSessionManager, sourcePort: Int = 40000) = runBlocking {
        manager.handle(request(flags = IpTcpResponseBuilder.SYN, sequence = 1000, sourcePort = sourcePort)) {
            error("no data during handshake")
        }
    }

    @Test
    fun `SYN creates a session and answers SYN-ACK`() = runBlocking {
        val manager = DnsTcpSessionManager(initialSequenceNumber = { 5000 })

        val packets = manager.handle(request(flags = IpTcpResponseBuilder.SYN, sequence = 1000)) {
            error("no data during handshake")
        }

        assertEquals(1, packets.size)
        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(IpTcpResponseBuilder.SYN or IpTcpResponseBuilder.ACK, response.tcpFlags)
        assertEquals(5000, response.tcpSequenceNumber)
        assertEquals(1001, response.tcpAcknowledgmentNumber)
        assertEquals(1, manager.sessionCount())
    }

    @Test
    fun `data is framed, answered and acknowledged`() = runBlocking {
        val manager = DnsTcpSessionManager(initialSequenceNumber = { 5000 })
        handshake(manager)
        var calls = 0

        val packets = manager.handle(
            request(framedQuery, IpTcpResponseBuilder.ACK or IpTcpResponseBuilder.PSH, sequence = 1001),
        ) { raw ->
            calls++
            assertArrayEquals(query, raw)
            dnsResponse
        }

        val response = IpPacketParser.parse(packets.single())!!
        assertArrayEquals(DnsTcpFraming.frame(dnsResponse), response.payload)
        assertEquals(IpTcpResponseBuilder.ACK or IpTcpResponseBuilder.PSH, response.tcpFlags)
        assertEquals(5001, response.tcpSequenceNumber)
        assertEquals(1001L + framedQuery.size, response.tcpAcknowledgmentNumber)
        assertEquals(1, calls)
    }

    @Test
    fun `retransmitted SYN reuses the initial sequence number`() = runBlocking {
        val manager = DnsTcpSessionManager(initialSequenceNumber = { 5000 })
        val first = IpPacketParser.parse(
            manager.handle(request(flags = IpTcpResponseBuilder.SYN, sequence = 1000)) {
                error("no data")
            }.single(),
        )!!
        val second = IpPacketParser.parse(
            manager.handle(request(flags = IpTcpResponseBuilder.SYN, sequence = 1000)) {
                error("no data")
            }.single(),
        )!!

        assertEquals(first.tcpSequenceNumber, second.tcpSequenceNumber)
        assertEquals(1, manager.sessionCount())
    }

    @Test
    fun `large answers are split into MTU sized TCP segments`() = runBlocking {
        val manager = DnsTcpSessionManager(initialSequenceNumber = { 5000 })
        handshake(manager)
        val largeResponse = ByteArray(3000)

        val packets = manager.handle(
            request(framedQuery, IpTcpResponseBuilder.ACK, sequence = 1001),
        ) { largeResponse }

        val parsed = packets.map { IpPacketParser.parse(it)!! }
        assertEquals(listOf(1460, 1460, 82), parsed.map { it.payload.size })
        assertEquals(listOf(5001L, 6461L, 7921L), parsed.map { it.tcpSequenceNumber })
        assertEquals(
            DnsTcpFraming.frame(largeResponse).toList(),
            parsed.flatMap { it.payload.toList() },
        )
        assertTrue(packets.all { it.size <= 1500 })
    }

    @Test
    fun `two pipelined queries get two framed answers`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)
        val payload = DnsTcpFraming.frame(query) + DnsTcpFraming.frame(secondQuery)
        val seen = ArrayList<ByteArray>()

        val packets = manager.handle(
            request(payload, IpTcpResponseBuilder.ACK, sequence = 1001),
        ) { raw ->
            seen += raw
            raw
        }

        assertEquals(2, seen.size)
        assertArrayEquals(query, seen[0])
        assertArrayEquals(secondQuery, seen[1])
        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(
            DnsTcpFraming.frame(query).toList() + DnsTcpFraming.frame(secondQuery).toList(),
            response.payload.toList(),
        )
    }

    @Test
    fun `retransmitted data is acknowledged without reprocessing`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)
        var calls = 0
        val respond: suspend (ByteArray) -> ByteArray = { calls++; dnsResponse }

        manager.handle(
            request(framedQuery, IpTcpResponseBuilder.ACK, sequence = 1001),
            respond,
        )
        val retransmission = manager.handle(
            request(framedQuery, IpTcpResponseBuilder.ACK, sequence = 1001),
            respond,
        )

        assertEquals(1, calls)
        val response = IpPacketParser.parse(retransmission.single())!!
        assertEquals(0, response.payload.size)
        assertEquals(IpTcpResponseBuilder.ACK, response.tcpFlags)
    }

    @Test
    fun `future data is acknowledged but not processed`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)
        var calls = 0

        val packets = manager.handle(
            request(framedQuery, IpTcpResponseBuilder.ACK, sequence = 1500),
        ) { calls++; dnsResponse }

        assertEquals(0, calls)
        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(1001, response.tcpAcknowledgmentNumber)
        assertEquals(0, response.payload.size)
    }

    @Test
    fun `incomplete frame is acknowledged without a response`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)
        val partial = framedQuery.copyOfRange(0, framedQuery.size - 1)

        val packets = manager.handle(
            request(partial, IpTcpResponseBuilder.ACK, sequence = 1001),
        ) { error("no complete frame") }

        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(0, response.payload.size)
        assertEquals(1001L + partial.size, response.tcpAcknowledgmentNumber)
    }

    @Test
    fun `FIN closes the session`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)

        val packets = manager.handle(
            request(flags = IpTcpResponseBuilder.FIN or IpTcpResponseBuilder.ACK, sequence = 1001),
        ) { error("no data") }

        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(IpTcpResponseBuilder.FIN or IpTcpResponseBuilder.ACK, response.tcpFlags)
        assertEquals(1002, response.tcpAcknowledgmentNumber)
        assertEquals(0, manager.sessionCount())
    }

    @Test
    fun `unknown connection is reset`() = runBlocking {
        val manager = DnsTcpSessionManager()

        val packets = manager.handle(
            request(ByteArray(0), IpTcpResponseBuilder.ACK, sequence = 77),
        ) { error("no data") }

        val response = IpPacketParser.parse(packets.single())!!
        assertEquals(IpTcpResponseBuilder.RST or IpTcpResponseBuilder.ACK, response.tcpFlags)
        assertEquals(77, response.tcpAcknowledgmentNumber)
    }

    @Test
    fun `RST removes the session`() = runBlocking {
        val manager = DnsTcpSessionManager()
        handshake(manager)

        val packets = manager.handle(
            request(flags = IpTcpResponseBuilder.RST, sequence = 1001),
        ) { error("no data") }

        assertEquals(0, packets.size)
        assertEquals(0, manager.sessionCount())
    }

    @Test
    fun `least recently used session is evicted`() = runBlocking {
        val manager = DnsTcpSessionManager(maxSessions = 1)
        handshake(manager, sourcePort = 40000)
        handshake(manager, sourcePort = 40001)

        assertEquals(1, manager.sessionCount())
    }

    @Test
    fun `idle sessions expire`() = runBlocking {
        var now = 0L
        val manager = DnsTcpSessionManager(sessionTimeoutMillis = 1000, clock = { now })
        handshake(manager, sourcePort = 40000)

        now = 1000
        handshake(manager, sourcePort = 40001)

        assertEquals(1, manager.sessionCount())
    }

    @Test
    fun `IPv6 handshake answers with swapped addresses`() = runBlocking {
        val manager = DnsTcpSessionManager(initialSequenceNumber = { 9 })
        val request = IpPacketParser.parse(
            VpnTestData.ipv6Tcp(ByteArray(0), tcpFlags = IpTcpResponseBuilder.SYN, sequenceNumber = 100),
        )!!

        val response = IpPacketParser.parse(manager.handle(request) { error("no data") }.single())!!

        assertEquals(IpVersion.IPV6, response.ipVersion)
        assertEquals(TransportProtocol.TCP, response.protocol)
        assertArrayEquals(request.destinationAddress, response.sourceAddress)
        assertArrayEquals(request.sourceAddress, response.destinationAddress)
        assertEquals(9, response.tcpSequenceNumber)
        assertEquals(101, response.tcpAcknowledgmentNumber)
        assertTrue(response.tcpFlags and IpTcpResponseBuilder.SYN != 0)
    }
}
