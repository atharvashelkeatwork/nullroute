package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser

/**
 * Thread-safe LRU cache for upstream DNS responses.
 *
 * Entries live for the smallest upstream TTL, clamped to [MIN_TTL_SECONDS] ..
 * [MAX_TTL_SECONDS]. A TTL of zero means "do not cache" (RFC 1035). Error
 * responses (SERVFAIL/REFUSED/...) are never cached so a transient outage can
 * not be pinned for minutes.
 *
 * Cached responses were produced for an older transaction ID (and possibly a
 * differently-cased question), so [get] rewrites the ID and question name to
 * match the incoming query before returning them.
 */
class DnsResponseCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Key(val name: String, val type: Int, val dnsClass: Int)

    private class Entry(val response: ByteArray, val expiresAtMillis: Long)

    private val entries = object : LinkedHashMap<Key, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>): Boolean =
            size > maxEntries
    }

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    /** @return a response patched for [query], or `null` on miss/expiry. */
    fun get(query: ByteArray): ByteArray? {
        // Parse/patch outside the lock so concurrent queries never serialize
        // on string allocation and response copying.
        val key = keyOf(query) ?: return null
        val entry = synchronized(entries) {
            val found = entries[key] ?: return null
            if (clock() >= found.expiresAtMillis) {
                entries.remove(key)
                return null
            }
            found
        }
        return patchForQuery(entry.response, query)
    }

    /** @return true when the response was cacheable and stored. */
    fun put(query: ByteArray, response: ByteArray): Boolean {
        val key = keyOf(query) ?: return false
        if (!DnsResponseValidator.matches(query, response)) return false
        val meta = DnsResponseMeta.parse(response) ?: return false
        if (meta.rcode != DnsFlags.RCODE_NOERROR && meta.rcode != DnsFlags.RCODE_NXDOMAIN) {
            return false
        }
        val ttlSeconds = meta.minTtlSeconds ?: DEFAULT_TTL_SECONDS
        if (ttlSeconds <= 0) return false
        val clamped = ttlSeconds.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS)
        synchronized(entries) {
            entries[key] = Entry(response.copyOf(), clock() + clamped * 1000L)
        }
        return true
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
    }

    val size: Int get() = synchronized(entries) { entries.size }

    private fun keyOf(query: ByteArray): Key? {
        val question = DnsMessageParser.parse(query)?.question ?: return null
        return Key(question.name.lowercase(), question.type, question.dnsClass)
    }

    private fun patchForQuery(cached: ByteArray, query: ByteArray): ByteArray {
        val patched = cached.copyOf()
        if (patched.size >= 2 && query.size >= 2) {
            patched[0] = query[0]
            patched[1] = query[1]
        }
        val cachedNameEnd = questionNameEnd(patched) ?: return patched
        val queryNameEnd = questionNameEnd(query) ?: return patched
        if (cachedNameEnd == queryNameEnd &&
            cachedNameEnd + 4 <= patched.size &&
            queryNameEnd + 4 <= query.size
        ) {
            query.copyInto(patched, DnsMessageParser.HEADER_SIZE, DnsMessageParser.HEADER_SIZE, queryNameEnd)
        }
        return patched
    }

    /** End offset of an uncompressed question name, or null when compressed. */
    private fun questionNameEnd(message: ByteArray): Int? {
        var position = DnsMessageParser.HEADER_SIZE
        while (true) {
            if (position >= message.size) return null
            val length = message[position].toInt() and 0xFF
            when {
                length == 0 -> return position + 1
                length and 0xC0 != 0 -> return null
                else -> position += 1 + length
            }
        }
    }

    companion object {
        const val MIN_TTL_SECONDS = 30L
        const val MAX_TTL_SECONDS = 300L
        const val DEFAULT_TTL_SECONDS = 60L
        const val DEFAULT_MAX_ENTRIES = 512
    }
}
