package io.github.atharvashelkeatwork.nullroute.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsTcpFramingTest {

    @Test
    fun `frames and extracts a message`() {
        val message = DnsWireTestData.dnsQuery()
        val framed = DnsTcpFraming.frame(message)

        assertEquals(message.size, DnsTcpFraming.messageLength(framed))
        assertArrayEquals(message, DnsTcpFraming.extractMessage(framed))
    }

    @Test
    fun `extracts a message after an offset`() {
        val message = DnsWireTestData.dnsQuery(name = "offset.example.com")
        val buffer = DnsWireTestData.concat(byteArrayOf(9, 9, 9), DnsTcpFraming.frame(message))

        assertEquals(message.size, DnsTcpFraming.messageLength(buffer, 3))
        assertArrayEquals(message, DnsTcpFraming.extractMessage(buffer, 3))
    }

    @Test
    fun `rejects incomplete or empty input`() {
        assertNull(DnsTcpFraming.messageLength(byteArrayOf(0)))
        assertNull(DnsTcpFraming.extractMessage(byteArrayOf(0)))
        assertNull(DnsTcpFraming.extractMessage(byteArrayOf(0, 0)))

        val framed = DnsTcpFraming.frame(DnsWireTestData.dnsQuery())
        assertNull(DnsTcpFraming.extractMessage(framed.copyOf(framed.size - 1)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses messages larger than the length prefix`() {
        DnsTcpFraming.frame(ByteArray(0x1_0000))
    }
}
