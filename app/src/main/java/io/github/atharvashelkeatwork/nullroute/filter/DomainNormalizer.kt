package io.github.atharvashelkeatwork.nullroute.filter

import java.util.Locale

/**
 * Normalizes domains coming from DNS queries, hosts files and filter lists.
 *
 * A domain is valid for filtering only when it is a plain (ASCII/punycode)
 * hostname with at least two labels. Single-label rules are rejected on
 * purpose: a rule such as `io` would otherwise block every `.io` domain.
 */
object DomainNormalizer {

    private const val MAX_DOMAIN_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63
    private val LABEL = Regex("[a-z0-9]([a-z0-9_-]{0,61}[a-z0-9])?")

    fun normalize(raw: String): String? {
        var value = raw.trim().lowercase(Locale.ROOT)
        // Wildcard entries (`*.ads.example.com`) mean "this domain and every
        // subdomain", which is exactly how the suffix matcher already works.
        while (value.startsWith("*.")) value = value.removePrefix("*.")
        value = value.removePrefix(".").removeSuffix(".")
        if (value.isEmpty() || value.length > MAX_DOMAIN_LENGTH) return null
        if (value.any { it == '/' || it == '*' || it == ':' || it == '|' || it == '^' || it == ' ' }) {
            return null
        }
        if (value.any { it.code > 127 }) {
            value = runCatching { java.net.IDN.toASCII(value) }.getOrNull() ?: return null
        }
        val labels = value.split('.')
        if (labels.size < 2) return null
        if (labels.any { it.isEmpty() || it.length > MAX_LABEL_LENGTH || !LABEL.matches(it) }) {
            return null
        }
        // A bare IPv4 address is not a hostname.
        if (labels.all { label -> label.all(Char::isDigit) }) return null
        return value
    }

    /** True when the token is an IP address as found in hosts files. */
    fun isIpAddress(token: String): Boolean {
        if (token.contains(':')) return true // IPv6 (hosts files use :: / ::1)
        val parts = token.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all(Char::isDigit) && part.toInt() in 0..255
        }
    }
}
