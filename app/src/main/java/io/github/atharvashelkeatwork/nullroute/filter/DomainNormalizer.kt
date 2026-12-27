package io.github.atharvashelkeatwork.nullroute.filter

import java.util.Locale

/**
 * Normalizes domains coming from DNS queries, hosts files and filter lists.
 *
 * A domain is valid for filtering only when it is a plain (ASCII/punycode)
 * hostname with at least two labels. Single-label rules are rejected on
 * purpose: a rule such as `io` would otherwise block every `.io` domain.
 *
 * The common path (already-lowercase ASCII hostname) is a single scan over the
 * input with zero allocations; lowercasing and substring copies happen only
 * when the input actually needs them.
 */
object DomainNormalizer {

    private const val MAX_DOMAIN_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63

    fun normalize(raw: String): String? {
        val len = raw.length
        var start = 0
        var end = len
        while (start < end && raw[start] <= ' ') start++
        while (end > start && raw[end - 1] <= ' ') end++

        // Wildcard entries (`*.ads.example.com`) mean "this domain and every
        // subdomain", which is exactly how the suffix matcher already works.
        while (end - start >= 2 && raw[start] == '*' && raw[start + 1] == '.') start += 2
        if (start < end && raw[start] == '.') start++
        while (end > start && raw[end - 1] == '.') end--

        if (start >= end || end - start > MAX_DOMAIN_LENGTH) return null

        var labelStart = start
        var labelLength = 0
        var labels = 0
        var upper = false
        var nonAscii = false
        var allDigits = true

        for (i in start until end) {
            val c = raw[i]
            if (c == '.') {
                if (!isValidLabel(raw, labelStart, labelLength)) return null
                labels++
                labelStart = i + 1
                labelLength = 0
                continue
            }
            when {
                c.code > 127 -> {
                    nonAscii = true
                    allDigits = false
                }
                c in 'A'..'Z' -> {
                    upper = true
                    allDigits = false
                }
                c in 'a'..'z' -> allDigits = false
                c in '0'..'9' -> Unit
                c == '-' || c == '_' -> allDigits = false
                else -> return null // '/', '*', ':', '|', '^', ' ', ...
            }
            labelLength++
        }
        if (!isValidLabel(raw, labelStart, labelLength)) return null
        labels++
        if (labels < 2 || allDigits) return null // bare IPv4 / single label

        if (nonAscii) {
            val lowered = raw.substring(start, end).lowercase(Locale.ROOT)
            val ascii = runCatching { java.net.IDN.toASCII(lowered) }.getOrNull() ?: return null
            if (ascii.length > MAX_DOMAIN_LENGTH) return null
            return normalizeAsciiOnly(ascii)
        }

        if (!upper && start == 0 && end == len) return raw
        val value = if (start == 0 && end == len) raw else raw.substring(start, end)
        return if (upper) lowercaseAscii(value) else value
    }

    /** True when the token is an IP address as found in hosts files. */
    fun isIpAddress(token: String): Boolean = isIpAddress(token, 0, token.length)

    /** Allocation-free IP check over [start]..[end] of [token]. */
    internal fun isIpAddress(token: String, start: Int, end: Int): Boolean {
        for (i in start until end) {
            if (token[i] == ':') return true // IPv6 (hosts files use :: / ::1)
        }
        var pos = start
        var parts = 0
        while (parts < 4) {
            val dot = token.indexOf('.', pos).let { if (it in pos until end) it else -1 }
            val partEnd = if (dot < 0) end else dot
            val partLen = partEnd - pos
            if (partLen == 0 || partLen > 3) return false
            var value = 0
            for (i in pos until partEnd) {
                val c = token[i]
                if (c !in '0'..'9') return false
                value = value * 10 + (c - '0')
            }
            if (value > 255) return false
            parts++
            if (dot < 0) return parts == 4
            pos = dot + 1
        }
        return false
    }

    private fun isValidLabel(raw: String, start: Int, length: Int): Boolean {
        if (length == 0 || length > MAX_LABEL_LENGTH) return false
        val first = raw[start]
        val last = raw[start + length - 1]
        // Non-ASCII edges are deferred to IDN.toASCII + normalizeAsciiOnly.
        fun validEdge(c: Char): Boolean = isAsciiAlnum(c) || c.code > 127
        return validEdge(first) && validEdge(last)
    }

    private fun isAsciiAlnum(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'

    private fun lowercaseAscii(value: String): String {
        val chars = value.toCharArray()
        for (i in chars.indices) {
            val c = chars[i]
            if (c in 'A'..'Z') chars[i] = c + ('a' - 'A')
        }
        return String(chars)
    }

    /** Validates the ASCII punycode result of [java.net.IDN.toASCII]. */
    private fun normalizeAsciiOnly(value: String): String? {
        if (value.length > MAX_DOMAIN_LENGTH) return null
        var labelStart = 0
        var labels = 0
        var allDigits = true
        for (i in value.indices) {
            val c = value[i]
            if (c == '.') {
                if (!isValidLabel(value, labelStart, i - labelStart)) return null
                labels++
                labelStart = i + 1
                continue
            }
            when {
                c in 'a'..'z' -> allDigits = false
                c in '0'..'9' -> Unit
                c == '-' || c == '_' -> allDigits = false
                else -> return null
            }
        }
        if (!isValidLabel(value, labelStart, value.length - labelStart)) return null
        labels++
        return if (labels >= 2 && !allDigits) value else null
    }
}
