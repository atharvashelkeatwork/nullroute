package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** Outcome of resolving one DNS query against the upstream chain. */
sealed interface UpstreamResolution {
    data class Success(
        val response: ByteArray,
        val source: String,
        val fromCache: Boolean = false,
    ) : UpstreamResolution

    data class Failure(
        val attemptedSources: List<String>,
        val lastError: Throwable? = null,
    ) : UpstreamResolution
}

/**
 * Resilient upstream resolver: cache, then primary DoH, secondary DoH and
 * finally socket-protected UDP.
 *
 * Every attempt is bounded by [effectiveTimeoutMillis] (never more than
 * [MAX_TIMEOUT_MS]), and a response is only accepted when its transaction ID
 * and QR flag match the query. The client never throws for an upstream
 * failure: it returns [UpstreamResolution.Failure] so the caller can decide to
 * fail open instead of blackholing the device.
 */
class UpstreamDnsClient(
    private val upstreams: List<DnsUpstream>,
    private val cache: DnsResponseCache = DnsResponseCache(),
    timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
    private val watchdog: ConnectivityWatchdog? = null,
) {
    init {
        require(upstreams.isNotEmpty()) { "At least one upstream is required" }
    }

    val effectiveTimeoutMillis: Long = timeoutMillis.coerceIn(1L, MAX_TIMEOUT_MS)

    suspend fun resolve(rawQuery: ByteArray): UpstreamResolution {
        cache.get(rawQuery)?.let { cached ->
            return UpstreamResolution.Success(cached, source = CACHE_SOURCE, fromCache = true)
        }

        val errors = ArrayList<Throwable>(upstreams.size)
        for (upstream in upstreams) {
            try {
                val response = withTimeout(effectiveTimeoutMillis) {
                    upstream.exchange(rawQuery)
                }
                if (!DnsResponseValidator.matches(rawQuery, response)) {
                    throw IOException("Upstream ${upstream.label} returned a mismatched DNS response")
                }
                cache.put(rawQuery, response)
                watchdog?.onUpstreamSuccess()
                return UpstreamResolution.Success(response, source = upstream.label)
            } catch (e: TimeoutCancellationException) {
                errors += e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors += e
            }
        }

        watchdog?.onUpstreamFailure()
        return UpstreamResolution.Failure(
            attemptedSources = upstreams.map { it.label },
            lastError = errors.lastOrNull(),
        )
    }

    companion object {
        /** Hard anti-brick cap: no upstream attempt may exceed 2500 ms. */
        const val MAX_TIMEOUT_MS = 2500L
        const val DEFAULT_TIMEOUT_MS = MAX_TIMEOUT_MS
        const val CACHE_SOURCE = "cache"

        /**
         * Builds the production chain for [preset]:
         * primary DoH -> secondary DoH -> UDP 1.1.1.1 -> UDP 9.9.9.9.
         */
        fun forPreset(
            preset: DohPreset,
            transport: DohTransport,
            protector: SocketProtector,
            watchdog: ConnectivityWatchdog? = null,
            cache: DnsResponseCache = DnsResponseCache(),
            timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
        ): UpstreamDnsClient {
            val bounded = timeoutMillis.coerceIn(1L, MAX_TIMEOUT_MS)
            val udpTimeout = bounded.toInt()
            val upstreams = buildList {
                add(DohUpstream(preset.dohUrl, transport))
                val secondary = preset.secondary
                if (secondary.dohUrl != preset.dohUrl) add(DohUpstream(secondary.dohUrl, transport))
                for (resolverIp in UDP_FALLBACK_IPS) {
                    add(
                        UdpDnsUpstream(
                            server = InetSocketAddress(resolverIp, DNS_PORT),
                            protector = protector,
                            timeoutMillis = udpTimeout,
                        ),
                    )
                }
            }
            return UpstreamDnsClient(
                upstreams = upstreams,
                cache = cache,
                timeoutMillis = bounded,
                watchdog = watchdog,
            )
        }

        private val UDP_FALLBACK_IPS = listOf("1.1.1.1", "9.9.9.9")
        private const val DNS_PORT = 53
    }
}
