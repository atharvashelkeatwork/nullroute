package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsMessageParserTest {

    @Test
    fun `parses an A query`() {
        val message = DnsWireTestData.dnsQuery(
            transactionId = 0xBEEF,
            name = "ads.example.com",
            type = DnsType.A,
        )

        val query = DnsMessageParser.parse(message)!!

        assertEquals(0xBEEF, query.transactionId)
        assertEquals(listOf("ads", "example", "com"), query.question.labels)
        assertEquals("ads.example.com", query.question.name)
        assertEquals(DnsType.A, query.question.type)
        assertEquals(DnsClass.IN, query.question.dnsClass)
        assertTrue(query.recursionDesired)
        assertFalse(query.isResponse)
        assertEquals(0, query.opcode)
        assertEquals(DnsFlags.RCODE_NOERROR, query.rcode)
    }

    @Test
    fun `parses AAAA, HTTPS, SVCB and CNAME question types`() {
        for (type in listOf(DnsType.AAAA, DnsType.HTTPS, DnsType.SVCB, DnsType.CNAME)) {
            val query = DnsMessageParser.parse(
                DnsWireTestData.dnsQuery(name = "video.example.net", type = type),
            )!!

            assertEquals(type, query.question.type)
            assertEquals("video.example.net", query.question.name)
        }
    }

    @Test
    fun `follows a compression pointer in the question name`() {
        val target = DnsWireTestData.encodeName("tracker.example.com")
        val message = DnsWireTestData.concat(
            DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            byteArrayOf(0xC0.toByte(), 0x12), // pointer to offset 18
            DnsWireTestData.question(DnsType.A),
            target,
        )

        val query = DnsMessageParser.parse(message)!!

        assertEquals("tracker.example.com", query.question.name)
        assertEquals(DnsType.A, query.question.type)
    }

    @Test
    fun `rejects a compression pointer loop`() {
        val message = DnsWireTestData.concat(
            DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            byteArrayOf(0xC0.toByte(), 0x0C), // points at itself
            DnsWireTestData.question(DnsType.A),
        )

        assertNull(DnsMessageParser.parse(message))
    }

    @Test
    fun `rejects a compression pointer outside the message`() {
        val message = DnsWireTestData.concat(
            DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            byteArrayOf(0xC0.toByte(), 0xFF.toByte()),
            DnsWireTestData.question(DnsType.A),
        )

        assertNull(DnsMessageParser.parse(message))
    }

    @Test
    fun `rejects reserved label types`() {
        val message = DnsWireTestData.concat(
            DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            byteArrayOf(0x40, 0x01, 0x02),
            DnsWireTestData.question(DnsType.A),
        )

        assertNull(DnsMessageParser.parse(message))
    }

    @Test
    fun `rejects a label that overruns the buffer`() {
        val message = DnsWireTestData.concat(
            DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            byteArrayOf(10, 'a'.code.toByte()),
        )

        assertNull(DnsMessageParser.parse(message))
    }

    @Test
    fun `rejects truncated headers and question sections`() {
        assertNull(DnsMessageParser.parse(ByteArray(0)))
        assertNull(DnsMessageParser.parse(ByteArray(11)))
        // Header announces one question but none follows.
        assertNull(
            DnsMessageParser.parse(
                DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
            ),
        )
        // Name is present but QTYPE/QCLASS are cut off.
        assertNull(
            DnsMessageParser.parse(
                DnsWireTestData.concat(
                    DnsWireTestData.dnsHeader(transactionId = 1, flags = DnsFlags.RD),
                    DnsWireTestData.encodeName("example.com"),
                ),
            ),
        )
    }

    @Test
    fun `rejects messages without a question`() {
        val message = DnsWireTestData.dnsHeader(
            transactionId = 1,
            flags = DnsFlags.RD,
            questionCount = 0,
        )

        assertNull(DnsMessageParser.parse(message))
    }

    @Test
    fun `flags a DNS response`() {
        val query = DnsMessageParser.parse(
            DnsWireTestData.dnsQuery(flags = DnsFlags.QR or DnsFlags.RD),
        )!!

        assertTrue(query.isResponse)
    }

    @Test
    fun `parses a message embedded at an offset`() {
        val queryBytes = DnsWireTestData.dnsQuery(name = "offset.example.com")
        val prefix = byteArrayOf(1, 2, 3, 4, 5)
        val buffer = DnsWireTestData.concat(prefix, queryBytes, byteArrayOf(9, 9))

        val query = DnsMessageParser.parse(buffer, prefix.size, queryBytes.size)!!

        assertEquals("offset.example.com", query.question.name)
    }

    @Test
    fun `never throws on random input`() {
        val random = java.util.Random(42)
        repeat(500) {
            val bytes = ByteArray(random.nextInt(80))
            random.nextBytes(bytes)
            DnsMessageParser.parse(bytes)
        }
    }
}
