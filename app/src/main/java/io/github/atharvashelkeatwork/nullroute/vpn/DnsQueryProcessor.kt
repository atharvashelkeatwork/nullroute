package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.dns.BlockedResponseMode
import io.github.atharvashelkeatwork.nullroute.dns.DnsClass
import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsQuery
import io.github.atharvashelkeatwork.nullroute.dns.DnsResponseSynthesizer
import io.github.atharvashelkeatwork.nullroute.dns.DnsType
import io.github.atharvashelkeatwork.nullroute.filter.DomainFilterEngine
import io.github.atharvashelkeatwork.nullroute.filter.FilterDecision
import io.github.atharvashelkeatwork.nullroute.upstream.LocalMdnsResolver
import io.github.atharvashelkeatwork.nullroute.upstream.UpstreamResolution

/** Resolves one raw DNS query; production uses [io.github.atharvashelkeatwork.nullroute.upstream.UpstreamDnsClient]. */
typealias UpstreamResolver = suspend (ByteArray) -> UpstreamResolution

/** Result of handling one DNS query, already carrying the DNS response. */
sealed interface QueryOutcome {

    val domain: String
    val response: ByteArray

    /** The query matched a blocklist and was answered locally. */
    data class Blocked(
        override val domain: String,
        override val response: ByteArray,
        val decision: FilterDecision,
    ) : QueryOutcome

    /** The query was forwarded upstream and answered. */
    data class Allowed(
        override val domain: String,
        override val response: ByteArray,
        val source: String,
        val fromCache: Boolean,
        val filteringBypassed: Boolean,
    ) : QueryOutcome

    /** Every upstream failed; the client received SERVFAIL. */
    data class Failed(
        override val domain: String,
        override val response: ByteArray,
        val attemptedSources: List<String>,
    ) : QueryOutcome

    /**
     * Answered by local split-DNS and never sent upstream. [success] is false
     * only when an `A` query could not be resolved locally (NXDOMAIN sent);
     * NODATA answers for AAAA/HTTPS count as success.
     */
    data class Local(
        override val domain: String,
        override val response: ByteArray,
        val detail: String,
        val success: Boolean,
    ) : QueryOutcome
}

/**
 * Decides what to do with one DNS query: block locally, or forward upstream.
 *
 * [bypassFiltering] is consulted per query. It returns true while a captive
 * portal is active (the portal must be reachable) or after the watchdog
 * tripped fail-open, so the engine is skipped but resolution still happens.
 * A blocked query never touches the upstream, which also keeps it out of the
 * watchdog's failure counter.
 */
class DnsQueryProcessor(
    @Volatile private var filterEngine: DomainFilterEngine,
    private val blockedResponseMode: BlockedResponseMode = BlockedResponseMode.ZERO_ADDRESS,
    private val bypassFiltering: () -> Boolean = { false },
    /** Consulted per query; production reads the persisted split-DNS settings. */
    private val localSplitDns: () -> LocalSplitDnsConfig = { LocalSplitDnsConfig.DISABLED },
    /** Resolves the split-DNS target host to a dotted IPv4, or null. */
    private val localResolver: suspend (String) -> String? = { null },
) {

    /**
     * Atomically swaps in a richer rule engine (e.g. after remote lists finish
     * loading) without interrupting the TUN. [filterEngine] is volatile so
     * concurrent packet handlers always observe a fully constructed engine.
     */
    fun replaceFilterEngine(engine: DomainFilterEngine) {
        filterEngine = engine
    }

    suspend fun process(
        query: DnsQuery,
        rawQuery: ByteArray,
        resolve: UpstreamResolver,
    ): QueryOutcome {
        val domain = query.question.name

        // Local split-DNS runs first and never leaks to blocklist or upstreams.
        val splitConfig = runCatching { localSplitDns() }.getOrDefault(LocalSplitDnsConfig.DISABLED)
        if (splitConfig.enabled && splitConfig.matches(domain)) {
            return processLocal(query, splitConfig)
        }

        val bypassed = bypassFiltering()
        val decision = if (bypassed) null else filterEngine.evaluate(domain)

        if (decision?.blocked == true) {
            return QueryOutcome.Blocked(
                domain = domain,
                response = DnsResponseSynthesizer.synthesize(query, blockedResponseMode),
                decision = decision,
            )
        }

        return when (val resolution = resolve(rawQuery)) {
            is UpstreamResolution.Success -> QueryOutcome.Allowed(
                domain = domain,
                response = resolution.response,
                source = resolution.source,
                fromCache = resolution.fromCache,
                filteringBypassed = bypassed,
            )

            is UpstreamResolution.Failure -> QueryOutcome.Failed(
                domain = domain,
                response = DnsResponseSynthesizer.synthesizeError(query),
                attemptedSources = resolution.attemptedSources,
            )
        }
    }

    /**
     * Answers a local-split-DNS query entirely on the LAN: `A` resolves the
     * configured target (mDNS name or literal IPv4); AAAA/HTTPS and every
     * other type get an immediate empty NOERROR so clients use IPv4 without
     * stalling. Resolution failure is NXDOMAIN — the name never goes upstream.
     */
    private suspend fun processLocal(
        query: DnsQuery,
        config: LocalSplitDnsConfig,
    ): QueryOutcome.Local {
        val domain = query.question.name
        val question = query.question
        if (question.type == DnsType.A && question.dnsClass == DnsClass.IN) {
            val ip = runCatching { localResolver(config.normalizedTarget) }.getOrNull()
            val bytes = ip?.let { LocalMdnsResolver.parseIpv4Literal(it) }
            return if (bytes != null) {
                QueryOutcome.Local(
                    domain = domain,
                    response = DnsResponseSynthesizer.synthesizeA(query, bytes),
                    detail = "local:${toDotted(bytes)}",
                    success = true,
                )
            } else {
                QueryOutcome.Local(
                    domain = domain,
                    response = DnsResponseSynthesizer.synthesizeError(
                        query,
                        rcode = DnsFlags.RCODE_NXDOMAIN,
                    ),
                    detail = "local-split-dns unresolved: ${config.normalizedTarget}",
                    success = false,
                )
            }
        }
        return QueryOutcome.Local(
            domain = domain,
            response = DnsResponseSynthesizer.synthesizeNoData(query),
            detail = "local:nodata",
            success = true,
        )
    }

    private fun toDotted(bytes: ByteArray): String =
        bytes.joinToString(".") { (it.toInt() and 0xFF).toString() }
}
