package com.adshield.app.vpn

import com.adshield.app.dns.BlockedResponseMode
import com.adshield.app.dns.DnsQuery
import com.adshield.app.dns.DnsResponseSynthesizer
import com.adshield.app.filter.DomainFilterEngine
import com.adshield.app.filter.FilterDecision
import com.adshield.app.upstream.UpstreamResolution

/** Resolves one raw DNS query; production uses [com.adshield.app.upstream.UpstreamDnsClient]. */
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
    private val filterEngine: DomainFilterEngine,
    private val blockedResponseMode: BlockedResponseMode = BlockedResponseMode.ZERO_ADDRESS,
    private val bypassFiltering: () -> Boolean = { false },
) {

    suspend fun process(
        query: DnsQuery,
        rawQuery: ByteArray,
        resolve: UpstreamResolver,
    ): QueryOutcome {
        val domain = query.question.name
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
}
