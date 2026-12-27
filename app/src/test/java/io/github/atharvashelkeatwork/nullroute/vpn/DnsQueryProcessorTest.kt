package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.BlockedResponseMode
import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.DnsQuery
import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.upstream.UpstreamResolution
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsQueryProcessorTest {

    private val queryBytes: ByteArray = DnsWireTestData.dnsQuery(name = "ads.example.com")
    private val query: DnsQuery = DnsMessageParser.parse(queryBytes)!!

    private class RecordingResolver(
        private val handler: suspend (ByteArray) -> UpstreamResolution = {
            UpstreamResolution.Success(response = it, source = "fake")
        },
    ) {
        var calls = 0
            private set

        suspend fun resolve(rawQuery: ByteArray): UpstreamResolution {
            calls++
            return handler(rawQuery)
        }
    }

    private fun processor(
        blocked: List<String> = listOf("ads.example.com"),
        safe: List<String> = emptyList(),
        userBlocked: List<String> = emptyList(),
        userAllowed: List<String> = emptyList(),
        bypass: () -> Boolean = { false },
        mode: BlockedResponseMode = BlockedResponseMode.ZERO_ADDRESS,
        localConfig: LocalSplitDnsConfig = LocalSplitDnsConfig.DISABLED,
        localResolve: suspend (String) -> String? = { null },
    ): DnsQueryProcessor = DnsQueryProcessor(
        filterEngine = VpnTestData.filterEngine(
            blocked = blocked,
            safe = safe,
            userBlocked = userBlocked,
            userAllowed = userAllowed,
        ),
        blockedResponseMode = mode,
        bypassFiltering = bypass,
        localSplitDns = { localConfig },
        localResolver = localResolve,
    )

    private fun localConfig(target: String = "hp-homeserver.local") = LocalSplitDnsConfig(
        enabled = true,
        localDomainSuffix = "home.arpa",
        localTargetHost = target,
    )

    private fun parseQuery(name: String, type: Int = DnsType.A): Pair<DnsQuery, ByteArray> {
        val bytes = DnsWireTestData.dnsQuery(name = name, type = type)
        return DnsMessageParser.parse(bytes)!! to bytes
    }

    private fun parseResponse(message: ByteArray): DnsQuery = DnsMessageParser.parse(message)!!

    @Test
    fun `blocked domain is answered locally without touching the upstream`() = runBlocking {
        val resolver = RecordingResolver { error("resolver must not be called for a blocked domain") }

        val outcome = processor().process(query, queryBytes, resolver::resolve)

        assertTrue(outcome is QueryOutcome.Blocked)
        assertEquals(0, resolver.calls)
    }

    @Test
    fun `blocked response is a valid zero-address answer for the original question`() = runBlocking {
        val outcome = processor().process(query, queryBytes, RecordingResolver()::resolve)
        val response = parseResponse(outcome.response)

        assertTrue(response.isResponse)
        assertEquals(query.transactionId, response.transactionId)
        assertEquals(query.question, response.question)
        assertEquals(DnsFlags.RCODE_NOERROR, response.rcode)
        assertEquals(1, readUShort(outcome.response, 6)) // ANCOUNT
        assertArrayEquals(
            ByteArray(4),
            outcome.response.copyOfRange(outcome.response.size - 4, outcome.response.size),
        )
    }

    @Test
    fun `subdomain of a blocked domain is blocked`() = runBlocking {
        val subdomainBytes = DnsWireTestData.dnsQuery(name = "cdn.ads.example.com")
        val subdomain = DnsMessageParser.parse(subdomainBytes)!!

        val outcome = processor().process(subdomain, subdomainBytes, RecordingResolver()::resolve)

        assertTrue(outcome is QueryOutcome.Blocked)
    }

    @Test
    fun `safe allowlist wins over a parent blocklist entry`() = runBlocking {
        val bytes = DnsWireTestData.dnsQuery(name = "login.safe.example.com")
        val safeQuery = DnsMessageParser.parse(bytes)!!
        val resolver = RecordingResolver()

        val outcome = processor(
            blocked = listOf("example.com"),
            safe = listOf("safe.example.com"),
        ).process(safeQuery, bytes, resolver::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        assertEquals(1, resolver.calls)
    }

    @Test
    fun `user allowlist wins over the blocklist`() = runBlocking {
        val resolver = RecordingResolver()

        val outcome = processor(userAllowed = listOf("ads.example.com"))
            .process(query, queryBytes, resolver::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        assertEquals(1, resolver.calls)
    }

    @Test
    fun `captive portal bypass forwards a normally blocked domain unfiltered`() = runBlocking {
        val resolver = RecordingResolver()

        val outcome = processor(bypass = { true }).process(query, queryBytes, resolver::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        assertTrue((outcome as QueryOutcome.Allowed).filteringBypassed)
        assertEquals(1, resolver.calls)
    }

    @Test
    fun `upstream failure becomes SERVFAIL instead of a dropped packet`() = runBlocking {
        val resolver = RecordingResolver {
            UpstreamResolution.Failure(attemptedSources = listOf("doh", "udp"), lastError = null)
        }

        val outcome = processor().process(
            DnsMessageParser.parse(DnsWireTestData.dnsQuery(name = "allowed.example.com"))!!,
            DnsWireTestData.dnsQuery(name = "allowed.example.com"),
            resolver::resolve,
        )

        assertTrue(outcome is QueryOutcome.Failed)
        val response = parseResponse(outcome.response)
        assertTrue(response.isResponse)
        assertEquals(DnsFlags.RCODE_SERVFAIL, response.rcode)
        assertEquals(listOf("doh", "udp"), (outcome as QueryOutcome.Failed).attemptedSources)
    }

    @Test
    fun `NXDOMAIN mode answers with rcode 3`() = runBlocking {
        val outcome = processor(mode = BlockedResponseMode.NXDOMAIN)
            .process(query, queryBytes, RecordingResolver()::resolve)

        assertEquals(DnsFlags.RCODE_NXDOMAIN, parseResponse(outcome.response).rcode)
    }

    @Test
    fun `AAAA queries get a 16-byte zero answer`() = runBlocking {
        val bytes = DnsWireTestData.dnsQuery(name = "ads.example.com", type = DnsType.AAAA)
        val aaaa = DnsMessageParser.parse(bytes)!!

        val outcome = processor().process(aaaa, bytes, RecordingResolver()::resolve)

        assertEquals(1, readUShort(outcome.response, 6))
        assertArrayEquals(
            ByteArray(16),
            outcome.response.copyOfRange(outcome.response.size - 16, outcome.response.size),
        )
    }

    @Test
    fun `HTTPS queries are blocked with an empty NOERROR answer`() = runBlocking {
        val bytes = DnsWireTestData.dnsQuery(name = "ads.example.com", type = DnsType.HTTPS)
        val https = DnsMessageParser.parse(bytes)!!

        val outcome = processor().process(https, bytes, RecordingResolver()::resolve)

        assertTrue(outcome is QueryOutcome.Blocked)
        val response = parseResponse(outcome.response)
        assertEquals(DnsFlags.RCODE_NOERROR, response.rcode)
        assertEquals(0, readUShort(outcome.response, 6)) // no answer record
    }

    @Test
    fun `unmatched domain response is passed through unchanged`() = runBlocking {
        val upstreamResponse = DnsWireTestData.dnsQuery(name = "allowed.example.com").also {
            it[2] = (it[2].toInt() or 0x80).toByte() // set QR
        }
        val resolver = RecordingResolver {
            UpstreamResolution.Success(upstreamResponse, source = "doh", fromCache = true)
        }
        val bytes = DnsWireTestData.dnsQuery(name = "allowed.example.com")
        val allowed = DnsMessageParser.parse(bytes)!!

        val outcome = processor(blocked = emptyList()).process(allowed, bytes, resolver::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        outcome as QueryOutcome.Allowed
        assertArrayEquals(upstreamResponse, outcome.response)
        assertEquals("doh", outcome.source)
        assertTrue(outcome.fromCache)
        assertFalse(outcome.filteringBypassed)
    }

    @Test
    fun `full rule engine can be swapped in without interrupting the tunnel`() = runBlocking {
        val processor = processor(blocked = emptyList())
        val resolver = RecordingResolver()

        assertTrue(
            processor.process(query, queryBytes, resolver::resolve) is QueryOutcome.Allowed,
        )

        processor.replaceFilterEngine(
            VpnTestData.filterEngine(blocked = listOf("ads.example.com")),
        )

        assertTrue(
            processor.process(query, queryBytes, resolver::resolve) is QueryOutcome.Blocked,
        )
    }

    @Test
    fun `resolver receives the exact raw query bytes`() = runBlocking {
        var seen: ByteArray? = null
        val resolver = RecordingResolver {
            seen = it
            UpstreamResolution.Success(it, "fake")
        }
        val bytes = DnsWireTestData.dnsQuery(name = "allowed.example.com")
        val allowed = DnsMessageParser.parse(bytes)!!

        processor(blocked = emptyList()).process(allowed, bytes, resolver::resolve)

        assertArrayEquals(bytes, seen)
    }

    // --- local split DNS -----------------------------------------------------

    @Test
    fun `local A query resolves via LAN target and never touches upstream`() = runBlocking {
        val upstream = RecordingResolver { error("must not reach public upstream") }
        var seenTarget: String? = null
        val (localQuery, bytes) = parseQuery("nas.home.arpa")
        val outcome = processor(
            blocked = listOf("home.arpa"), // blocklist must lose to split-DNS
            localConfig = localConfig(),
            localResolve = { host -> seenTarget = host; "10.250.81.211" },
        ).process(localQuery, bytes, upstream::resolve)

        outcome as QueryOutcome.Local
        assertTrue(outcome.success)
        assertEquals("local:10.250.81.211", outcome.detail)
        assertEquals("hp-homeserver.local", seenTarget)
        assertEquals(0, upstream.calls)

        val response = parseResponse(outcome.response)
        assertEquals(DnsFlags.RCODE_NOERROR, response.rcode)
        assertEquals(1, readUShort(outcome.response, 6)) // ANCOUNT
        assertArrayEquals(
            byteArrayOf(10, 0xFA.toByte(), 81, 0xD3.toByte()),
            outcome.response.copyOfRange(outcome.response.size - 4, outcome.response.size),
        )
        // Answer TTL (offset: header 12 + name 15 + qtype/qclass 4 + ptr/type/class 6).
        assertEquals(30, readUInt(outcome.response, 37))
    }

    @Test
    fun `local A with literal IPv4 target answers with that address`() = runBlocking {
        val upstream = RecordingResolver { error("must not reach public upstream") }
        val (localQuery, bytes) = parseQuery("home.arpa")
        val outcome = processor(
            blocked = emptyList(),
            localConfig = localConfig(target = "10.250.81.211"),
            localResolve = { host -> host }, // literal bypass: resolver returns it as-is
        ).process(localQuery, bytes, upstream::resolve)

        outcome as QueryOutcome.Local
        assertTrue(outcome.success)
        assertEquals("local:10.250.81.211", outcome.detail)
        assertEquals(0, upstream.calls)
    }

    @Test
    fun `local AAAA and HTTPS get immediate empty NOERROR`() = runBlocking {
        val upstream = RecordingResolver { error("must not reach public upstream") }
        var localCalls = 0
        val p = processor(
            blocked = emptyList(),
            localConfig = localConfig(),
            localResolve = { localCalls++; "10.250.81.211" },
        )

        val (aaaa, aaaaBytes) = parseQuery("nas.home.arpa", DnsType.AAAA)
        val aaaaOutcome = p.process(aaaa, aaaaBytes, upstream::resolve) as QueryOutcome.Local
        assertTrue(aaaaOutcome.success)
        assertEquals("local:nodata", aaaaOutcome.detail)
        assertEquals(DnsFlags.RCODE_NOERROR, parseResponse(aaaaOutcome.response).rcode)
        assertEquals(0, readUShort(aaaaOutcome.response, 6)) // ANCOUNT: NODATA

        val (https, httpsBytes) = parseQuery("nas.home.arpa", DnsType.HTTPS)
        val httpsOutcome = p.process(https, httpsBytes, upstream::resolve) as QueryOutcome.Local
        assertTrue(httpsOutcome.success)
        assertEquals(0, readUShort(httpsOutcome.response, 6))

        assertEquals(0, upstream.calls)
        assertEquals(0, localCalls) // NODATA never needs LAN resolution
    }

    @Test
    fun `unresolved local A fails with NXDOMAIN and stays off the upstream`() = runBlocking {
        val upstream = RecordingResolver { error("must not leak home.arpa upstream") }
        val (localQuery, bytes) = parseQuery("nas.home.arpa")
        val outcome = processor(
            blocked = emptyList(),
            localConfig = localConfig(),
            localResolve = { null },
        ).process(localQuery, bytes, upstream::resolve)

        outcome as QueryOutcome.Local
        assertFalse(outcome.success)
        assertEquals(DnsFlags.RCODE_NXDOMAIN, parseResponse(outcome.response).rcode)
        assertEquals(0, readUShort(outcome.response, 6))
        assertEquals(0, upstream.calls)
    }

    @Test
    fun `split-DNS disabled falls through to upstream`() = runBlocking {
        val upstream = RecordingResolver()
        val (localQuery, bytes) = parseQuery("nas.home.arpa")
        val outcome = processor(
            blocked = emptyList(),
            localConfig = LocalSplitDnsConfig.DISABLED,
            localResolve = { error("must not resolve locally while disabled") },
        ).process(localQuery, bytes, upstream::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        assertEquals(1, upstream.calls)
    }

    @Test
    fun `non-matching lookalike domain still goes upstream`() = runBlocking {
        val upstream = RecordingResolver()
        val (lookalike, bytes) = parseQuery("evilhome.arpa")
        val outcome = processor(
            blocked = emptyList(),
            localConfig = localConfig(),
            localResolve = { error("must not intercept lookalike names") },
        ).process(lookalike, bytes, upstream::resolve)

        assertTrue(outcome is QueryOutcome.Allowed)
        assertEquals(1, upstream.calls)
    }

    private fun readUInt(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 24) or
            ((data[index + 1].toInt() and 0xFF) shl 16) or
            ((data[index + 2].toInt() and 0xFF) shl 8) or
            (data[index + 3].toInt() and 0xFF)

    private fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
}
