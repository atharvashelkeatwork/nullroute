package io.github.atharvashelkeatwork.nullroute.vpn

import java.util.Locale

/**
 * Local split-DNS configuration: queries under [localDomainSuffix] (default
 * `home.arpa`) are answered from the home LAN instead of being sent to the
 * public blocklist/DoH upstreams, so nullroute can stay on 24/7 while
 * `*.home.arpa` still resolves to the home server over the phone's hotspot.
 *
 * [localTargetHost] is either an mDNS `.local` hostname
 * (default `hp-homeserver.local`) or a literal IPv4 address.
 */
data class LocalSplitDnsConfig(
    val enabled: Boolean = false,
    val localDomainSuffix: String = DEFAULT_SUFFIX,
    val localTargetHost: String = DEFAULT_TARGET,
) {
    /** Sanitized suffix used for comparisons (lowercase, no leading `*.`/`.`). */
    val normalizedSuffix: String = normalizeSuffix(localDomainSuffix)

    /** Sanitized target host (lowercase, trailing dot removed). */
    val normalizedTarget: String = localTargetHost
        .trim()
        .lowercase(Locale.ROOT)
        .trimEnd('.')

    /**
     * True when [domain] is the suffix itself or a subdomain of it, matched on
     * label boundaries: `home.arpa` and `nas.home.arpa` match, while
     * `evilhome.arpa` and `home.arpa.evil.com` do not.
     */
    fun matches(domain: String): Boolean {
        if (normalizedSuffix.isEmpty()) return false
        val name = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
        return name == normalizedSuffix || name.endsWith(".$normalizedSuffix")
    }

    companion object {
        const val DEFAULT_SUFFIX = "home.arpa"
        const val DEFAULT_TARGET = "hp-homeserver.local"

        val DISABLED = LocalSplitDnsConfig(enabled = false)

        fun normalizeSuffix(raw: String): String {
            var value = raw.trim().lowercase(Locale.ROOT)
            while (value.startsWith("*.")) value = value.removePrefix("*.")
            return value.trimStart('.').trimEnd('.')
        }
    }
}
