package io.github.atharvashelkeatwork.nullroute.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnTunConfigTest {

    @Test
    fun `routes are host routes to the dummy resolvers only`() {
        assertEquals(
            listOf("10.111.222.1/32", "fd00:111:222::1/128"),
            VpnTunConfig.ROUTES.map { it.toString() },
        )
        assertFalse(VpnTunConfig.hasFullTunnelRoute)
    }

    @Test
    fun `no route or address is a full tunnel`() {
        assertTrue((VpnTunConfig.ROUTES + VpnTunConfig.LOCAL_ADDRESSES).none { it.isFullTunnel })
    }

    @Test
    fun `local addresses are assigned to the tun interface`() {
        assertEquals(
            listOf("10.111.222.2/32", "fd00:111:222::2/128"),
            VpnTunConfig.LOCAL_ADDRESSES.map { it.toString() },
        )
    }

    @Test
    fun `dns servers point at the routed dummy resolvers`() {
        assertEquals(VpnTunConfig.ROUTES.map { it.address }, VpnTunConfig.DNS_SERVERS)
    }

    @Test
    fun `prefix length is validated per address family`() {
        VpnAddress("10.0.0.1", 32)
        VpnAddress("fd00::1", 128)

        listOf(
            { VpnAddress("10.0.0.1", 33) },
            { VpnAddress("fd00::1", 129) },
            { VpnAddress("10.0.0.1", -1) },
            { VpnAddress(" ", 32) },
        ).forEach { invalid ->
            assertTrue(runCatching(invalid).isFailure)
        }
    }

    @Test
    fun `address family is detected from the literal`() {
        assertTrue(VpnAddress("fd00::1", 128).isIpv6)
        assertFalse(VpnAddress("10.0.0.1", 32).isIpv6)
    }
}
