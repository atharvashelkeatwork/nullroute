package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsResponseMetaTest {

    private val query = UpstreamTestData.query()

    @Test
    fun `extracts rcode and the minimum ttl`() {
        val response = UpstreamTestData.response(
            query = query,
            answers = listOf(
                UpstreamTestData.aRecord(ttl = 120),
                UpstreamTestData.Record(DnsType.CNAME, ttl = 60, rdata = byteArrayOf(0)),
            ),
            authorities = listOf(UpstreamTestData.Record(DnsType.SOA, ttl = 30)),
        )

        val meta = DnsResponseMeta.parse(response)!!

        assertEquals(DnsFlags.RCODE_NOERROR, meta.rcode)
        assertEquals(30L, meta.minTtlSeconds)
    }

    @Test
    fun `reports a non-zero rcode`() {
        val response = UpstreamTestData.response(query = query, answers = emptyList(), rcode = DnsFlags.RCODE_SERVFAIL)
        assertEquals(DnsFlags.RCODE_SERVFAIL, DnsResponseMeta.parse(response)!!.rcode)
    }

    @Test
    fun `excludes OPT pseudo records from the ttl`() {
        val response = UpstreamTestData.response(
            query = query,
            answers = listOf(UpstreamTestData.aRecord(ttl = 300)),
            additional = listOf(UpstreamTestData.optRecord(ttl = 86_400)),
        )

        assertEquals(300L, DnsResponseMeta.parse(response)!!.minTtlSeconds)
    }

    @Test
    fun `no records yields a null ttl`() {
        val response = UpstreamTestData.response(query = query, answers = emptyList())
        assertNull(DnsResponseMeta.parse(response)!!.minTtlSeconds)
    }

    @Test
    fun `truncated and malformed responses return null`() {
        val response = UpstreamTestData.response(query = query)
        assertNull(DnsResponseMeta.parse(response.copyOf(response.size - 2)))
        assertNull(DnsResponseMeta.parse(ByteArray(5)))
        assertNull(DnsResponseMeta.parse(ByteArray(0)))
    }

    @Test
    fun `high-bit ttl is treated as zero`() {
        val response = UpstreamTestData.response(
            query = query,
            answers = listOf(UpstreamTestData.aRecord(ttl = 0x80000000L)),
        )
        assertEquals(0L, DnsResponseMeta.parse(response)!!.minTtlSeconds)
    }
}
