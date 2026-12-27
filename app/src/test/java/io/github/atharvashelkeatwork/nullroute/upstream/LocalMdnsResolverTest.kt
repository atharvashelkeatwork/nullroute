package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsResponseSynthesizer
import java.net.DatagramPacket
import java.net.DatagramSocket
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** mDNS encoding/parsing, interface selection, literal bypass and caching. */
class LocalMdnsResolverTest {

    // --- pure helpers ---------------------------------------------------------

    @Test
    fun `literal IPv4 parsing is strict`() {
        assertArrayEquals(byteArrayOf(10, 0, 0, 5), LocalMdnsResolver.parseIpv4Literal("10.0.0.5"))
        assertNull(LocalMdnsResolver.parseIpv4Literal("10.0.0.256"))
        assertNull(LocalMdnsResolver.parseIpv4Literal("10.0.0"))
        assertNull(LocalMdnsResolver.parseIpv4Literal("hp-homeserver.local"))
        assertNull(LocalMdnsResolver.parseIpv4Literal("10.0.0.x"))
    }

    @Test
    fun `private IPv4 ranges are recognized`() {
        assertTrue(LocalMdnsResolver.isPrivateIpv4("10.250.81.211"))
        assertTrue(LocalMdnsResolver.isPrivateIpv4("172.20.0.1"))
        assertTrue(LocalMdnsResolver.isPrivateIpv4("172.31.255.255"))
        assertTrue(LocalMdnsResolver.isPrivateIpv4("192.168.43.1"))
        assertFalse(LocalMdnsResolver.isPrivateIpv4("172.32.0.1"))
        assertFalse(LocalMdnsResolver.isPrivateIpv4("8.8.8.8"))
        assertFalse(LocalMdnsResolver.isPrivateIpv4("224.0.0.251"))
    }

    @Test
    fun `hotspot interfaces win and tunnel and cellular interfaces are excluded`() {
        val candidates = listOf(
            InterfaceCandidate("wlan0", up = true, loopback = false, ipv4Addresses = listOf("192.168.1.9")),
            InterfaceCandidate("tun0", up = true, loopback = false, ipv4Addresses = listOf("10.111.222.2")),
            InterfaceCandidate("rmnet_data0", up = true, loopback = false, ipv4Addresses = listOf("10.0.0.2")),
            InterfaceCandidate("ccmni0", up = true, loopback = false, ipv4Addresses = listOf("10.0.0.3")),
            InterfaceCandidate("swlan0", up = true, loopback = false, ipv4Addresses = listOf("10.250.81.1")),
            InterfaceCandidate("ap0", up = true, loopback = false, ipv4Addresses = listOf("192.168.43.1")),
            InterfaceCandidate("lo", up = true, loopback = true, ipv4Addresses = listOf("127.0.0.1")),
            InterfaceCandidate("eth0", up = true, loopback = false, ipv4Addresses = listOf("8.8.8.8")),
            InterfaceCandidate("wlan1", up = false, loopback = false, ipv4Addresses = listOf("192.168.1.10")),
        )
        assertEquals(
            listOf("swlan0", "ap0", "wlan0"),
            LocalMdnsResolver.selectLocalInterfaceNames(candidates),
        )
    }

    @Test
    fun `query encoding sets QU bit in QCLASS`() {
        val query = LocalMdnsResolver.encodeMdnsQuery("hp-homeserver.local", 0x1234)
        assertEquals(0x12, query[0].toInt() and 0xFF)
        assertEquals(0x34, query[1].toInt() and 0xFF)
        assertEquals(0, query[2].toInt() and 0xFF) // flags: no RD
        assertEquals(1, readUShort(query, 4)) // QDCOUNT
        assertEquals(0, readUShort(query, 6)) // ANCOUNT
        val qtypeAt = query.size - 4
        assertEquals(1, readUShort(query, qtypeAt)) // QTYPE A
        assertEquals(0x8001, readUShort(query, qtypeAt + 2)) // QCLASS IN + QU bit
    }

    @Test
    fun `answer parsing finds the A record through compression`() {
        val packet = buildMdnsResponse(
            txid = 0xBEEF,
            name = "hp-homeserver.local",
            ip = byteArrayOf(10, 0xFA.toByte(), 81, 0xD3.toByte()),
        )
        assertEquals(
            "10.250.81.211",
            LocalMdnsResolver.parseMdnsAAnswer(packet, 0xBEEF, "hp-homeserver.local"),
        )
        assertEquals(
            "10.250.81.211",
            LocalMdnsResolver.parseMdnsAAnswer(packet, 0xBEEF, "HP-HomeServer.local"),
        )
    }

    @Test
    fun `answer parsing rejects wrong id, wrong name and non-responses`() {
        val packet = buildMdnsResponse(txId(), "hp-homeserver.local", byteArrayOf(10, 0, 0, 9))
        assertNull(LocalMdnsResolver.parseMdnsAAnswer(packet, txId() + 1, "hp-homeserver.local"))
        assertNull(LocalMdnsResolver.parseMdnsAAnswer(packet, txId(), "other.local"))

        val queryPacket = LocalMdnsResolver.encodeMdnsQuery("hp-homeserver.local", txId())
        assertNull(LocalMdnsResolver.parseMdnsAAnswer(queryPacket, txId(), "hp-homeserver.local"))
    }

    // --- resolver behaviour with a fake socket --------------------------------

    private class FakeMdnsSocket(
        private val responder: (ByteArray) -> ByteArray,
        private val events: MutableList<String>,
    ) : DatagramSocket() {
        var sentQuery: ByteArray? = null

        override fun send(packet: DatagramPacket) {
            events += "send"
            sentQuery = packet.data.copyOf(packet.length)
        }

        override fun receive(packet: DatagramPacket) {
            val answer = responder(sentQuery ?: error("receive before send"))
            System.arraycopy(answer, 0, packet.data, packet.offset, answer.size)
            packet.setLength(answer.size)
        }
    }

    @Test
    fun `literal IPv4 target bypasses sockets entirely`() = runBlocking {
        var socketsCreated = 0
        val resolver = LocalMdnsResolver(
            protector = SocketProtector { true },
            socketFactory = { socketsCreated++; error("socket must not be created") },
        )
        assertEquals("10.250.81.211", resolver.resolve("10.250.81.211"))
        assertEquals(0, socketsCreated)
    }

    @Test
    fun `mDNS name resolves over a protected socket and caches for 30s`() = runBlocking {
        val events = mutableListOf<String>()
        var socketsCreated = 0
        var now = 100_000L
        val resolver = LocalMdnsResolver(
            protector = SocketProtector { _ -> events += "protect"; true },
            clock = { now },
            socketFactory = {
                socketsCreated++
                FakeMdnsSocket(
                    responder = { sent ->
                        val txid = readUShort(sent, 0)
                        buildMdnsResponse(
                            txid = txid,
                            name = "hp-homeserver.local",
                            ip = byteArrayOf(10, 0xFA.toByte(), 81, 0xD3.toByte()),
                        )
                    },
                    events = events,
                )
            },
            interfaceNamesProvider = { listOf("fake0") }, // getByName -> null, unbound
        )

        assertEquals("10.250.81.211", resolver.resolve("hp-homeserver.local"))
        assertEquals(1, socketsCreated)
        assertEquals(listOf("protect", "send"), events.take(2))

        // Cached: second resolve within TTL must not open another socket.
        assertEquals("10.250.81.211", resolver.resolve("hp-homeserver.local"))
        assertEquals(1, socketsCreated)

        // After TTL expiry the LAN is queried again.
        now += 31_000L
        assertEquals("10.250.81.211", resolver.resolve("hp-homeserver.local"))
        assertEquals(2, socketsCreated)

        // Explicit clear (network change / settings change) also re-queries.
        resolver.clearCache()
        assertEquals("10.250.81.211", resolver.resolve("hp-homeserver.local"))
        assertEquals(3, socketsCreated)
    }

    @Test
    fun `unprotected socket aborts resolution`() = runBlocking {
        var socketsCreated = 0
        val resolver = LocalMdnsResolver(
            protector = SocketProtector { false },
            socketFactory = {
                socketsCreated++
                FakeMdnsSocket(
                    responder = { sent ->
                        buildMdnsResponse(readUShort(sent, 0), "hp-homeserver.local", byteArrayOf(10, 0, 0, 9))
                    },
                    events = mutableListOf(),
                )
            },
            interfaceNamesProvider = { listOf("fake0") },
        )
        assertNull(resolver.resolve("hp-homeserver.local"))
        assertEquals(1, socketsCreated)
    }

    // --- helpers ---------------------------------------------------------------

    private fun txId(): Int = 0x4242

    private fun buildMdnsResponse(txid: Int, name: String, ip: ByteArray): ByteArray {
        val qname = DnsResponseSynthesizer.encodeName(name.split('.'))
        val question = ByteArray(qname.size + 4)
        qname.copyInto(question)
        writeUShort(question, qname.size, 1) // QTYPE A
        writeUShort(question, qname.size + 2, 0x8001) // QCLASS + QU

        val answer = ByteArray(2 + 2 + 2 + 4 + 2 + ip.size)
        writeUShort(answer, 0, 0xC00C) // compression pointer to question name
        writeUShort(answer, 2, 1) // TYPE A
        writeUShort(answer, 4, 0x8001) // CLASS IN + cache-flush bit
        writeUInt(answer, 6, 120)
        writeUShort(answer, 10, ip.size)
        ip.copyInto(answer, 12)

        val packet = ByteArray(12 + question.size + answer.size)
        writeUShort(packet, 0, txid)
        writeUShort(packet, 2, 0x8400) // QR + AA + RA
        writeUShort(packet, 4, 1) // QDCOUNT
        writeUShort(packet, 6, 1) // ANCOUNT
        question.copyInto(packet, 12)
        answer.copyInto(packet, 12 + question.size)
        return packet
    }

    private fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

    private fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }

    private fun writeUInt(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 24).toByte()
        target[index + 1] = (value ushr 16).toByte()
        target[index + 2] = (value ushr 8).toByte()
        target[index + 3] = value.toByte()
    }
}
