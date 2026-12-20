package io.github.atharvashelkeatwork.nullroute.vpn

import java.io.IOException
import java.net.Socket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtectingSocketFactoryTest {

    @Test
    fun `every created socket is handed to the protector`() {
        val seen = ArrayList<Socket>()
        val factory = ProtectingSocketFactory { socket ->
            seen += socket
            true
        }

        factory.createSocket().close()

        assertEquals(1, seen.size)
    }

    @Test
    fun `unprotectable socket fails closed`() {
        val factory = ProtectingSocketFactory { false }

        assertThrows(IOException::class.java) { factory.createSocket() }
    }
}
