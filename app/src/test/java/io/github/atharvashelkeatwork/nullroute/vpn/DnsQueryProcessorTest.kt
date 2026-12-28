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
    ): DnsQueryProcessor = DnsQueryProcessor(
        filterEngine = VpnTestData.filterEngine(
            blocked = blocked,
            safe = safe,
            userBlocked = userBlocked,
            userAllowed = userAllowed,
        ),
        blockedResponseMode = mode,
        bypassFiltering = bypass,
    )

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

    private fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
}
