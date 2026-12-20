package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpstreamDnsClientTest {

    private val query = UpstreamTestData.query()

    private fun goodResponse(query: ByteArray, ttl: Long = 300): ByteArray =
        UpstreamTestData.response(query, answers = listOf(UpstreamTestData.aRecord(ttl = ttl)))

    private class FakeUpstream(
        override val label: String,
        private val handler: suspend (ByteArray) -> ByteArray,
    ) : DnsUpstream {
        var calls = 0

        override suspend fun exchange(query: ByteArray): ByteArray {
            calls++
            return handler(query)
        }
    }

    @Test
    fun `uses the primary upstream on success`() = runBlocking {
        val primary = FakeUpstream("primary") { goodResponse(it) }
        val secondary = FakeUpstream("secondary") { goodResponse(it) }

        val result = UpstreamDnsClient(listOf(primary, secondary)).resolve(query)

        assertTrue(result is UpstreamResolution.Success)
        assertEquals("primary", (result as UpstreamResolution.Success).source)
        assertEquals(0, secondary.calls)
    }

    @Test
    fun `falls back to the secondary when the primary errors`() = runBlocking {
        val primary = FakeUpstream("primary") { throw IOException("boom") }
        val secondary = FakeUpstream("secondary") { goodResponse(it) }

        val result = UpstreamDnsClient(listOf(primary, secondary)).resolve(query)

        assertEquals("secondary", (result as UpstreamResolution.Success).source)
        assertEquals(1, primary.calls)
        assertEquals(1, secondary.calls)
    }

    @Test
    fun `falls back after a timeout`() = runBlocking {
        val slow = FakeUpstream("slow") {
            delay(10_000)
            goodResponse(it)
        }
        val fast = FakeUpstream("fast") { goodResponse(it) }

        val result = UpstreamDnsClient(listOf(slow, fast), timeoutMillis = 50).resolve(query)

        assertEquals("fast", (result as UpstreamResolution.Success).source)
        assertEquals(1, slow.calls)
    }

    @Test
    fun `all upstreams failing returns failure with every attempted source`() = runBlocking {
        val first = FakeUpstream("first") { throw IOException("first down") }
        val second = FakeUpstream("second") { throw IOException("second down") }

        val result = UpstreamDnsClient(listOf(first, second)).resolve(query)

        assertTrue(result is UpstreamResolution.Failure)
        val failure = result as UpstreamResolution.Failure
        assertEquals(listOf("first", "second"), failure.attemptedSources)
        assertTrue(failure.lastError is IOException)
    }

    @Test
    fun `rejects a response with a mismatched transaction id`() = runBlocking {
        val wrongId = UpstreamTestData.query(transactionId = 0x9999)
        val liar = FakeUpstream("liar") { UpstreamTestData.response(wrongId, transactionId = 0x9999) }
        val honest = FakeUpstream("honest") { goodResponse(it) }

        val result = UpstreamDnsClient(listOf(liar, honest)).resolve(query)

        assertEquals("honest", (result as UpstreamResolution.Success).source)
    }

    @Test
    fun `serves the second identical query from cache`() = runBlocking {
        val upstream = FakeUpstream("only") { goodResponse(it) }
        val client = UpstreamDnsClient(listOf(upstream))

        val first = client.resolve(query) as UpstreamResolution.Success
        val second = client.resolve(query) as UpstreamResolution.Success

        assertFalse(first.fromCache)
        assertTrue(second.fromCache)
        assertEquals(1, upstream.calls)
    }

    @Test
    fun `does not cache a zero-ttl response`() = runBlocking {
        val upstream = FakeUpstream("only") { goodResponse(it, ttl = 0) }
        val client = UpstreamDnsClient(listOf(upstream))

        client.resolve(query)
        client.resolve(query)

        assertEquals(2, upstream.calls)
    }

    @Test
    fun `timeout is capped at the anti-brick maximum`() {
        val upstream = FakeUpstream("only") { goodResponse(it) }
        val client = UpstreamDnsClient(listOf(upstream), timeoutMillis = 60_000)
        assertEquals(UpstreamDnsClient.MAX_TIMEOUT_MS, client.effectiveTimeoutMillis)
    }

    @Test
    fun `five consecutive failures trip the watchdog and a success resets it`() = runBlocking {
        var healthy = false
        val upstream = FakeUpstream("flaky") { q ->
            if (healthy) goodResponse(q) else throw IOException("down")
        }
        val watchdog = ConnectivityWatchdog()
        val client = UpstreamDnsClient(listOf(upstream), watchdog = watchdog)

        repeat(5) { client.resolve(query) }
        assertTrue(watchdog.state.value.failOpen)

        healthy = true
        client.resolve(query)
        assertFalse(watchdog.state.value.failOpen)
        assertEquals(0, watchdog.state.value.consecutiveFailures)
    }

    @Test
    fun `factory chain uses the primary DoH endpoint first`() = runBlocking {
        val transport = DohTransport { _, q -> goodResponse(q) }
        val client = UpstreamDnsClient.forPreset(
            preset = DohPreset.GOOGLE,
            transport = transport,
            protector = SocketProtector { true },
        )

        val result = client.resolve(query) as UpstreamResolution.Success

        assertEquals(DohPreset.GOOGLE.dohUrl, result.source)
    }

    @Test
    fun `factory chain falls back from primary to secondary DoH`() = runBlocking {
        val transport = DohTransport { url, q ->
            if (url == DohPreset.GOOGLE.dohUrl) throw IOException("primary down")
            goodResponse(q)
        }
        val client = UpstreamDnsClient.forPreset(
            preset = DohPreset.GOOGLE,
            transport = transport,
            protector = SocketProtector { true },
        )

        val result = client.resolve(query) as UpstreamResolution.Success

        assertEquals(DohPreset.GOOGLE.secondary.dohUrl, result.source)
    }
}
