package io.github.atharvashelkeatwork.nullroute.vpn

/**
 * One address/route with its prefix length.
 *
 * A prefix length of zero is a full tunnel (`0.0.0.0/0` or `::/0`), which
 * NullRoute must never install: the TUN interface may only carry DNS traffic
 * to the dummy resolver addresses.
 */
data class VpnAddress(val address: String, val prefixLength: Int) {

    init {
        require(address.isNotBlank()) { "Address must not be blank" }
        require(prefixLength in 0..maxPrefixLength) {
            "Prefix length $prefixLength is invalid for $address"
        }
    }

    val isIpv6: Boolean get() = address.contains(':')

    val isFullTunnel: Boolean get() = prefixLength == 0

    private val maxPrefixLength: Int
        get() = if (isIpv6) 128 else 32

    override fun toString(): String = "$address/$prefixLength"
}

/**
 * The only TUN layout NullRoute ever installs.
 *
 * Both routes are host routes to the dummy DNS servers. Every other packet
 * (web, video, banking, ...) bypasses the TUN interface because no default
 * route is added, which is the core anti-brick invariant.
 */
object VpnTunConfig {

    const val SESSION_NAME = "nullroute"

    /** Largest packet the service reads from the TUN. */
    const val MTU = 1500

    /** Headroom for buffers handed to the TUN file descriptor. */
    const val MAX_PACKET_SIZE = 32767

    /** IPv4 + IPv6 dummy resolvers advertised to the system. */
    val DNS_SERVERS: List<String> = listOf(IPV4_DNS, IPV6_DNS)

    /** Addresses assigned to the TUN interface itself. */
    val LOCAL_ADDRESSES: List<VpnAddress> = listOf(
        VpnAddress(IPV4_LOCAL, 32),
        VpnAddress(IPV6_LOCAL, 128),
    )

    /** The only routes ever added: host routes to the dummy resolvers. */
    val ROUTES: List<VpnAddress> = listOf(
        VpnAddress(IPV4_DNS, 32),
        VpnAddress(IPV6_DNS, 128),
    )

    const val IPV4_DNS = "10.111.222.1"
    const val IPV6_DNS = "fd00:111:222::1"
    const val IPV4_LOCAL = "10.111.222.2"
    const val IPV6_LOCAL = "fd00:111:222::2"

    /** True only if a full-tunnel route ever slipped into [ROUTES]. */
    val hasFullTunnelRoute: Boolean get() = ROUTES.any { it.isFullTunnel }
}
