package io.github.atharvashelkeatwork.nullroute.upstream

/**
 * Built-in DNS-over-HTTPS resolvers the user can pick from.
 *
 * The IP address is the human-readable identity of the resolver shown in the
 * UI; the DoH URL is what RFC 8484 requests are actually sent to.
 */
enum class DohPreset(
    val displayName: String,
    val ipAddress: String,
    val dohUrl: String,
) {
    CLOUDFLARE("Cloudflare", "1.1.1.1", "https://cloudflare-dns.com/dns-query"),
    QUAD9("Quad9", "9.9.9.9", "https://dns.quad9.net/dns-query"),
    GOOGLE("Google", "8.8.8.8", "https://dns.google/dns-query"),
    ;

    /**
     * Resolver used when the primary one times out or returns an HTTP error.
     * Never the same resolver as [this].
     */
    val secondary: DohPreset
        get() = when (this) {
            CLOUDFLARE -> QUAD9
            QUAD9 -> CLOUDFLARE
            GOOGLE -> CLOUDFLARE
        }

    companion object {
        fun fromIp(ipAddress: String): DohPreset? =
            entries.firstOrNull { it.ipAddress == ipAddress }

        fun fromUrl(url: String): DohPreset? =
            entries.firstOrNull { it.dohUrl == url }
    }
}
