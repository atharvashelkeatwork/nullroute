package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsResponseCacheTest {

    private var now = 1_000_000L
    private val cache = DnsResponseCache(maxEntries = 2, clock = { now })

    @Test
    fun `hit returns the upstream response patched for the new transaction id`() {
        val stored = UpstreamTestData.query(transactionId = 0x1111)
        val response = UpstreamTestData.response(stored, transactionId = 0x1111)
        assertTrue(cache.put(stored, response))

        val incoming = UpstreamTestData.query(transactionId = 0x2222)
        val hit = cache.get(incoming)!!

        assertEquals(0x2222, UpstreamTestData.readUShort(hit, 0))
        assertArrayEquals(
            response.copyOfRange(12, response.size),
            hit.copyOfRange(12, hit.size),
        )
    }

    @Test
    fun `misses for a different question type`() {
        val query = UpstreamTestData.query(type = DnsType.A)
        assertTrue(cache.put(query, UpstreamTestData.response(query)))
        assertNull(cache.get(UpstreamTestData.query(type = DnsType.AAAA)))
    }

    @Test
    fun `expires after the clamped minimum ttl`() {
        val query = UpstreamTestData.query()
        assertTrue(cache.put(query, UpstreamTestData.response(query, answers = listOf(UpstreamTestData.aRecord(ttl = 5)))))

        now += 29_999
        assertNotNull(cache.get(query))
        now += 1
        assertNull(cache.get(query))
    }

    @Test
    fun `clamps a long ttl to five minutes`() {
        val query = UpstreamTestData.query()
        assertTrue(cache.put(query, UpstreamTestData.response(query, answers = listOf(UpstreamTestData.aRecord(ttl = 3600)))))

        now += 299_999
        assertNotNull(cache.get(query))
        now += 1
        assertNull(cache.get(query))
    }

    @Test
    fun `does not cache a zero ttl`() {
        val query = UpstreamTestData.query()
        assertFalse(cache.put(query, UpstreamTestData.response(query, answers = listOf(UpstreamTestData.aRecord(ttl = 0)))))
        assertNull(cache.get(query))
    }

    @Test
    fun `does not cache error responses`() {
        val query = UpstreamTestData.query()
        assertFalse(
            cache.put(
                query,
                UpstreamTestData.response(query, answers = emptyList(), rcode = 2),
            ),
        )
        assertNull(cache.get(query))
    }

    @Test
    fun `does not cache a response for a different query`() {
        val query = UpstreamTestData.query()
        val otherResponse = UpstreamTestData.response(UpstreamTestData.query(transactionId = 0x9999))
        assertFalse(cache.put(query, otherResponse))
        assertNull(cache.get(query))
    }

    @Test
    fun `evicts the least recently used entry`() {
        val first = UpstreamTestData.query(name = "first.example.com")
        val second = UpstreamTestData.query(name = "second.example.com")
        val third = UpstreamTestData.query(name = "third.example.com")
        cache.put(first, UpstreamTestData.response(first))
        cache.put(second, UpstreamTestData.response(second))

        assertNotNull(cache.get(first)) // refresh first
        cache.put(third, UpstreamTestData.response(third))

        assertNotNull(cache.get(first))
        assertNull(cache.get(second))
        assertNotNull(cache.get(third))
    }

    @Test
    fun `patches the question name to the incoming query casing`() {
        val stored = UpstreamTestData.query(name = "Ads.Example.Com")
        cache.put(stored, UpstreamTestData.response(stored))

        val incoming = UpstreamTestData.query(name = "ads.example.com")
        val hit = cache.get(incoming)!!
        val incomingNameEnd = 12 + UpstreamTestData.name("ads.example.com").size

        assertArrayEquals(
            incoming.copyOfRange(12, incomingNameEnd),
            hit.copyOfRange(12, incomingNameEnd),
        )
    }

    @Test
    fun `clear empties the cache`() {
        val query = UpstreamTestData.query()
        cache.put(query, UpstreamTestData.response(query))
        assertEquals(1, cache.size)
        cache.clear()
        assertEquals(0, cache.size)
        assertNull(cache.get(query))
    }
}
