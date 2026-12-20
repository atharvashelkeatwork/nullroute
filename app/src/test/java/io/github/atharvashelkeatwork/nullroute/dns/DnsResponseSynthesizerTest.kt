package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsResponseSynthesizerTest {

    private val queryName = "ads.example.com"

    private fun query(
        type: Int = DnsType.A,
        transactionId: Int = 0x4242,
        flags: Int = DnsFlags.RD,
    ): DnsQuery = DnsMessageParser.parse(
        DnsWireTestData.dnsQuery(
            transactionId = transactionId,
            name = queryName,
            type = type,
            flags = flags,
        ),
    )!!

    /** Offset of the answer record: header + encoded question name + QTYPE/QCLASS. */
    private fun answerOffset(): Int =
        DnsMessageParser.HEADER_SIZE +
            DnsWireTestData.encodeName(queryName).size +
            4

    @Test
    fun `A query is answered with 0000`() {
        val query = query(DnsType.A)

        val response = DnsResponseSynthesizer.synthesize(query)
        val parsed = DnsMessageParser.parse(response)!!

        assertEquals(query.transactionId, parsed.transactionId)
        assertEquals(query.question, parsed.question)
        assertTrue(parsed.isResponse)
        assertTrue(parsed.recursionDesired)
        assertEquals(DnsFlags.RCODE_NOERROR, parsed.rcode)

        assertEquals(1, DnsWireTestData.readUShort(response, 4)) // QDCOUNT
        assertEquals(1, DnsWireTestData.readUShort(response, 6)) // ANCOUNT
        assertEquals(0, DnsWireTestData.readUShort(response, 8)) // NSCOUNT
        assertEquals(0, DnsWireTestData.readUShort(response, 10)) // ARCOUNT

        val answer = answerOffset()
        assertEquals(0xC00C, DnsWireTestData.readUShort(response, answer))
        assertEquals(DnsType.A, DnsWireTestData.readUShort(response, answer + 2))
        assertEquals(DnsClass.IN, DnsWireTestData.readUShort(response, answer + 4))
        assertEquals(
            DnsResponseSynthesizer.DEFAULT_TTL_SECONDS.toLong(),
            DnsWireTestData.readUInt(response, answer + 6),
        )
        assertEquals(4, DnsWireTestData.readUShort(response, answer + 10))
        assertArrayEquals(
            ByteArray(4),
            response.copyOfRange(answer + 12, answer + 16),
        )
    }

    @Test
    fun `AAAA query is answered with the unspecified address`() {
        val response = DnsResponseSynthesizer.synthesize(query(DnsType.AAAA))
        val answer = answerOffset()

        assertEquals(DnsType.AAAA, DnsWireTestData.readUShort(response, answer + 2))
        assertEquals(16, DnsWireTestData.readUShort(response, answer + 10))
        assertArrayEquals(ByteArray(16), response.copyOfRange(answer + 12, answer + 28))
    }

    @Test
    fun `NXDOMAIN mode returns rcode 3 without answers`() {
        val response = DnsResponseSynthesizer.synthesize(
            query(),
            mode = BlockedResponseMode.NXDOMAIN,
        )
        val parsed = DnsMessageParser.parse(response)!!

        assertEquals(DnsFlags.RCODE_NXDOMAIN, parsed.rcode)
        assertEquals(0, DnsWireTestData.readUShort(response, 6)) // ANCOUNT
        assertEquals(1, DnsWireTestData.readUShort(response, 8)) // negative SOA
        assertEquals(query().question, parsed.question)
    }

    @Test
    fun `non address query gets an empty NOERROR answer`() {
        val response = DnsResponseSynthesizer.synthesize(query(DnsType.HTTPS))
        val parsed = DnsMessageParser.parse(response)!!

        assertEquals(DnsFlags.RCODE_NOERROR, parsed.rcode)
        assertEquals(0, DnsWireTestData.readUShort(response, 6))
        assertEquals(DnsType.HTTPS, parsed.question.type)
    }

    @Test
    fun `HTTPS and SVCB queries get NODATA with a negative caching SOA`() {
        for (type in listOf(DnsType.HTTPS, DnsType.SVCB)) {
            val query = query(type)
            val response = DnsResponseSynthesizer.synthesize(query)
            val parsed = DnsMessageParser.parse(response)!!

            assertEquals("rcode for type $type", DnsFlags.RCODE_NOERROR, parsed.rcode)
            assertEquals(query.question, parsed.question)
            assertEquals("ANCOUNT for type $type", 0, DnsWireTestData.readUShort(response, 6))
            assertEquals("NSCOUNT for type $type", 1, DnsWireTestData.readUShort(response, 8))

            val authority = answerOffset()
            assertEquals(0xC00C, DnsWireTestData.readUShort(response, authority))
            assertEquals(DnsType.SOA, DnsWireTestData.readUShort(response, authority + 2))
            assertEquals(
                DnsResponseSynthesizer.DEFAULT_TTL_SECONDS.toLong(),
                DnsWireTestData.readUInt(response, authority + 6),
            )
        }
    }

    @Test
    fun `preserves transaction id and RD while setting response flags`() {
        val response = DnsResponseSynthesizer.synthesize(
            query(flags = DnsFlags.RD or DnsFlags.RCODE_SERVFAIL),
        )
        val parsed = DnsMessageParser.parse(response)!!

        assertEquals(0x4242, parsed.transactionId)
        assertTrue(parsed.recursionDesired)
        assertEquals(DnsFlags.RCODE_NOERROR, parsed.rcode)
        assertTrue(parsed.flags and DnsFlags.QR != 0)
        assertTrue(parsed.flags and DnsFlags.AA != 0)
        assertTrue(parsed.flags and DnsFlags.RA != 0)
    }

    @Test
    fun `uses the requested TTL`() {
        val response = DnsResponseSynthesizer.synthesize(query(), ttlSeconds = 300)

        assertEquals(300L, DnsWireTestData.readUInt(response, answerOffset() + 6))
    }

    @Test
    fun `encodeName produces uncompressed wire format with root terminator`() {
        val encoded = DnsResponseSynthesizer.encodeName(listOf("a", "example", "com"))

        assertArrayEquals(
            DnsWireTestData.concat(
                byteArrayOf(1), "a".toByteArray(),
                byteArrayOf(7), "example".toByteArray(),
                byteArrayOf(3), "com".toByteArray(),
                byteArrayOf(0),
            ),
            encoded,
        )
    }
}
