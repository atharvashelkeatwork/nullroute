package io.github.atharvashelkeatwork.nullroute.upstream

/**
 * Performs one DNS-over-HTTPS exchange (RFC 8484 wire format).
 *
 * Implementations must fail fast on timeout or HTTP error by throwing an
 * [java.io.IOException]; the resolver then falls back to the next upstream.
 */
fun interface DohTransport {
    /** POSTs [dnsQuery] to [url] and returns the raw DNS response body. */
    suspend fun post(url: String, dnsQuery: ByteArray): ByteArray
}
