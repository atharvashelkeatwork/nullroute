package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsClass
import io.github.atharvashelkeatwork.nullroute.dns.DnsResponseSynthesizer
import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Snapshot of one network interface used for local-interface selection. */
data class InterfaceCandidate(
    val name: String,
    val up: Boolean,
    val loopback: Boolean,
    val ipv4Addresses: List<String>,
)

/**
 * Resolves a `.local` mDNS hostname to an IPv4 address on the phone's local
 * networks — including when the phone itself is the Mobile Hotspot AP, where
 * the Wi-Fi client interface is off and only `swlan*`/`ap*` interfaces exist.
 *
 * Every socket is passed through [SocketProtector] (`VpnService.protect`) so
 * queries never loop into the VPN TUN. The mDNS QU bit (QCLASS `0x8001`) is
 * set per RFC 6762 so responders unicast their answer straight to our
 * socket's source address, which avoids multicast-receive locks that hotspot
 * interfaces often reject. Successful answers are cached for
 * [CACHE_TTL_MILLIS]; call [clearCache] on network changes / setting changes.
 */
class LocalMdnsResolver(
    private val protector: SocketProtector,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val socketFactory: () -> DatagramSocket = { MulticastSocket() },
    private val interfaceNamesProvider: () -> List<String> = {
        selectLocalInterfaceNames(currentInterfaceCandidates())
    },
) {

    @Volatile private var cachedHost: String? = null
    @Volatile private var cachedIp: String? = null
    @Volatile private var cachedExpiresAtMillis: Long = 0L

    /** Drops any cached answer; the next resolve re-queries the LAN. */
    fun clearCache() {
        cachedHost = null
        cachedIp = null
        cachedExpiresAtMillis = 0L
    }

    /** @return dotted IPv4 for [host], or null when it cannot be resolved locally. */
    suspend fun resolve(host: String): String? {
        val target = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (target.isEmpty()) return null

        // Literal IPv4 targets bypass mDNS (and the cache) entirely.
        parseIpv4Literal(target)?.let { return toDotted(it) }

        if (cachedHost == target) {
            cachedIp?.let { if (clock() < cachedExpiresAtMillis) return it }
        }

        val resolved = withContext(ioDispatcher) {
            val names = runCatching { interfaceNamesProvider() }.getOrDefault(emptyList())
            val interfaces: List<NetworkInterface?> = if (names.isEmpty()) {
                listOf(null) // Unbound fallback (e.g. plain Wi-Fi client networking).
            } else {
                names.map { name -> runCatching { NetworkInterface.getByName(name) }.getOrNull() }
            }
            var result: String? = null
            for (iface in interfaces) {
                result = attempt(target, iface)
                if (result != null) break
            }
            result
        }

        if (resolved != null) {
            cachedHost = target
            cachedIp = resolved
            cachedExpiresAtMillis = clock() + CACHE_TTL_MILLIS
        }
        return resolved
    }

    private fun attempt(host: String, iface: NetworkInterface?): String? {
        val socket = try {
            socketFactory()
        } catch (e: Exception) {
            return null
        }
        try {
            if (!protector.protect(socket)) return null
            (socket as? MulticastSocket)?.let { multicast ->
                if (iface != null) multicast.networkInterface = iface
                multicast.timeToLive = 1 // mDNS responses stay on the local link.
            }
            socket.soTimeout = timeoutMillis.coerceAtLeast(1)

            val transactionId = Random.nextInt(0x10000)
            val query = encodeMdnsQuery(host, transactionId)
            val packet = DatagramPacket(query, query.size, MULTICAST_ADDRESS, MDNS_PORT)
            socket.send(packet)

            val buffer = ByteArray(MAX_PACKET_SIZE)
            val responsePacket = DatagramPacket(buffer, buffer.size)
            socket.receive(responsePacket)
            val received = responsePacket.let { buf ->
                buf.data.copyOfRange(buf.offset, buf.offset + buf.length)
            }
            return parseMdnsAAnswer(received, transactionId, host)
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { socket.close() }
        }
    }

    companion object {
        val MULTICAST_ADDRESS: InetAddress = InetAddress.getByName("224.0.0.251")
        const val MDNS_PORT = 5353
        const val DEFAULT_TIMEOUT_MILLIS = 800
        const val CACHE_TTL_MILLIS = 30_000L
        const val MAX_PACKET_SIZE = 2048

        /** QCLASS with the QU (unicast-response) bit set: `0x8001`. */
        const val QU_CLASS_IN = 0x8001

        private val EXCLUDED_PREFIXES = listOf("tun", "rmnet", "ccmni")

        /** Strict dotted-quad IPv4 parse; returns 4 bytes or null. */
        fun parseIpv4Literal(host: String): ByteArray? {
            val parts = host.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in parts.indices) {
                val part = parts[i]
                if (part.isEmpty() || part.length > 3) return null
                var value = 0
                for (c in part) {
                    if (c !in '0'..'9') return null
                    value = value * 10 + (c - '0')
                }
                if (value > 255) return null
                bytes[i] = value.toByte()
            }
            return bytes
        }

        internal fun toDotted(bytes: ByteArray): String =
            bytes.joinToString(".") { (it.toInt() and 0xFF).toString() }

        fun isPrivateIpv4(address: String): Boolean {
            val bytes = parseIpv4Literal(address) ?: return false
            val first = bytes[0].toInt() and 0xFF
            val second = bytes[1].toInt() and 0xFF
            return first == 10 ||
                (first == 172 && second in 16..31) ||
                (first == 192 && second == 168)
        }

        /**
         * Names of usable local interfaces, hotspot-first: `swlan*` (soft AP)
         * before `ap*` before `wlan*` before anything else. Tunnel/cellular
         * interfaces (`tun*`, `rmnet*`, `ccmni*`) and interfaces without a
         * private IPv4 address are excluded.
         */
        fun selectLocalInterfaceNames(candidates: List<InterfaceCandidate>): List<String> =
            candidates
                .filter { candidate ->
                    candidate.up &&
                        !candidate.loopback &&
                        EXCLUDED_PREFIXES.none { candidate.name.startsWith(it) } &&
                        candidate.ipv4Addresses.any(::isPrivateIpv4)
                }
                .sortedWith(
                    compareBy<InterfaceCandidate> { priorityOf(it.name) }.thenBy { it.name },
                )
                .map { it.name }

        private fun priorityOf(name: String): Int = when {
            name.startsWith("swlan") -> 0
            name.startsWith("ap") -> 1
            name.startsWith("wlan") -> 2
            else -> 3
        }

        internal fun currentInterfaceCandidates(): List<InterfaceCandidate> = try {
            NetworkInterface.getNetworkInterfaces().toList().map { iface ->
                InterfaceCandidate(
                    name = iface.name ?: "",
                    up = runCatching { iface.isUp }.getOrDefault(false),
                    loopback = runCatching { iface.isLoopback }.getOrDefault(false),
                    ipv4Addresses = iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .mapNotNull { it.hostAddress },
                )
            }
        } catch (e: Exception) {
            emptyList()
        }

        /**
         * Builds a wire-format mDNS `A` query for [host] with the QU bit set
         * in QCLASS (`0x8001`) so responders reply unicast to our socket.
         */
        fun encodeMdnsQuery(host: String, transactionId: Int): ByteArray {
            val labels = host.trim().trimEnd('.').split('.').filter { it.isNotEmpty() }
            require(labels.isNotEmpty()) { "Empty mDNS hostname" }
            val encodedName = DnsResponseSynthesizer.encodeName(labels)
            val query = ByteArray(12 + encodedName.size + 4)
            writeUShort(query, 0, transactionId and 0xFFFF)
            writeUShort(query, 2, 0) // Flags: standard query, no RD for mDNS.
            writeUShort(query, 4, 1) // QDCOUNT
            encodedName.copyInto(query, 12)
            var position = 12 + encodedName.size
            writeUShort(query, position, DnsType.A)
            position += 2
            writeUShort(query, position, QU_CLASS_IN)
            return query
        }

        /**
         * Parses the Answer section of an mDNS response and returns the first
         * `A` record belonging to [expectedName] (case-insensitive), or null
         * when the packet id/flags don't match or no such record exists.
         */
        fun parseMdnsAAnswer(packet: ByteArray, transactionId: Int, expectedName: String): String? {
            if (packet.size < 12) return null
            if (readUShort(packet, 0) != (transactionId and 0xFFFF)) return null
            if (readUShort(packet, 2) and 0x8000 == 0) return null // QR must be set.
            val questionCount = readUShort(packet, 4)
            val answerCount = readUShort(packet, 6)
            val expected = expectedName.trim().uppercase(Locale.ROOT).trimEnd('.')

            var position = 12
            repeat(questionCount) {
                val (next, _) = readName(packet, position) ?: return null
                position = next + 4 // QTYPE + QCLASS
                if (position > packet.size) return null
            }
            repeat(answerCount) {
                val (next, name) = readName(packet, position) ?: return null
                position = next
                if (position + 10 > packet.size) return null
                val type = readUShort(packet, position)
                val dnsClass = readUShort(packet, position + 2) and 0x7FFF
                val rdLength = readUShort(packet, position + 8)
                position += 10
                if (position + rdLength > packet.size) return null
                val matchesName = expected.isEmpty() || name.uppercase(Locale.ROOT) == expected
                if (type == DnsType.A && rdLength == 4 && matchesName) {
                    return toDotted(packet.copyOfRange(position, position + 4))
                }
                position += rdLength
            }
            return null
        }

        /** Reads a possibly-compressed name; returns (offset after name, decoded name). */
        private fun readName(packet: ByteArray, start: Int): Pair<Int, String>? {
            val labels = ArrayList<String>()
            var position = start
            var endPosition = -1
            var jumps = 0
            while (true) {
                if (position >= packet.size || jumps > 16) return null
                val length = packet[position].toInt() and 0xFF
                when {
                    length == 0 -> {
                        if (endPosition < 0) endPosition = position + 1
                        return endPosition to labels.joinToString(".")
                    }
                    length and 0xC0 == 0xC0 -> {
                        if (position + 1 >= packet.size) return null
                        if (endPosition < 0) endPosition = position + 2
                        position = ((length and 0x3F) shl 8) or (packet[position + 1].toInt() and 0xFF)
                        jumps++
                    }
                    length and 0xC0 != 0 -> return null
                    else -> {
                        if (position + 1 + length > packet.size) return null
                        labels += String(packet, position + 1, length, Charsets.ISO_8859_1)
                        position += 1 + length
                    }
                }
            }
        }

        private fun readUShort(data: ByteArray, index: Int): Int =
            ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

        private fun writeUShort(target: ByteArray, index: Int, value: Int) {
            target[index] = (value ushr 8).toByte()
            target[index + 1] = value.toByte()
        }
    }
}
